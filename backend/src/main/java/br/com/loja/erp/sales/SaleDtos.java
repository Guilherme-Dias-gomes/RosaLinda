package br.com.loja.erp.sales;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import br.com.loja.erp.finance.FinanceDtos.InstallmentView;
import br.com.loja.erp.finance.PaymentMethod;

public final class SaleDtos {

    private SaleDtos() {}

    public record ItemRequest(@NotNull Long productId, @NotNull @Min(1) @Max(10_000) Integer quantity) {}

    public record SaleRequest(
            Long customerId,
            @NotEmpty @Size(max = 200) List<@Valid ItemRequest> items,
            @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal discount,
            /** Valor pago no ato (0 = fiado). */
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal paidNow,
            PaymentMethod paymentMethod,
            /** Numero de parcelas para o saldo restante (1 = pagamento unico posterior). */
            @Min(1) @Max(24) Integer installments,
            LocalDate firstDueDate,
            /** Total que o vendedor viu na tela; se o preco mudou, a venda e recusada (409). */
            @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal expectedTotal,
            @Size(max = 500) String notes) {}

    public record CancelRequest(@NotBlank @Size(max = 500) String reason) {}

    /** PAGA, PARCIAL, PENDENTE (fiado sem pagamento) ou CANCELADA: derivado dos registros financeiros. */
    public enum FinancialStatus { PAGA, PARCIAL, PENDENTE, CANCELADA }

    public record SaleItemResponse(Long id, Long productId, String productName, String sku, int quantity,
                                   BigDecimal unitPrice, BigDecimal total) {}

    public record SaleSummary(Long id, Long number, Long customerId, String customerName, Long userId,
                              String userName, SaleStatus status, FinancialStatus financialStatus,
                              BigDecimal total, BigDecimal paid, BigDecimal remaining, Instant date) {}

    public record SaleDetail(SaleSummary summary, BigDecimal subtotal, BigDecimal discount, String notes,
                             Instant cancelledAt, String cancelReason, String cancelledByName,
                             List<SaleItemResponse> items, List<InstallmentView> installments) {}
}
