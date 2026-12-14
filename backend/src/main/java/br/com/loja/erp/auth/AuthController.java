package br.com.loja.erp.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.loja.erp.auth.AuthDtos.ChangePasswordRequest;
import br.com.loja.erp.auth.AuthDtos.LoginRequest;
import br.com.loja.erp.auth.AuthDtos.MeResponse;
import br.com.loja.erp.security.AuthCookies;
import br.com.loja.erp.security.AuthenticatedUser;
import br.com.loja.erp.security.CurrentUser;
import br.com.loja.erp.user.User;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService service;
    private final AuthCookies cookies;

    public AuthController(AuthService service, AuthCookies cookies) {
        this.service = service;
        this.cookies = cookies;
    }

    @PostMapping("/login")
    public ResponseEntity<MeResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        AuthService.LoginResult result = service.login(req.email(), req.password(), http.getRemoteAddr());
        User u = result.user();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.session(result.token()).toString())
                .body(new MeResponse(u.getId(), u.getName(), u.getEmail(), u.getRole()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        service.logout();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookies.clear().toString()).build();
    }

    @GetMapping("/me")
    public MeResponse me() {
        AuthenticatedUser u = CurrentUser.get();
        return new MeResponse(u.id(), u.name(), u.email(), u.role());
    }

    /** Garante que o cookie XSRF-TOKEN exista antes do primeiro POST do frontend. */
    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken token) {
        token.getToken();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        String token = service.changePassword(req.currentPassword(), req.newPassword());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookies.session(token).toString()).build();
    }
}
