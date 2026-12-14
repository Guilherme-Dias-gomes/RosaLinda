package br.com.loja.erp.stock;

import java.time.Instant;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class StockDtos {

    private StockDtos() {}

    public record EntryRequest(@NotNull Long productId, @NotNull @Min(1) @Max(1_000_000) Integer quantity,
                               @Size(max = 500) String reason) {}

    public record AdjustmentRequest(@NotNull Long productId,
                                    @NotNull @Min(-1_000_000) @Max(1_000_000) Integer delta,
                                    @NotBlank @Size(max = 500) String reason) {}

    public record MovementResponse(Long id, Long productId, String productName, String productSku, MovementType type,
                                   int quantity, int balanceAfter, String reason, Long saleId, Long userId,
                                   String userName, Instant createdAt) {}
}
