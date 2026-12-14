package br.com.loja.erp.sales;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.catalog.Product;
import br.com.loja.erp.catalog.ProductRepository;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.Money;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.config.AppProperties;
import br.com.loja.erp.customer.Customer;
import br.com.loja.erp.customer.CustomerRepository;
import br.com.loja.erp.finance.ReceivableService;
import br.com.loja.erp.sales.SaleDtos.ItemRequest;
import br.com.loja.erp.sales.SaleDtos.SaleRequest;
import br.com.loja.erp.security.CurrentUser;
import br.com.loja.erp.stock.MovementType;
import br.com.loja.erp.stock.StockService;

/**
 * Venda confirmada em UMA transacao: valida produtos/precos no backend, baixa estoque com
 * atualizacao condicional, gera a obrigacao financeira e o pagamento do ato. Qualquer falha
 * reverte tudo.
 */
@Service
public class SaleService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final SaleRepository sales;
    private final ProductRepository products;
    private final CustomerRepository customers;
    private final StockService stock;
    private final ReceivableService receivables;
    private final AuditService audit;
    private final AppProperties props;
    private final Clock clock;

    public SaleService(SaleRepository sales, ProductRepository products, CustomerRepository customers,
                       StockService stock, ReceivableService receivables, AuditService audit, AppProperties props,
                       Clock clock) {
        this.sales = sales;
        this.products = products;
        this.customers = customers;
        this.stock = stock;
        this.receivables = receivables;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    public record Result(Sale sale, boolean created) {}

    @Transactional
    public Result create(SaleRequest req, String idempotencyKey) {
        Optional<Sale> existing = sales.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return new Result(existing.get(), false);
        }

        Customer customer = null;
        if (req.customerId() != null) {
            customer = customers.findByIdForUpdate(req.customerId())
                    .orElseThrow(() -> new NotFoundException("Cliente nao encontrado."));
            if (!customer.isActive()) {
                throw new BusinessException("CLIENTE_INATIVO", "Cliente inativo.");
            }
        }

        // Agrupa itens repetidos do mesmo produto.
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (ItemRequest i : req.items()) {
            quantities.merge(i.productId(), i.quantity(), Integer::sum);
        }
        List<Product> found = products.findAllByIdInOrderById(quantities.keySet());
        if (found.size() != quantities.size()) {
            throw new NotFoundException("Um ou mais produtos nao foram encontrados.");
        }

        Instant now = Instant.now(clock);
        Sale sale = new Sale();
        sale.setCustomerId(customer == null ? null : customer.getId());
        sale.setUserId(CurrentUser.get().id());
        sale.setStatus(SaleStatus.CONFIRMED);
        sale.setIdempotencyKey(idempotencyKey);
        sale.setCreatedAt(now);
        sale.setConfirmedAt(now);
        sale.setNotes(req.notes() == null || req.notes().isBlank() ? null : req.notes().trim());

        BigDecimal subtotal = Money.zero();
        for (Product p : found) {
            if (!p.isActive()) {
                throw new BusinessException("PRODUTO_INATIVO", "Produto inativo: " + p.getName());
            }
            int qty = quantities.get(p.getId());
            SaleItem item = new SaleItem();
            item.setSale(sale);
            item.setProductId(p.getId());
            item.setQuantity(qty);
            item.setUnitPrice(p.getSalePrice());
            item.setUnitCost(p.getCostPrice());
            item.setTotal(Money.of(p.getSalePrice().multiply(BigDecimal.valueOf(qty))));
            sale.getItems().add(item);
            subtotal = subtotal.add(item.getTotal());
        }

        BigDecimal discount = Money.of(req.discount());
        validateDiscount(discount, subtotal);
        BigDecimal total = subtotal.subtract(discount);
        if (req.expectedTotal() != null && Money.of(req.expectedTotal()).compareTo(total) != 0) {
            throw new BusinessException("TOTAL_DIVERGENTE",
                    "O total foi recalculado para R$ " + total + " (precos atualizados). Revise a venda e confirme novamente.");
        }
        sale.setSubtotal(subtotal);
        sale.setDiscount(discount);
        sale.setTotal(total);

        BigDecimal paidNow = Money.of(req.paidNow());
        validatePayment(req, customer, total, paidNow);
        int installments = req.installments() == null ? 1 : req.installments();
        LocalDate firstDue = req.firstDueDate() == null ? LocalDate.now(clock).plusDays(30) : req.firstDueDate();
        if (total.subtract(paidNow).signum() > 0 && firstDue.isBefore(LocalDate.now(clock))) {
            throw BusinessException.badRequest("VENCIMENTO_INVALIDO", "O primeiro vencimento nao pode ser no passado.");
        }

        sales.saveAndFlush(sale);

        // Baixa de estoque em ordem de ID (evita deadlock entre vendas concorrentes).
        for (Product p : found) {
            stock.move(p.getId(), -quantities.get(p.getId()), MovementType.SAIDA_VENDA,
                    "Venda " + sale.getNumber(), sale.getId());
        }

        if (total.signum() > 0) {
            receivables.createForSale(sale.getId(), sale.getCustomerId(), total, paidNow, req.paymentMethod(),
                    installments, firstDue);
        }
        audit.log("CRIAR_VENDA", "SALE", sale.getId(), "numero=" + sale.getNumber() + " total=" + total
                + " desconto=" + discount + " pagoNoAto=" + paidNow);
        return new Result(sale, true);
    }

    @Transactional
    public Sale cancel(Long saleId, String reason) {
        Sale lookup = sales.findById(saleId).orElseThrow(() -> new NotFoundException("Venda nao encontrada."));
        if (lookup.getCustomerId() != null) {
            customers.findByIdForUpdate(lookup.getCustomerId());
        }
        Sale sale = sales.findByIdForUpdate(saleId).orElseThrow();
        if (sale.getStatus() != SaleStatus.CONFIRMED) {
            throw new BusinessException("VENDA_NAO_CANCELAVEL", "Somente vendas confirmadas podem ser canceladas.");
        }
        receivables.cancelForSale(sale.getId());
        sale.getItems().stream()
                .sorted((a, b) -> a.getProductId().compareTo(b.getProductId()))
                .forEach(i -> stock.move(i.getProductId(), i.getQuantity(), MovementType.ESTORNO_CANCELAMENTO,
                        "Cancelamento da venda " + sale.getNumber(), sale.getId()));
        sale.setStatus(SaleStatus.CANCELLED);
        sale.setCancelledAt(Instant.now(clock));
        sale.setCancelledBy(CurrentUser.get().id());
        sale.setCancelReason(reason.trim());
        audit.log("CANCELAR_VENDA", "SALE", sale.getId(), "numero=" + sale.getNumber() + " total revertido="
                + sale.getTotal() + " motivo=" + reason.trim());
        return sale;
    }

    private void validateDiscount(BigDecimal discount, BigDecimal subtotal) {
        if (discount.signum() < 0 || discount.compareTo(subtotal) > 0) {
            throw BusinessException.badRequest("DESCONTO_INVALIDO", "Desconto invalido.");
        }
        if (!CurrentUser.isAdmin() && discount.signum() > 0) {
            BigDecimal max = subtotal.multiply(props.sales().sellerMaxDiscountPercent())
                    .divide(HUNDRED, Money.SCALE, RoundingMode.DOWN);
            if (discount.compareTo(max) > 0) {
                throw new BusinessException("DESCONTO_ACIMA_DO_LIMITE",
                        "Desconto acima do limite do vendedor (" + props.sales().sellerMaxDiscountPercent()
                                + "% = R$ " + max + "). Solicite a um administrador.");
            }
        }
    }

    private void validatePayment(SaleRequest req, Customer customer, BigDecimal total, BigDecimal paidNow) {
        if (paidNow.compareTo(total) > 0) {
            throw BusinessException.badRequest("PAGAMENTO_MAIOR_QUE_TOTAL",
                    "O valor pago nao pode ser maior que o total. Calcule o troco fora do sistema.");
        }
        if (paidNow.signum() > 0 && req.paymentMethod() == null) {
            throw BusinessException.badRequest("FORMA_PAGAMENTO_OBRIGATORIA", "Informe a forma de pagamento.");
        }
        if (customer == null && paidNow.compareTo(total) < 0) {
            throw new BusinessException("CLIENTE_OBRIGATORIO",
                    "Vendas com saldo pendente (parcial ou fiado) exigem um cliente identificado.");
        }
        int installments = req.installments() == null ? 1 : req.installments();
        if (installments > props.sales().maxInstallments()) {
            throw BusinessException.badRequest("PARCELAS_INVALIDAS", "Numero de parcelas acima do permitido.");
        }
    }
}
