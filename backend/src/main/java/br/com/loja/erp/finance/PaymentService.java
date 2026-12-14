package br.com.loja.erp.finance;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.Money;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.customer.Customer;
import br.com.loja.erp.customer.CustomerRepository;
import br.com.loja.erp.finance.FinanceDtos.InstallmentView;
import br.com.loja.erp.finance.FinanceDtos.PaymentRequest;
import br.com.loja.erp.sales.Sale;
import br.com.loja.erp.sales.SaleRepository;
import br.com.loja.erp.sales.SaleStatus;
import br.com.loja.erp.security.CurrentUser;

/**
 * Registro e estorno de pagamentos.
 * Concorrencia: a linha do cliente e travada (SELECT ... FOR UPDATE) antes de calcular o saldo,
 * serializando pagamentos e estornos simultaneos do mesmo cliente.
 * Idempotencia: a mesma Idempotency-Key devolve o pagamento ja registrado.
 */
@Service
public class PaymentService {

    private final PaymentRepository payments;
    private final CustomerRepository customers;
    private final SaleRepository sales;
    private final FinanceQueries queries;
    private final AuditService audit;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, CustomerRepository customers, SaleRepository sales,
                          FinanceQueries queries, AuditService audit, Clock clock) {
        this.payments = payments;
        this.customers = customers;
        this.sales = sales;
        this.queries = queries;
        this.audit = audit;
        this.clock = clock;
    }

    public record Result(Payment payment, boolean created) {}

    @Transactional
    public Result register(PaymentRequest req, String idempotencyKey) {
        Optional<Payment> existing = payments.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return new Result(existing.get(), false);
        }
        BigDecimal amount = req.amount();
        if (!Money.isPositive(amount) || !Money.hasValidScale(amount)) {
            throw BusinessException.badRequest("VALOR_INVALIDO", "O valor deve ser maior que zero, com ate 2 casas decimais.");
        }
        amount = Money.of(amount);
        Customer customer = customers.findByIdForUpdate(req.customerId())
                .orElseThrow(() -> new NotFoundException("Cliente nao encontrado."));
        // Repete a verificacao apos obter o bloqueio: outra requisicao com a mesma chave pode ter terminado.
        existing = payments.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return new Result(existing.get(), false);
        }
        if (req.saleId() != null) {
            Sale sale = sales.findById(req.saleId()).orElseThrow(() -> new NotFoundException("Venda nao encontrada."));
            if (!customer.getId().equals(sale.getCustomerId())) {
                throw new BusinessException("VENDA_DE_OUTRO_CLIENTE", "A venda informada nao pertence a este cliente.");
            }
            if (sale.getStatus() != SaleStatus.CONFIRMED) {
                throw new BusinessException("VENDA_INVALIDA", "Pagamentos so podem ser aplicados a vendas confirmadas.");
            }
        }

        List<InstallmentView> open = queries.openInstallments(customer.getId(), req.saleId());
        BigDecimal outstanding = open.stream().map(InstallmentView::remaining).reduce(Money.zero(), BigDecimal::add);
        if (outstanding.signum() == 0) {
            throw new BusinessException("SEM_SALDO_DEVEDOR", "Nao ha saldo em aberto para receber.");
        }
        if (amount.compareTo(outstanding) > 0) {
            throw new BusinessException("VALOR_EXCEDE_SALDO",
                    "O valor informado (R$ " + amount + ") excede o saldo em aberto (R$ " + outstanding + ").");
        }

        Payment p = new Payment();
        p.setCustomerId(customer.getId());
        p.setSaleId(req.saleId());
        p.setAmount(amount);
        p.setMethod(req.method());
        p.setPaidAt(Instant.now(clock));
        p.setUserId(CurrentUser.get().id());
        p.setNotes(req.notes() == null || req.notes().isBlank() ? null : req.notes().trim());
        p.setIdempotencyKey(idempotencyKey);

        // Aloca nas parcelas mais antigas primeiro.
        BigDecimal left = amount;
        for (InstallmentView i : open) {
            if (left.signum() == 0) {
                break;
            }
            BigDecimal part = left.min(i.remaining());
            PaymentAllocation a = new PaymentAllocation();
            a.setPayment(p);
            a.setInstallmentId(i.installmentId());
            a.setAmount(part);
            p.getAllocations().add(a);
            left = left.subtract(part);
        }
        payments.saveAndFlush(p);
        audit.log("REGISTRAR_PAGAMENTO", "PAYMENT", p.getId(),
                "cliente=" + customer.getId() + " valor=" + amount + " forma=" + req.method());
        return new Result(p, true);
    }

    /** Estorno: preserva o registro original; apenas deixa de contar no saldo. */
    @Transactional
    public Payment reverse(Long paymentId, String reason) {
        Payment p = payments.findById(paymentId).orElseThrow(() -> new NotFoundException("Pagamento nao encontrado."));
        if (p.getCustomerId() != null) {
            customers.findByIdForUpdate(p.getCustomerId());
        } else if (p.getSaleId() != null) {
            sales.findByIdForUpdate(p.getSaleId());
        }
        p = payments.findByIdForUpdate(paymentId).orElseThrow();
        if (p.getStatus() == PaymentStatus.REVERSED) {
            throw new BusinessException("JA_ESTORNADO", "Este pagamento ja foi estornado.");
        }
        p.setStatus(PaymentStatus.REVERSED);
        p.setReversedAt(Instant.now(clock));
        p.setReversedBy(CurrentUser.get().id());
        p.setReversalReason(reason.trim());
        audit.log("ESTORNAR_PAGAMENTO", "PAYMENT", p.getId(), "valor=" + p.getAmount() + " motivo=" + reason.trim());
        return p;
    }
}
