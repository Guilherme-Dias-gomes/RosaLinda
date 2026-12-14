package br.com.loja.erp.finance;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class FinanceDtos {

    private FinanceDtos() {}

    /** Parcela com saldo calculado a partir das alocacoes de pagamentos validos. */
    public record InstallmentView(Long installmentId, Long saleId, Long saleNumber, Long customerId,
                                  String customerName, int number, LocalDate dueDate, BigDecimal amount,
                                  BigDecimal paid, BigDecimal remaining, boolean overdue, long daysOverdue) {}

    public record CustomerBalance(Long customerId, BigDecimal totalPurchased, BigDecimal totalPaid,
                                  BigDecimal balance, BigDecimal overdueAmount, long openInstallments,
                                  long overdueInstallments, Instant lastPurchaseAt, Instant lastPaymentAt) {}

    /** Demonstrativo de debitos: de onde vem cada valor em aberto. */
    public record DebtStatement(CustomerBalance summary, List<SaleDebt> sales, LocalDate generatedOn) {}

    public record SaleDebt(Long saleId, Long saleNumber, Instant date, BigDecimal total, BigDecimal paid,
                           BigDecimal remaining, List<InstallmentView> installments) {}

    public record PaymentRequest(
            @NotNull Long customerId,
            Long saleId,
            @NotNull @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotNull PaymentMethod method,
            @Size(max = 500) String notes) {}

    public record ReversalRequest(@NotBlank @Size(max = 500) String reason) {}

    public record AllocationView(Long installmentId, Long saleId, Long saleNumber, int installmentNumber,
                                 BigDecimal amount) {}

    public record PaymentResponse(Long id, Long customerId, String customerName, Long saleId, Long saleNumber,
                                  BigDecimal amount, PaymentMethod method, PaymentStatus status, Instant paidAt,
                                  Long userId, String userName, String notes, Instant reversedAt,
                                  String reversalReason, List<AllocationView> allocations,
                                  BigDecimal customerBalanceAfter) {}

    public record DebtorView(Long customerId, String customerName, String phone, BigDecimal balance,
                             BigDecimal overdueAmount, LocalDate oldestDueDate) {}
}
