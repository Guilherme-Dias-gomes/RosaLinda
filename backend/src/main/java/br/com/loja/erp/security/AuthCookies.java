package br.com.loja.erp.security;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import br.com.loja.erp.config.AppProperties;

@Component
public class AuthCookies {

    public static final String SESSION_COOKIE = "ERP_SESSION";

    private final AppProperties props;

    public AuthCookies(AppProperties props) {
        this.props = props;
    }

    public ResponseCookie session(String token) {
        return ResponseCookie.from(SESSION_COOKIE, token)
                .httpOnly(true)
                .secure(props.security().cookieSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(props.security().tokenTtl())
                .build();
    }

    public ResponseCookie clear() {
        return ResponseCookie.from(SESSION_COOKIE, "")
                .httpOnly(true)
                .secure(props.security().cookieSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(0)
                .build();
    }
}
