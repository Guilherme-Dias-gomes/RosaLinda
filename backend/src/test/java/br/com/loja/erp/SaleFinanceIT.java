package br.com.loja.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Testes 4-11, 13, 14, 16, 17: vendas, contas a receber, pagamentos, idempotencia,
 * cancelamento, estorno, rollback e arredondamento.
 */
class SaleFinanceIT extends IntegrationTest {

    @Test
    void vendaAVistaFicaPagaEReduzEstoque() throws Exception {
        Session s = admin();
        long p = createProduct(s, "49.90", 10);
        sell(s, null, p, 2, "99.80", "DINHEIRO", 1).andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.total").value(99.80))
                .andExpect(jsonPath("$.summary.financialStatus").value("PAGA"))
                .andExpect(jsonPath("$.summary.remaining").value(0.0))
                .andExpect(jsonPath("$.items[0].unitPrice").value(49.90));
        assertThat(stockOf(p)).isEqualTo(8);
    }

    @Test
    void exemploDoNegocio_250_paga100_depois50() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Exemplo");
        long p = createProduct(s, "250.00", 3);

        long saleId = id(sell(s, c, p, 1, "100.00", "PIX", 1).andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.financialStatus").value("PARCIAL"))
                .andExpect(jsonPath("$.summary.paid").value(100.0))
                .andExpect(jsonPath("$.summary.remaining").value(150.0))
                .andExpect(jsonPath("$.installments.length()").value(2)), "$.summary.id");
        assertThat(stockOf(p)).isEqualTo(2);
        getAs(s, "/api/v1/customers/" + c + "/balance")
                .andExpect(jsonPath("$.totalPurchased").value(250.0))
                .andExpect(jsonPath("$.totalPaid").value(100.0))
                .andExpect(jsonPath("$.balance").value(150.0));

        postIdem(s, "/api/v1/payments", key(), "{\"customerId\":%d,\"amount\":50.00,\"method\":\"DINHEIRO\"}".formatted(c))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerBalanceAfter").value(100.0))
                .andExpect(jsonPath("$.allocations[0].saleId").value(saleId));

        getAs(s, "/api/v1/customers/" + c + "/balance")
                .andExpect(jsonPath("$.totalPurchased").value(250.0))
                .andExpect(jsonPath("$.totalPaid").value(150.0))
                .andExpect(jsonPath("$.balance").value(100.0));
        // historico preserva os dois pagamentos
        getAs(s, "/api/v1/payments?customerId=" + c).andExpect(jsonPath("$.totalElements").value(2));
        getAs(s, "/api/v1/sales/" + saleId).andExpect(jsonPath("$.summary.financialStatus").value("PARCIAL"));
        // demonstrativo explica a origem do saldo
        getAs(s, "/api/v1/customers/" + c + "/statement")
                .andExpect(jsonPath("$.sales[0].saleId").value(saleId))
                .andExpect(jsonPath("$.sales[0].total").value(250.0))
                .andExpect(jsonPath("$.sales[0].paid").value(150.0))
                .andExpect(jsonPath("$.sales[0].remaining").value(100.0));
    }

    @Test
    void vendaFiadaEPagamentoIntegral() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Fiado");
        long p = createProduct(s, "80.00", 5);
        long saleId = id(sell(s, c, p, 2, "0", null, 1).andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.financialStatus").value("PENDENTE"))
                .andExpect(jsonPath("$.summary.remaining").value(160.0)), "$.summary.id");

        // pagamento parcial
        postIdem(s, "/api/v1/payments", key(), "{\"customerId\":%d,\"saleId\":%d,\"amount\":60,\"method\":\"PIX\"}"
                .formatted(c, saleId)).andExpect(jsonPath("$.customerBalanceAfter").value(100.0));
        // pagamento acima do saldo e rejeitado
        postIdem(s, "/api/v1/payments", key(), "{\"customerId\":%d,\"amount\":100.01,\"method\":\"PIX\"}".formatted(c))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VALOR_EXCEDE_SALDO"));
        // pagamento integral do restante
        postIdem(s, "/api/v1/payments", key(), "{\"customerId\":%d,\"amount\":100,\"method\":\"CREDITO\"}".formatted(c))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.customerBalanceAfter").value(0.0));
        getAs(s, "/api/v1/sales/" + saleId).andExpect(jsonPath("$.summary.financialStatus").value("PAGA"));
        // sem saldo, novo pagamento e rejeitado
        postIdem(s, "/api/v1/payments", key(), "{\"customerId\":%d,\"amount\":1,\"method\":\"PIX\"}".formatted(c))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SEM_SALDO_DEVEDOR"));
        // valores invalidos
        postIdem(s, "/api/v1/payments", key(), "{\"customerId\":%d,\"amount\":0,\"method\":\"PIX\"}".formatted(c))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pagamentoDuplicadoComMesmaChaveNaoDuplica() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Duplicado");
        long p = createProduct(s, "100.00", 5);
        sell(s, c, p, 1, "0", null, 1);
        String k = key();
        String body = "{\"customerId\":%d,\"amount\":40,\"method\":\"DINHEIRO\"}".formatted(c);
        long first = id(postIdem(s, "/api/v1/payments", k, body).andExpect(status().isCreated()));
        long second = id(postIdem(s, "/api/v1/payments", k, body).andExpect(status().isOk()));
        assertThat(second).isEqualTo(first);
        getAs(s, "/api/v1/customers/" + c + "/balance").andExpect(jsonPath("$.balance").value(60.0));
        // sem chave de idempotencia a operacao e recusada
        postAs(s, "/api/v1/payments", body).andExpect(status().isBadRequest());
    }

    @Test
    void vendaDuplicadaComMesmaChaveNaoBaixaEstoqueDuasVezes() throws Exception {
        Session s = admin();
        long p = createProduct(s, "10.00", 5);
        String k = key();
        String body = "{\"items\":[{\"productId\":%d,\"quantity\":2}],\"paidNow\":20,\"paymentMethod\":\"PIX\"}".formatted(p);
        postIdem(s, "/api/v1/sales", k, body).andExpect(status().isCreated());
        postIdem(s, "/api/v1/sales", k, body).andExpect(status().isOk());
        assertThat(stockOf(p)).isEqualTo(3);
    }

    @Test
    void vendaSemEstoqueSuficienteEhRejeitada() throws Exception {
        Session s = admin();
        long p = createProduct(s, "10.00", 2);
        sell(s, null, p, 3, "30", "PIX", 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ESTOQUE_INSUFICIENTE"));
        assertThat(stockOf(p)).isEqualTo(2);
    }

    @Test
    void falhaNoMeioDaVendaRevertTudo() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Rollback");
        long ok = createProduct(s, "10.00", 5);
        long semEstoque = createProduct(s, "10.00", 1);
        long salesBefore = jdbc.queryForObject("select count(*) from erp.sales", Long.class);
        long movBefore = jdbc.queryForObject("select count(*) from erp.stock_movements", Long.class);
        // o primeiro produto (menor id) tem estoque baixado no banco antes de o segundo falhar
        postIdem(s, "/api/v1/sales", key(), """
                {"customerId":%d,"items":[{"productId":%d,"quantity":2},{"productId":%d,"quantity":5}],"paidNow":0}
                """.formatted(c, ok, semEstoque)).andExpect(status().isConflict());
        assertThat(stockOf(ok)).isEqualTo(5);
        assertThat(stockOf(semEstoque)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from erp.sales", Long.class)).isEqualTo(salesBefore);
        assertThat(jdbc.queryForObject("select count(*) from erp.stock_movements", Long.class)).isEqualTo(movBefore);
        getAs(s, "/api/v1/customers/" + c + "/balance").andExpect(jsonPath("$.balance").value(0.0));
    }

    @Test
    void vendaComSaldoPendenteExigeCliente() throws Exception {
        Session s = admin();
        long p = createProduct(s, "10.00", 5);
        sell(s, null, p, 1, "5", "PIX", 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CLIENTE_OBRIGATORIO"));
        sell(s, null, p, 1, "20", "PIX", 1).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PAGAMENTO_MAIOR_QUE_TOTAL"));
    }

    @Test
    void descontoDoVendedorLimitadoEAdminLivre() throws Exception {
        Session admin = admin();
        long p = createProduct(admin, "100.00", 10);
        Session seller = seller();
        String body = "{\"items\":[{\"productId\":%d,\"quantity\":1}],\"discount\":%s,\"paidNow\":%s,\"paymentMethod\":\"PIX\"}";
        postIdem(seller, "/api/v1/sales", key(), body.formatted(p, "10.00", "90.00")).andExpect(status().isCreated());
        postIdem(seller, "/api/v1/sales", key(), body.formatted(p, "10.01", "89.99")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DESCONTO_ACIMA_DO_LIMITE"));
        postIdem(admin, "/api/v1/sales", key(), body.formatted(p, "30.00", "70.00")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.total").value(70.0));
        postIdem(admin, "/api/v1/sales", key(), body.formatted(p, "100.01", "0")).andExpect(status().isBadRequest());
    }

    @Test
    void totalDivergenteDoExibidoNaTelaEhRecusado() throws Exception {
        Session s = admin();
        long p = createProduct(s, "25.00", 5);
        postIdem(s, "/api/v1/sales", key(), """
                {"items":[{"productId":%d,"quantity":2}],"paidNow":45,"paymentMethod":"PIX","expectedTotal":45.00}
                """.formatted(p)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TOTAL_DIVERGENTE"));
    }

    @Test
    void parcelamentoComArredondamentoSomaExata() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Parcelas");
        long p = createProduct(s, "100.00", 5);
        ResultActions r = sell(s, c, p, 1, "0", null, 3).andExpect(status().isCreated());
        List<Double> amounts = json(r, "$.installments[*].amount");
        assertThat(amounts).containsExactly(33.33, 33.33, 33.34);
        List<String> due = json(r, "$.installments[*].dueDate");
        assertThat(due).hasSize(3).doesNotHaveDuplicates();
    }

    @Test
    void cancelamentoExigeEstornoPrevioEDevolveEstoque() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Cancelamento");
        long p = createProduct(s, "120.00", 4);
        long saleId = id(sell(s, c, p, 2, "40.00", "DINHEIRO", 2), "$.summary.id");
        assertThat(stockOf(p)).isEqualTo(2);

        // venda com pagamento valido nao pode ser cancelada diretamente
        postAs(s, "/api/v1/sales/" + saleId + "/cancel", "{\"reason\":\"Desistencia\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAGAMENTOS_ATIVOS"));

        // estorno do pagamento: preserva o registro e aumenta o saldo
        long paymentId = ((Number) json(getAs(s, "/api/v1/payments?saleId=" + saleId), "$.content[0].id")).longValue();
        postAs(s, "/api/v1/payments/" + paymentId + "/reverse", "{\"reason\":\"Valor devolvido ao cliente\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVERSED"))
                .andExpect(jsonPath("$.customerBalanceAfter").value(240.0));
        postAs(s, "/api/v1/payments/" + paymentId + "/reverse", "{\"reason\":\"de novo\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("JA_ESTORNADO"));

        postAs(s, "/api/v1/sales/" + saleId + "/cancel", "{\"reason\":\"Desistencia\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("CANCELLED"))
                .andExpect(jsonPath("$.summary.financialStatus").value("CANCELADA"))
                .andExpect(jsonPath("$.cancelReason").value("Desistencia"));
        assertThat(stockOf(p)).isEqualTo(4);
        getAs(s, "/api/v1/customers/" + c + "/balance")
                .andExpect(jsonPath("$.balance").value(0.0))
                .andExpect(jsonPath("$.totalPurchased").value(0.0))
                .andExpect(jsonPath("$.totalPaid").value(0.0));
        // historico do pagamento estornado permanece
        getAs(s, "/api/v1/payments?customerId=" + c).andExpect(jsonPath("$.content[0].status").value("REVERSED"))
                .andExpect(jsonPath("$.content[0].reversalReason").value("Valor devolvido ao cliente"));
        // nao cancela duas vezes
        postAs(s, "/api/v1/sales/" + saleId + "/cancel", "{\"reason\":\"x\"}").andExpect(status().isConflict());
        // movimentacao de estorno registrada
        assertThat(jdbc.queryForObject("select count(*) from erp.stock_movements where sale_id = ? and type = 'ESTORNO_CANCELAMENTO'",
                Long.class, saleId)).isEqualTo(1);
    }

    @Test
    void saldoRecalculavelAPartirDosRegistros() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Recalculo");
        long p = createProduct(s, "33.33", 10);
        sell(s, c, p, 3, "10.00", "PIX", 1);
        sell(s, c, p, 1, "0", null, 1);
        postIdem(s, "/api/v1/payments", key(), "{\"customerId\":%d,\"amount\":20.01,\"method\":\"PIX\"}".formatted(c));
        // 99.99 + 33.33 = 133.32; pagos 10.00 + 20.01 = 30.01; saldo 103.31
        getAs(s, "/api/v1/customers/" + c + "/balance").andExpect(jsonPath("$.balance").value(103.31))
                .andExpect(jsonPath("$.totalPurchased").value(133.32))
                .andExpect(jsonPath("$.totalPaid").value(30.01));
        java.math.BigDecimal recalculado = jdbc.queryForObject("""
                select (select sum(total) from erp.sales where customer_id = ? and status = 'CONFIRMED')
                     - (select sum(amount) from erp.payments where customer_id = ? and status = 'CONFIRMED')
                """, java.math.BigDecimal.class, c, c);
        assertThat(recalculado).isEqualByComparingTo("103.31");
    }

    private static long id(ResultActions r, String path) throws Exception {
        return ((Number) json(r, path)).longValue();
    }
}
