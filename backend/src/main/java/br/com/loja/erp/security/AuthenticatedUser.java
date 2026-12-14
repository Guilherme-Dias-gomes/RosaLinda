package br.com.loja.erp.security;

import br.com.loja.erp.user.Role;

/** Principal disponivel no SecurityContext. Nao contem senha nem token. */
public record AuthenticatedUser(Long id, String name, String email, Role role) {
    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
