package br.com.loja.erp.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/** Le o JWT do cookie HttpOnly. O endpoint de login ignora cookies antigos/expirados. */
public class CookieBearerTokenResolver {

    public String resolve(HttpServletRequest request) {
        if (request.getRequestURI().endsWith("/api/v1/auth/login")) {
            return null;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie c : cookies) {
            if (AuthCookies.SESSION_COOKIE.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
                return c.getValue();
            }
        }
        return null;
    }
}
