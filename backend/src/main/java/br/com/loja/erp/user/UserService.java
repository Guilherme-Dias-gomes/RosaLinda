package br.com.loja.erp.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.security.CurrentUser;
import br.com.loja.erp.user.UserDtos.CreateUserRequest;
import br.com.loja.erp.user.UserDtos.UpdateUserRequest;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public UserService(UserRepository users, PasswordEncoder encoder, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<User> search(String q, Pageable pageable) {
        return users.search(q == null || q.isBlank() ? null : q.trim(), pageable);
    }

    @Transactional(readOnly = true)
    public User get(Long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("Usuario nao encontrado."));
    }

    @Transactional
    public User create(CreateUserRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.emailInUse(email, null)) {
            throw new BusinessException("EMAIL_EM_USO", "Ja existe um usuario com este e-mail.");
        }
        User u = new User();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRole(req.role());
        u.setActive(true);
        users.save(u);
        audit.log("CRIAR_USUARIO", "USER", u.getId(), "perfil=" + u.getRole());
        return u;
    }

    @Transactional
    public User update(Long id, UpdateUserRequest req) {
        User u = get(id);
        String email = req.email().trim().toLowerCase();
        if (users.emailInUse(email, id)) {
            throw new BusinessException("EMAIL_EM_USO", "Ja existe um usuario com este e-mail.");
        }
        boolean removingAdmin = u.getRole() == Role.ADMIN && u.isActive() && (req.role() != Role.ADMIN || !req.active());
        if (removingAdmin && users.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new BusinessException("ULTIMO_ADMIN", "Nao e possivel remover o ultimo administrador ativo.");
        }
        if (id.equals(CurrentUser.idOrNull()) && (!req.active() || req.role() != u.getRole())) {
            throw new BusinessException("AUTO_ALTERACAO", "Voce nao pode desativar ou alterar o perfil do seu proprio usuario.");
        }
        boolean permissionChanged = u.getRole() != req.role() || u.isActive() != req.active();
        String details = "perfil " + u.getRole() + "->" + req.role() + ", ativo " + u.isActive() + "->" + req.active();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setRole(req.role());
        u.setActive(req.active());
        if (permissionChanged) {
            u.revokeTokens();
            audit.log("ALTERAR_PERMISSAO", "USER", u.getId(), details);
        } else {
            audit.log("ALTERAR_USUARIO", "USER", u.getId(), null);
        }
        return u;
    }

    /** Recuperacao de acesso no MVP: o ADMIN define uma nova senha; sessoes antigas sao revogadas. */
    @Transactional
    public void resetPassword(Long id, String newPassword) {
        User u = get(id);
        u.setPasswordHash(encoder.encode(newPassword));
        u.revokeTokens();
        audit.log("REDEFINIR_SENHA", "USER", u.getId(), "Senha redefinida por administrador");
    }
}
