package br.com.loja.erp.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Autentica a requisicao a partir do JWT no cookie HttpOnly.
 * Nao usamos o DSL oauth2ResourceServer porque ele desativa a protecao CSRF para requisicoes
 * com token, o que e correto para cabecalho Authorization, mas NAO para cookie (enviado
 * automaticamente pelo navegador). Token invalido/expirado/revogado = requisicao anonima (401
 * nos endpoints protegidos).
 */
public class JwtCookieAuthenticationFilter extends OncePerRequestFilter {

    private final CookieBearerTokenResolver resolver = new CookieBearerTokenResolver();
    private final JwtDecoder decoder;
    private final UserJwtAuthenticationConverter converter;

    public JwtCookieAuthenticationFilter(JwtDecoder decoder, UserJwtAuthenticationConverter converter) {
        this.decoder = decoder;
        this.converter = converter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = resolver.resolve(request);
        if (token != null) {
            try {
                Jwt jwt = decoder.decode(token);
                AbstractAuthenticationToken auth = converter.convert(jwt);
                SecurityContext ctx = SecurityContextHolder.createEmptyContext();
                ctx.setAuthentication(auth);
                SecurityContextHolder.setContext(ctx);
            } catch (JwtException | AuthenticationException e) {
                SecurityContextHolder.clearContext();
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
