package br.com.loja.erp.security;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import br.com.loja.erp.user.User;
import br.com.loja.erp.user.UserRepository;

/**
 * Converte um JWT valido em usuario autenticado. Recarrega o usuario a cada requisicao para
 * respeitar desativacao, troca de perfil e revogacao (token_version) imediatamente.
 */
public class UserJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository users;

    public UserJwtAuthenticationConverter(UserRepository users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        if (!JwtService.ISSUER.equals(jwt.getClaimAsString("iss"))) {
            throw new BadCredentialsException("Emissor invalido");
        }
        long userId;
        try {
            userId = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new BadCredentialsException("Token invalido");
        }
        Object ver = jwt.getClaim(JwtService.CLAIM_VERSION);
        User user = users.findById(userId).orElseThrow(() -> new BadCredentialsException("Usuario inexistente"));
        if (!user.isActive() || !(ver instanceof Number n) || n.intValue() != user.getTokenVersion()) {
            throw new BadCredentialsException("Sessao revogada");
        }
        AuthenticatedUser principal = new AuthenticatedUser(user.getId(), user.getName(), user.getEmail(), user.getRole());
        return UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
    }
}
