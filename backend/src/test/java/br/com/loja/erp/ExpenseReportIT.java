package br.com.loja.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/** Contas a pagar, dashboard e relatorios (faturamento x recebimentos x a receber). */
class ExpenseReportIT extends IntegrationTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("America/Sao_Paulo"));

    @Test
    void despesaPendentePagaECanceladaComIdempotencia() throws Exception {
        Session s = admin();
        String k = key();
        String body = """
                {"description":"Aluguel dezembro","categoryId":2,"amount":1500.00,"competenceDate":"%s","dueDate":"%s"}
                """.formatted(TODAY, TODAY.plusDays(5));
        long id = id(postIdem(s, "/api/v1/expenses", k, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDENTE")));
        postIdem(s, "/api/v1/expenses", k, body).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        postAs(s, "/api/v1/expenses/" + id + "/pay", "{\"paidDate\":\"%s\",\"paymentMethod\":\"PIX\"}".formatted(TODAY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAGA"));
        postAs(s, "/api/v1/expenses/" + id + "/pay", "{\"paidDate\":\"%s\",\"paymentMethod\":\"PIX\"}".formatted(TODAY))
                .andExpect(status().isConflict());
        long id2 = id(postIdem(s, "/api/v1/expenses", key(), body.replace("Aluguel", "Energia")));
        postAs(s, "/api/v1/expenses/" + id2 + "/cancel", "{\"reason\":\"Lancado em duplicidade\"}")
                .andExpect(jsonPath("$.status").value("CANCELADA"));
        getAs(s, "/api/v1/expenses?status=PAGA&dateField=PAID&from=" + TODAY + "&to=" + TODAY)
                .andExpect(status().isOk());
    }

    @Test
    void dashboardDiferenciaFaturamentoRecebimentoEAReceber() throws Exception {
        Session s = admin();
        String url = "/api/v1/dashboard?from=" + TODAY + "&to=" + TODAY;
        double revenue0 = ((Number) json(getAs(s, url), "$.revenue")).doubleValue();
        double received0 = ((Number) json(getAs(s, url), "$.received")).doubleValue();
        double receivable0 = ((Number) json(getAs(s, url), "$.totalReceivable")).doubleValue();

        long c = createCustomer(s, "Cliente Dashboard");
        long p = createProduct(s, "200.00", 5);
        sell(s, c, p, 1, "50.00", "PIX", 1);

        getAs(s, url).andExpect(status().isOk())
                .andExpect(jsonPath("$.revenue").value(revenue0 + 200.0))
                .andExpect(jsonPath("$.received").value(received0 + 50.0))
                .andExpect(jsonPath("$.totalReceivable").value(receivable0 + 150.0))
                .andExpect(jsonPath("$.daily.length()").value(1));
    }

    @Test
    void relatoriosECsv() throws Exception {
        Session s = admin();
        long p = createProduct(s, "15.00", "6.00", 10);
        sell(s, null, p, 2, "30.00", "DINHEIRO", 1);
        String range = "?from=" + TODAY + "&to=" + TODAY;
        getAs(s, "/api/v1/reports").andExpect(jsonPath("$.length()").value(12));
        getAs(s, "/api/v1/reports/produtos-mais-vendidos" + range).andExpect(status().isOk())
                .andExpect(jsonPath("$.columns[5].key").value("lucro_bruto"));
        for (String type : new String[] {"vendas", "recebimentos", "contas-receber", "parcelas-vencidas", "devedores",
                "contas-pagar", "despesas-categoria", "estoque-atual", "estoque-baixo", "movimentacoes-estoque",
                "fluxo-caixa"}) {
            getAs(s, "/api/v1/reports/" + type + range).andExpect(status().isOk());
        }
        String csv = getAs(s, "/api/v1/reports/vendas/csv" + range)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).contains("Venda;Data;Cliente").contains("30,00");
        getAs(s, "/api/v1/reports/inexistente").andExpect(status().isNotFound());
        getAs(s, "/api/v1/reports/vendas?from=2026-02-01&to=2026-01-01").andExpect(status().isBadRequest());
    }
}
