package br.com.loja.erp.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.user.Role;
import br.com.loja.erp.user.User;
import br.com.loja.erp.user.UserRepository;

/**
 * Cria o primeiro administrador a partir de variaveis de ambiente, somente se nao houver
 * nenhum usuario. Evita senha padrao versionada no codigo ou nas migrations.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    public AdminBootstrap(UserRepository users, PasswordEncoder encoder, AppProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        AppProperties.Bootstrap b = props.bootstrap();
        if (b == null || isBlank(b.adminEmail()) || isBlank(b.adminPassword())) {
            log.warn("Nenhum usuario cadastrado. Defina APP_BOOTSTRAP_ADMIN_EMAIL e APP_BOOTSTRAP_ADMIN_PASSWORD "
                    + "para criar o primeiro administrador.");
            return;
        }
        if (b.adminPassword().length() < 12) {
            log.error("APP_BOOTSTRAP_ADMIN_PASSWORD deve ter pelo menos 12 caracteres. Administrador NAO criado.");
            return;
        }
        User u = new User();
        u.setName(isBlank(b.adminName()) ? "Administrador" : b.adminName());
        u.setEmail(b.adminEmail().trim().toLowerCase());
        u.setPasswordHash(encoder.encode(b.adminPassword()));
        u.setRole(Role.ADMIN);
        users.save(u);
        log.info("Administrador inicial criado (id={}). Remova APP_BOOTSTRAP_ADMIN_PASSWORD do ambiente.", u.getId());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
