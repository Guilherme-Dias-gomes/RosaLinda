package br.com.loja.erp.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.audit.AuditService;
import br.com.loja.erp.common.BusinessException;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.security.CurrentUser;
import br.com.loja.erp.security.JwtService;
import br.com.loja.erp.security.LoginAttemptService;
import br.com.loja.erp.user.User;
import br.com.loja.erp.user.UserRepository;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    public record LoginResult(User user, String token) {}

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginAttemptService attempts;
    private final AuditService audit;
    /** Hash ficticio para igualar o tempo de resposta quando o e-mail nao existe. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt,
                       LoginAttemptService attempts, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.attempts = attempts;
        this.audit = audit;
        this.dummyHash = encoder.encode("senha-ficticia-para-tempo-constante");
    }

    @Transactional(readOnly = true)
    public LoginResult login(String email, String password, String ip) {
        if (attempts.isBlocked(email, ip)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "LOGIN_BLOQUEADO",
                    "Muitas tentativas de login. Aguarde alguns minutos e tente novamente.");
        }
        User user = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        boolean ok;
        if (user == null) {
            encoder.matches(password, dummyHash);
            ok = false;
        } else {
            ok = encoder.matches(password, user.getPasswordHash()) && user.isActive();
        }
        if (!ok) {
            attempts.failed(email, ip);
            log.info("Falha de login (usuario {})", user == null ? "inexistente" : user.getId());
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "CREDENCIAIS_INVALIDAS", "E-mail ou senha invalidos.");
        }
        attempts.succeeded(email, ip);
        return new LoginResult(user, jwt.issue(user));
    }

    @Transactional
    public void logout() {
        Long id = CurrentUser.idOrNull();
        if (id != null) {
            users.findById(id).ifPresent(User::revokeTokens);
        }
    }

    /** Troca a propria senha e devolve um novo token (os antigos sao revogados). */
    @Transactional
    public String changePassword(String currentPassword, String newPassword) {
        User user = users.findById(CurrentUser.get().id()).orElseThrow(() -> new NotFoundException("Usuario nao encontrado."));
        if (!encoder.matches(currentPassword, user.getPasswordHash())) {
            throw BusinessException.badRequest("SENHA_ATUAL_INVALIDA", "Senha atual incorreta.");
        }
        user.setPasswordHash(encoder.encode(newPassword));
        user.revokeTokens();
        audit.log("ALTERAR_SENHA", "USER", user.getId(), "Senha alterada pelo proprio usuario");
        users.flush();
        return jwt.issue(user);
    }
}
