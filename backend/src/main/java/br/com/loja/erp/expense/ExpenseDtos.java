package br.com.loja.erp.expense;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ExpenseDtos {

    private ExpenseDtos() {}

    public record ExpenseRequest(
            @NotBlank @Size(max = 200) String description,
            @NotNull Long categoryId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotNull LocalDate competenceDate,
            @NotNull LocalDate dueDate,
            /** Preenchido quando a despesa ja foi paga no cadastro. */
            LocalDate paidDate,
            ExpensePaymentMethod paymentMethod,
            @Size(max = 1000) String notes) {}

    public record PayExpenseRequest(@NotNull LocalDate paidDate, @NotNull ExpensePaymentMethod paymentMethod) {}

    public record CancelExpenseRequest(@NotBlank @Size(max = 500) String reason) {}

    public record CategoryResponse(Long id, String name, boolean active) {}

    public record ExpenseResponse(Long id, String description, Long categoryId, String categoryName,
                                  BigDecimal amount, LocalDate competenceDate, LocalDate dueDate, LocalDate paidDate,
                                  ExpensePaymentMethod paymentMethod, ExpenseStatus status, boolean overdue,
                                  String notes, Instant createdAt) {}
}
