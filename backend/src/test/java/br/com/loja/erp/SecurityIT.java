package br.com.loja.erp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Testes 15, 19 e 20: autenticacao, autorizacao por perfil, CSRF, revogacao e bloqueio de login. */
class SecurityIT extends IntegrationTest {

    @Test
    void semAutenticacaoRetorna401() throws Exception {
        for (String url : new String[] {"/api/v1/customers", "/api/v1/sales", "/api/v1/payments",
                "/api/v1/dashboard", "/api/v1/reports/vendas", "/api/v1/users", "/api/v1/auth/me"}) {
            mvc.perform(get(url)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("NAO_AUTENTICADO"));
        }
        mvc.perform(get("/api/v1/customers").cookie(new Cookie("ERP_SESSION", "token.invalido.qualquer")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void healthCheckPublicoSemDetalhes() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    @Test
    void loginEmiteCookieHttpOnlySameSiteStrict() throws Exception {
        Cookie xsrf = csrfCookie();
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly("ERP_SESSION", true))
                .andExpect(cookie().sameSite("ERP_SESSION", "Strict"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"errada\"}".formatted(ADMIN_EMAIL)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("CREDENCIAIS_INVALIDAS"));
        org.assertj.core.api.Assertions.assertThat(xsrf).isNotNull();
    }

    @Test
    void escritaSemTokenCsrfEhBloqueada() throws Exception {
        Session s = admin();
        mvc.perform(post("/api/v1/customers").cookie(s.session()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ataque CSRF\"}")).andExpect(status().isForbidden());
    }

    @Test
    void vendedorNaoAcessaOperacoesAdministrativas() throws Exception {
        Session admin = admin();
        long c = createCustomer(admin, "Cliente Perm");
        long p = createProduct(admin, "50.00", 5);
        long saleId = ((Number) json(sell(admin, c, p, 1, "10", "PIX", 1), "$.summary.id")).longValue();
        long payId = ((Number) json(getAs(admin, "/api/v1/payments?saleId=" + saleId), "$.content[0].id")).longValue();

        Session seller = seller();
        getAs(seller, "/api/v1/users").andExpect(status().isForbidden());
        getAs(seller, "/api/v1/dashboard").andExpect(status().isForbidden());
        getAs(seller, "/api/v1/reports/vendas").andExpect(status().isForbidden());
        getAs(seller, "/api/v1/reports/vendas/csv").andExpect(status().isForbidden());
        getAs(seller, "/api/v1/expenses").andExpect(status().isForbidden());
        postAs(seller, "/api/v1/sales/" + saleId + "/cancel", "{\"reason\":\"x\"}").andExpect(status().isForbidden());
        postAs(seller, "/api/v1/payments/" + payId + "/reverse", "{\"reason\":\"x\"}").andExpect(status().isForbidden());
        postAs(seller, "/api/v1/users", "{\"name\":\"X\",\"email\":\"x@x.com\",\"password\":\"12345678\",\"role\":\"ADMIN\"}")
                .andExpect(status().isForbidden());
        postAs(seller, "/api/v1/customers/" + c + "/deactivate", null).andExpect(status().isForbidden());

        // operacoes permitidas ao vendedor
        getAs(seller, "/api/v1/customers/" + c + "/balance").andExpect(status().isOk());
        sell(seller, c, p, 1, "0", null, 1).andExpect(status().isCreated());
        postIdem(seller, "/api/v1/payments", key(), "{\"customerId\":%d,\"amount\":5,\"method\":\"PIX\"}".formatted(c))
                .andExpect(status().isCreated());
    }

    @Test
    void logoutRevogaOTokenMesmoQueOCookieSejaReutilizado() throws Exception {
        Session s = admin();
        getAs(s, "/api/v1/auth/me").andExpect(status().isOk());
        postAs(s, "/api/v1/auth/logout", null).andExpect(status().isNoContent());
        getAs(s, "/api/v1/auth/me").andExpect(status().isUnauthorized());
    }

    @Test
    void usuarioDesativadoPerdeAcessoImediatamente() throws Exception {
        Session admin = admin();
        String email = "desat-" + UUID.randomUUID() + "@test.local";
        long userId = id(postAs(admin, "/api/v1/users", """
                {"name":"Temp","email":"%s","password":"Senha-Temp-1","role":"VENDEDOR"}
                """.formatted(email)).andExpect(status().isCreated()));
        Session temp = login(email, "Senha-Temp-1");
        getAs(temp, "/api/v1/customers").andExpect(status().isOk());
        putAs(admin, "/api/v1/users/" + userId, """
                {"name":"Temp","email":"%s","role":"VENDEDOR","active":false}
                """.formatted(email)).andExpect(status().isOk());
        getAs(temp, "/api/v1/customers").andExpect(status().isUnauthorized());
    }

    @Test
    void bloqueiaAposMuitasTentativasDeLogin() throws Exception {
        String email = "brute-" + UUID.randomUUID() + "@test.local";
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"%s\",\"password\":\"x\"}".formatted(email)))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"x\"}".formatted(email)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void naoPermiteRemoverUltimoAdmin() throws Exception {
        Session admin = admin();
        long adminId = ((Number) json(getAs(admin, "/api/v1/auth/me"), "$.id")).longValue();
        putAs(admin, "/api/v1/users/" + adminId, """
                {"name":"Admin Teste","email":"%s","role":"VENDEDOR","active":true}
                """.formatted(ADMIN_EMAIL)).andExpect(status().isConflict());
    }

    @Test
    void errosNaoExpoemDetalhesInternos() throws Exception {
        Session s = admin();
        getAs(s, "/api/v1/customers/999999999").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());
        postAs(s, "/api/v1/customers", "{json invalido").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUISICAO_INVALIDA"));
    }
}
