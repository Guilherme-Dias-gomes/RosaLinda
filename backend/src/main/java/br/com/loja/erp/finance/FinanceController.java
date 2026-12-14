package br.com.loja.erp.finance;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.validation.Valid;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.loja.erp.common.DateRange;
import br.com.loja.erp.common.Idempotency;
import br.com.loja.erp.common.Money;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.common.PageResponse;
import br.com.loja.erp.common.Pages;
import br.com.loja.erp.customer.CustomerRepository;
import br.com.loja.erp.finance.FinanceDtos.CustomerBalance;
import br.com.loja.erp.finance.FinanceDtos.DebtStatement;
import br.com.loja.erp.finance.FinanceDtos.DebtorView;
import br.com.loja.erp.finance.FinanceDtos.InstallmentView;
import br.com.loja.erp.finance.FinanceDtos.PaymentRequest;
import br.com.loja.erp.finance.FinanceDtos.PaymentResponse;
import br.com.loja.erp.finance.FinanceDtos.ReversalRequest;
import br.com.loja.erp.finance.FinanceDtos.SaleDebt;
import br.com.loja.erp.sales.Sale;
import br.com.loja.erp.sales.SaleRepository;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('ADMIN','VENDEDOR')")
public class FinanceController {

    private final PaymentService payments;
    private final PaymentRepository paymentRepository;
    private final PaymentViews views;
    private final FinanceQueries queries;
    private final CustomerRepository customers;
    private final SaleRepository sales;
    private final Clock clock;

    public FinanceController(PaymentService payments, PaymentRepository paymentRepository, PaymentViews views,
                             FinanceQueries queries, CustomerRepository customers, SaleRepository sales, Clock clock) {
        this.payments = payments;
        this.paymentRepository = paymentRepository;
        this.views = views;
        this.queries = queries;
        this.customers = customers;
        this.sales = sales;
        this.clock = clock;
    }

    /** "Consultar saldo": resumo financeiro do cliente. */
    @GetMapping("/customers/{id}/balance")
    @Transactional(readOnly = true)
    public CustomerBalance balance(@PathVariable Long id) {
        requireCustomer(id);
        return queries.customerBalance(id);
    }

    /** Demonstrativo de debitos: cada venda em aberto, com parcelas, pagos e restante. */
    @GetMapping("/customers/{id}/statement")
    @Transactional(readOnly = true)
    public DebtStatement statement(@PathVariable Long id) {
        requireCustomer(id);
        CustomerBalance summary = queries.customerBalance(id);
        List<InstallmentView> open = queries.openInstallments(id, null);
        List<Long> saleIds = open.stream().map(InstallmentView::saleId).distinct().toList();
        Map<Long, List<InstallmentView>> bySale = queries.installmentsOfSales(saleIds).stream()
                .collect(Collectors.groupingBy(InstallmentView::saleId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, Sale> saleMap = sales.findAllById(saleIds).stream()
                .collect(Collectors.toMap(Sale::getId, s -> s));
        List<SaleDebt> debts = saleIds.stream().map(sid -> {
            Sale s = saleMap.get(sid);
            List<InstallmentView> inst = bySale.getOrDefault(sid, List.of());
            BigDecimal paid = inst.stream().map(InstallmentView::paid).reduce(Money.zero(), BigDecimal::add);
            return new SaleDebt(sid, s.getNumber(), s.getConfirmedAt(), s.getTotal(), paid,
                    s.getTotal().subtract(paid), inst);
        }).toList();
        return new DebtStatement(summary, debts, LocalDate.now(clock));
    }

    @GetMapping("/receivables")
    @Transactional(readOnly = true)
    public PageResponse<InstallmentView> receivables(
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "false") boolean overdueOnly,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(queries.receivables(customerId, overdueOnly, dueFrom, dueTo, pageable(page, size)));
    }

    @GetMapping("/receivables/debtors")
    @Transactional(readOnly = true)
    public PageResponse<DebtorView> debtors(@RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(queries.debtors(pageable(page, size)));
    }

    @GetMapping("/payments")
    public PageResponse<PaymentResponse> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long saleId,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        DateRange range = DateRange.optional(from, to, clock);
        return PageResponse.of(views.search(customerId, saleId, status, range.start(), range.endExclusive(),
                pageable(page, size)));
    }

    @GetMapping("/payments/{id}")
    public PaymentResponse get(@PathVariable Long id) {
        if (!paymentRepository.existsById(id)) {
            throw new NotFoundException("Pagamento nao encontrado.");
        }
        return views.get(id, null);
    }

    /**
     * Registra pagamento. Exige Idempotency-Key: repetir a mesma chave devolve o pagamento
     * existente (HTTP 200) em vez de criar outro.
     */
    @PostMapping("/payments")
    public ResponseEntity<PaymentResponse> register(@RequestHeader(Idempotency.HEADER) String key,
                                                    @Valid @RequestBody PaymentRequest req) {
        String k = Idempotency.require(key);
        PaymentService.Result result;
        try {
            result = payments.register(req, k);
        } catch (DataIntegrityViolationException e) {
            // Corrida entre duas requisicoes com a mesma chave: devolve a que foi gravada.
            Payment existing = paymentRepository.findByIdempotencyKey(k).orElseThrow(() -> e);
            result = new PaymentService.Result(existing, false);
        }
        Payment p = result.payment();
        BigDecimal balance = p.getCustomerId() == null ? null : queries.customerBalance(p.getCustomerId()).balance();
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(views.get(p.getId(), balance));
    }

    @PostMapping("/payments/{id}/reverse")
    @PreAuthorize("hasRole('ADMIN')")
    public PaymentResponse reverse(@PathVariable Long id, @Valid @RequestBody ReversalRequest req) {
        Payment p = payments.reverse(id, req.reason());
        BigDecimal balance = p.getCustomerId() == null ? null : queries.customerBalance(p.getCustomerId()).balance();
        return views.get(p.getId(), balance);
    }

    private void requireCustomer(Long id) {
        if (!customers.existsById(id)) {
            throw new NotFoundException("Cliente nao encontrado.");
        }
    }

    private static PageRequest pageable(int page, int size) {
        return (PageRequest) Pages.of(page, size, null, Map.of(), org.springframework.data.domain.Sort.unsorted());
    }
}
