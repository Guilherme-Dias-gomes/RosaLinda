package br.com.loja.erp.catalog;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class CatalogDtos {

    private CatalogDtos() {}

    public record CategoryRequest(@NotBlank @Size(max = 80) String name, Boolean active) {}

    public record CategoryResponse(Long id, String name, boolean active) {
        public static CategoryResponse from(Category c) {
            return new CategoryResponse(c.getId(), c.getName(), c.isActive());
        }
    }

    public record ProductRequest(
            @NotBlank @Size(max = 60) String sku,
            @Size(max = 60) String barcode,
            @NotBlank @Size(max = 160) String name,
            @NotNull Long categoryId,
            @Size(max = 80) String brand,
            @Size(max = 1000) String description,
            @Size(max = 60) String variationGroup,
            @Size(max = 20) String size,
            @Size(max = 40) String color,
            @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal costPrice,
            @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal salePrice,
            @NotNull @Min(0) @Max(1_000_000) Integer minStock,
            /** Somente na criacao: gera movimentacao de ENTRADA. */
            @Min(0) @Max(1_000_000) Integer initialStock,
            Boolean active) {}

    /** costPrice e nulo para quem nao e ADMIN. */
    public record ProductResponse(Long id, String sku, String barcode, String name, Long categoryId,
                                  String categoryName, String brand, String description, String variationGroup,
                                  String size, String color, BigDecimal costPrice, BigDecimal salePrice,
                                  int stockQuantity, int minStock, boolean lowStock, boolean active,
                                  Instant createdAt, Instant updatedAt) {
        public static ProductResponse from(Product p, boolean showCost) {
            return new ProductResponse(p.getId(), p.getSku(), p.getBarcode(), p.getName(), p.getCategory().getId(),
                    p.getCategory().getName(), p.getBrand(), p.getDescription(), p.getVariationGroup(), p.getSize(),
                    p.getColor(), showCost ? p.getCostPrice() : null, p.getSalePrice(), p.getStockQuantity(),
                    p.getMinStock(), p.getStockQuantity() <= p.getMinStock(), p.isActive(), p.getCreatedAt(),
                    p.getUpdatedAt());
        }
    }
}
