package br.com.loja.erp.security;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import br.com.loja.erp.config.AppProperties;

/**
 * Limita tentativas de login por (e-mail + IP). Em memoria: adequado para instancia unica.
 * Com mais instancias, mover para o banco ou um cache compartilhado.
 */
@Service
public class LoginAttemptService {

    private record Attempts(int count, Instant firstFailure) {}

    private final Map<String, Attempts> failures = new ConcurrentHashMap<>();
    private final AppProperties props;
    private final Clock clock;

    public LoginAttemptService(AppProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
    }

    public boolean isBlocked(String email, String ip) {
        Attempts a = failures.get(key(email, ip));
        if (a == null) {
            return false;
        }
        if (expired(a)) {
            failures.remove(key(email, ip));
            return false;
        }
        return a.count() >= props.security().loginMaxAttempts();
    }

    public void failed(String email, String ip) {
        failures.compute(key(email, ip), (k, a) ->
                a == null || expired(a) ? new Attempts(1, clock.instant()) : new Attempts(a.count() + 1, a.firstFailure()));
        if (failures.size() > 10_000) {
            failures.entrySet().removeIf(e -> expired(e.getValue()));
        }
    }

    public void succeeded(String email, String ip) {
        failures.remove(key(email, ip));
    }

    private boolean expired(Attempts a) {
        return a.firstFailure().plus(props.security().loginLockDuration()).isBefore(clock.instant());
    }

    private static String key(String email, String ip) {
        return (email == null ? "" : email.trim().toLowerCase()) + "|" + ip;
    }
}
