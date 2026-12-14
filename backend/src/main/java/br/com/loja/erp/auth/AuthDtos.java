package br.com.loja.erp.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import br.com.loja.erp.user.Role;

public final class AuthDtos {

    private AuthDtos() {}

    public record LoginRequest(@NotBlank @Size(max = 160) String email,
                               @NotBlank @Size(max = 72) String password) {}

    public record MeResponse(Long id, String name, String email, Role role) {}

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 72) String currentPassword,
            @NotBlank @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres") String newPassword) {}
}
