package br.com.loja.erp.expense;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.loja.erp.common.Idempotency;
import br.com.loja.erp.common.PageResponse;
import br.com.loja.erp.common.Pages;
import br.com.loja.erp.expense.ExpenseDtos.CancelExpenseRequest;
import br.com.loja.erp.expense.ExpenseDtos.CategoryResponse;
import br.com.loja.erp.expense.ExpenseDtos.ExpenseRequest;
import br.com.loja.erp.expense.ExpenseDtos.ExpenseResponse;
import br.com.loja.erp.expense.ExpenseDtos.PayExpenseRequest;

@RestController
@RequestMapping("/api/v1/expenses")
@PreAuthorize("hasRole('ADMIN')")
public class ExpenseController {

    private static final Map<String, String> SORTS = Map.of("dueDate", "dueDate", "competenceDate", "competenceDate",
            "amount", "amount", "createdAt", "createdAt");

    private final ExpenseService service;
    private final ExpenseRepository expenses;
    private final ExpenseCategoryRepository categories;

    public ExpenseController(ExpenseService service, ExpenseRepository expenses, ExpenseCategoryRepository categories) {
        this.service = service;
        this.expenses = expenses;
        this.categories = categories;
    }

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return categories.findAllByOrderByNameAsc().stream()
                .map(c -> new CategoryResponse(c.getId(), c.getName(), c.isActive())).toList();
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> list(
            @RequestParam(required = false) ExpenseStatus status,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String dateField,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return PageResponse.of(service.search(status, categoryId, q, dateField, from, to,
                Pages.of(page, size, sort, SORTS, Sort.by("dueDate").and(Sort.by("id")))), service::toResponse);
    }

    @GetMapping("/{id}")
    public ExpenseResponse get(@PathVariable Long id) {
        return service.toResponse(service.get(id));
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> create(@RequestHeader(Idempotency.HEADER) String key,
                                                  @Valid @RequestBody ExpenseRequest req) {
        String k = Idempotency.require(key);
        ExpenseService.Result r;
        try {
            r = service.create(req, k);
        } catch (DataIntegrityViolationException e) {
            Expense existing = expenses.findByIdempotencyKey(k).orElseThrow(() -> e);
            r = new ExpenseService.Result(service.get(existing.getId()), false);
        }
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(service.toResponse(r.expense()));
    }

    @PutMapping("/{id}")
    public ExpenseResponse update(@PathVariable Long id, @Valid @RequestBody ExpenseRequest req) {
        return service.toResponse(service.update(id, req));
    }

    @PostMapping("/{id}/pay")
    public ExpenseResponse pay(@PathVariable Long id, @Valid @RequestBody PayExpenseRequest req) {
        return service.toResponse(service.pay(id, req.paidDate(), req.paymentMethod()));
    }

    @PostMapping("/{id}/cancel")
    public ExpenseResponse cancel(@PathVariable Long id, @Valid @RequestBody CancelExpenseRequest req) {
        return service.toResponse(service.cancel(id, req.reason()));
    }
}
