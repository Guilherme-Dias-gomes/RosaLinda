package br.com.loja.erp.sales;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
import br.com.loja.erp.common.PageResponse;
import br.com.loja.erp.common.Pages;
import br.com.loja.erp.sales.SaleDtos.CancelRequest;
import br.com.loja.erp.sales.SaleDtos.SaleDetail;
import br.com.loja.erp.sales.SaleDtos.SaleRequest;
import br.com.loja.erp.sales.SaleDtos.SaleSummary;

@RestController
@RequestMapping("/api/v1/sales")
@PreAuthorize("hasAnyRole('ADMIN','VENDEDOR')")
public class SaleController {

    private final SaleService service;
    private final SaleViews views;
    private final SaleRepository sales;
    private final Clock clock;

    public SaleController(SaleService service, SaleViews views, SaleRepository sales, Clock clock) {
        this.service = service;
        this.views = views;
        this.sales = sales;
        this.clock = clock;
    }

    @GetMapping
    public PageResponse<SaleSummary> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) SaleStatus status,
            @RequestParam(required = false) Long number,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        DateRange range = DateRange.optional(from, to, clock);
        return PageResponse.of(views.search(customerId, status, number, range.start(), range.endExclusive(),
                Pages.of(page, size, null, Map.of(), Sort.unsorted())));
    }

    @GetMapping("/{id}")
    public SaleDetail get(@PathVariable Long id) {
        return views.detail(id);
    }

    /** Confirma a venda. Exige Idempotency-Key; repetir a chave devolve a venda existente (200). */
    @PostMapping
    public ResponseEntity<SaleDetail> create(@RequestHeader(Idempotency.HEADER) String key,
                                             @Valid @RequestBody SaleRequest req) {
        String k = Idempotency.require(key);
        SaleService.Result result;
        try {
            result = service.create(req, k);
        } catch (DataIntegrityViolationException e) {
            Sale existing = sales.findByIdempotencyKey(k).orElseThrow(() -> e);
            result = new SaleService.Result(existing, false);
        }
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(views.detail(result.sale().getId()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public SaleDetail cancel(@PathVariable Long id, @Valid @RequestBody CancelRequest req) {
        service.cancel(id, req.reason());
        return views.detail(id);
    }
}
