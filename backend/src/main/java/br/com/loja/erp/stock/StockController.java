package br.com.loja.erp.stock;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.loja.erp.common.DateRange;
import br.com.loja.erp.common.PageResponse;
import br.com.loja.erp.common.Pages;
import br.com.loja.erp.stock.StockDtos.AdjustmentRequest;
import br.com.loja.erp.stock.StockDtos.EntryRequest;
import br.com.loja.erp.stock.StockDtos.MovementResponse;

@RestController
@RequestMapping("/api/v1/stock")
public class StockController {

    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt");

    private final StockService service;
    private final StockMovementRepository movements;
    private final Clock clock;

    public StockController(StockService service, StockMovementRepository movements, Clock clock) {
        this.service = service;
        this.movements = movements;
        this.clock = clock;
    }

    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> entry(@Valid @RequestBody EntryRequest req) {
        StockMovement m = service.registerEntry(req.productId(), req.quantity(), req.reason());
        return Map.of("movementId", m.getId(), "balanceAfter", m.getBalanceAfter());
    }

    @PostMapping("/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> adjust(@Valid @RequestBody AdjustmentRequest req) {
        StockMovement m = service.registerAdjustment(req.productId(), req.delta(), req.reason());
        return Map.of("movementId", m.getId(), "balanceAfter", m.getBalanceAfter());
    }

    @GetMapping("/movements")
    @PreAuthorize("hasAnyRole('ADMIN','VENDEDOR')")
    @Transactional(readOnly = true)
    public PageResponse<MovementResponse> movements(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) MovementType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        DateRange range = DateRange.optional(from, to, clock);
        return PageResponse.of(movements.search(productId, type, range.start(), range.endExclusive(),
                Pages.of(page, size, null, SORTS, Sort.by("createdAt").descending().and(Sort.by("id").descending()))));
    }
}
