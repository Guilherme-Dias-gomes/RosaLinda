package br.com.loja.erp.finance;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.Money;
import br.com.loja.erp.security.CurrentUser;

/** Cria e cancela obrigacoes financeiras. Chamado pela venda, na mesma transacao. */
@Service
public class ReceivableService {

    private final ReceivableRepository receivables;
    private final PaymentRepository payments;
    private final FinanceQueries queries;
    private final Clock clock;

    public ReceivableService(ReceivableRepository receivables, PaymentRepository payments, FinanceQueries queries,
                             Clock clock) {
        this.receivables = receivables;
        this.payments = payments;
        this.queries = queries;
        this.clock = clock;
    }

    /**
     * Gera a obrigacao da venda: parcela 0 (entrada) quando houver pagamento no ato e N parcelas
     * para o restante. O pagamento no ato e registrado e alocado a entrada.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Receivable createForSale(Long saleId, Long customerId, BigDecimal total, BigDecimal paidNow,
                                    PaymentMethod method, int installments, LocalDate firstDueDate) {
        LocalDate today = LocalDate.now(clock);
        Receivable r = new Receivable();
        r.setSaleId(saleId);
        r.setCustomerId(customerId);
        r.setAmount(Money.of(total));

        BigDecimal remaining = Money.of(total).subtract(Money.of(paidNow));
        Installment entry = null;
        if (paidNow.signum() > 0) {
            entry = installment(r, 0, today, Money.of(paidNow));
        }
        if (remaining.signum() > 0) {
            List<BigDecimal> parts = Money.split(remaining, installments);
            for (int i = 0; i < parts.size(); i++) {
                installment(r, i + 1, firstDueDate.plusMonths(i), parts.get(i));
            }
        }
        receivables.save(r);

        if (entry != null) {
            Payment p = new Payment();
            p.setCustomerId(customerId);
            p.setSaleId(saleId);
            p.setAmount(Money.of(paidNow));
            p.setMethod(method);
            p.setPaidAt(Instant.now(clock));
            p.setUserId(CurrentUser.get().id());
            p.setNotes("Pagamento no ato da venda");
            p.setIdempotencyKey("venda-" + saleId);
            PaymentAllocation a = new PaymentAllocation();
            a.setPayment(p);
            a.setInstallmentId(entry.getId());
            a.setAmount(Money.of(paidNow));
            p.getAllocations().add(a);
            payments.save(p);
        }
        return r;
    }

    /** Anula a obrigacao de uma venda cancelada. Exige que nao haja pagamentos validos alocados. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelForSale(Long saleId) {
        Receivable r = receivables.findBySaleId(saleId).orElse(null);
        if (r == null) {
            return;
        }
        BigDecimal paid = queries.paidBySale(List.of(saleId)).getOrDefault(saleId, Money.zero());
        if (paid.signum() > 0) {
            throw new BusinessException("PAGAMENTOS_ATIVOS",
                    "Esta venda possui R$ " + paid + " em pagamentos validos. Estorne os pagamentos "
                            + "(registrando a devolucao ao cliente, se houver) antes de cancelar a venda.");
        }
        r.setStatus(Receivable.CANCELLED);
        r.setCancelledAt(Instant.now(clock));
    }

    private static Installment installment(Receivable r, int number, LocalDate due, BigDecimal amount) {
        Installment i = new Installment();
        i.setReceivable(r);
        i.setNumber(number);
        i.setDueDate(due);
        i.setAmount(amount);
        r.getInstallments().add(i);
        return i;
    }
}
