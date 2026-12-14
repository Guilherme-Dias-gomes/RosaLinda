package br.com.loja.erp.customer;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class CustomerDtos {

    private CustomerDtos() {}

    public record CustomerRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 30) @Pattern(regexp = "^[0-9()+\\-\\s]*$", message = "Telefone invalido") String phone,
            @Email @Size(max = 160) String email,
            @Pattern(regexp = "^$|^[0-9.\\-]{11,14}$", message = "CPF invalido") String cpf,
            @Size(max = 300) String address,
            @Size(max = 1000) String notes) {}

    public record CustomerResponse(Long id, String name, String phone, String email, String cpf, String address,
                                   String notes, boolean active, Instant createdAt) {
        public static CustomerResponse from(Customer c) {
            return new CustomerResponse(c.getId(), c.getName(), c.getPhone(), c.getEmail(), c.getCpf(),
                    c.getAddress(), c.getNotes(), c.isActive(), c.getCreatedAt());
        }
    }

    /** Item da listagem: inclui saldo devedor e valor vencido, calculados pelo backend. */
    public record CustomerListItem(Long id, String name, String phone, String email, boolean active,
                                   BigDecimal balance, BigDecimal overdueAmount) {}
}
