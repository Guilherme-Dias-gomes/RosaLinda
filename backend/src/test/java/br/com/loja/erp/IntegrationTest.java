package br.com.loja.erp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

/**
 * Base dos testes de integracao: PostgreSQL real (Testcontainers), Flyway, seguranca completa.
 * As requisicoes passam pelo login real (cookie HttpOnly) e pelo CSRF real.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public abstract class IntegrationTest {

    public static final String ADMIN_EMAIL = "admin@test.local";
    public static final String ADMIN_PASSWORD = "Admin-Test-12345";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    /** Sessao autenticada: cookie de sessao + token CSRF. */
    public record Session(Cookie session, Cookie xsrf) {}

    protected Session login(String email, String password) throws Exception {
        Cookie xsrf = csrfCookie();
        MvcResult r = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andReturn();
        if (r.getResponse().getStatus() != 200) {
            throw new IllegalStateException("Login falhou: " + r.getResponse().getStatus() + " "
                    + r.getResponse().getContentAsString());
        }
        return new Session(r.getResponse().getCookie("ERP_SESSION"), xsrf);
    }

    protected Session admin() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    /** Cria um VENDEDOR novo e devolve a sessao dele. */
    protected Session seller() throws Exception {
        String email = "vend-" + UUID.randomUUID() + "@test.local";
        perform(admin(), post("/api/v1/users"), """
                {"name":"Vendedor","email":"%s","password":"Vendedor-123","role":"VENDEDOR"}
                """.formatted(email)).andReturn();
        return login(email, "Vendedor-123");
    }

    protected Cookie csrfCookie() throws Exception {
        return mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    protected ResultActions perform(Session s, MockHttpServletRequestBuilder req, String body) throws Exception {
        req.cookie(s.session(), s.xsrf()).header("X-XSRF-TOKEN", s.xsrf().getValue());
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(req);
    }

    protected ResultActions getAs(Session s, String url) throws Exception {
        return perform(s, get(url), null);
    }

    protected ResultActions postAs(Session s, String url, String body) throws Exception {
        return perform(s, post(url), body);
    }

    protected ResultActions postIdem(Session s, String url, String key, String body) throws Exception {
        return perform(s, post(url).header("Idempotency-Key", key), body);
    }

    protected ResultActions putAs(Session s, String url, String body) throws Exception {
        return perform(s, put(url), body);
    }

    protected static String key() {
        return UUID.randomUUID().toString();
    }

    protected static <T> T json(ResultActions r, String path) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), path);
    }

    protected static long id(ResultActions r) throws Exception {
        return ((Number) json(r, "$.id")).longValue();
    }

    // ---- Fabricas de dados de teste ----

    protected long createCustomer(Session s, String name) throws Exception {
        return id(postAs(s, "/api/v1/customers", "{\"name\":\"%s\",\"phone\":\"(11) 98888-%04d\"}"
                .formatted(name, (int) (Math.random() * 10000))));
    }

    protected long createProduct(Session s, String price, int stock) throws Exception {
        return createProduct(s, price, "10.00", stock);
    }

    protected long createProduct(Session s, String price, String cost, int stock) throws Exception {
        String sku = "SKU-" + UUID.randomUUID().toString().substring(0, 8);
        return id(postAs(s, "/api/v1/products", """
                {"sku":"%s","name":"Produto %s","categoryId":1,"costPrice":%s,"salePrice":%s,"minStock":1,"initialStock":%d}
                """.formatted(sku, sku, cost, price, stock)));
    }

    protected int stockOf(long productId) {
        return jdbc.queryForObject("select stock_quantity from erp.products where id = ?", Integer.class, productId);
    }

    protected ResultActions sell(Session s, Long customerId, long productId, int qty, String paidNow, String method,
                                 int installments) throws Exception {
        return postIdem(s, "/api/v1/sales", key(), """
                {"customerId":%s,"items":[{"productId":%d,"quantity":%d}],"paidNow":%s,"paymentMethod":%s,
                 "installments":%d}
                """.formatted(customerId, productId, qty, paidNow, method == null ? "null" : "\"" + method + "\"",
                installments));
    }
}
