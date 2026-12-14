package br.com.loja.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** Testes 2 (cadastro de produtos) e 3 (entrada e saida de estoque). */
class ProductStockIT extends IntegrationTest {

    @Test
    void cadastraProdutoComEstoqueInicialRegistrandoMovimentacao() throws Exception {
        Session s = admin();
        long id = createProduct(s, "59.90", 7);
        getAs(s, "/api/v1/products/" + id).andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(7))
                .andExpect(jsonPath("$.salePrice").value(59.90))
                .andExpect(jsonPath("$.costPrice").value(10.00));
        getAs(s, "/api/v1/stock/movements?productId=" + id)
                .andExpect(jsonPath("$.content[0].type").value("ENTRADA"))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(7));
    }

    @Test
    void skuDuplicadoEhRejeitado() throws Exception {
        Session s = admin();
        String body = "{\"sku\":\"DUP-%s\",\"name\":\"A\",\"categoryId\":1,\"costPrice\":1,\"salePrice\":2,\"minStock\":0}"
                .formatted(System.nanoTime());
        postAs(s, "/api/v1/products", body).andExpect(status().isCreated());
        postAs(s, "/api/v1/products", body.replace("\"sku\":\"DUP", "\"sku\":\"dup"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SKU_EM_USO"));
    }

    @Test
    void vendedorNaoVeCustoNemCadastraProduto() throws Exception {
        Session admin = admin();
        long id = createProduct(admin, "30.00", 1);
        Session seller = seller();
        getAs(seller, "/api/v1/products/" + id).andExpect(status().isOk())
                .andExpect(jsonPath("$.costPrice").doesNotExist());
        postAs(seller, "/api/v1/products", "{\"sku\":\"X1\",\"name\":\"A\",\"categoryId\":1,\"costPrice\":1,\"salePrice\":2,\"minStock\":0}")
                .andExpect(status().isForbidden());
    }

    @Test
    void entradaAjusteEHistoricoConsistentes() throws Exception {
        Session s = admin();
        long id = createProduct(s, "10.00", 5);
        postAs(s, "/api/v1/stock/entries", "{\"productId\":%d,\"quantity\":10,\"reason\":\"NF 123\"}".formatted(id))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.balanceAfter").value(15));
        postAs(s, "/api/v1/stock/adjustments", "{\"productId\":%d,\"delta\":-3,\"reason\":\"Avaria\"}".formatted(id))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.balanceAfter").value(12));
        // ajuste sem justificativa
        postAs(s, "/api/v1/stock/adjustments", "{\"productId\":%d,\"delta\":-1,\"reason\":\"\"}".formatted(id))
                .andExpect(status().isBadRequest());
        // ajuste que deixaria o estoque negativo
        postAs(s, "/api/v1/stock/adjustments", "{\"productId\":%d,\"delta\":-13,\"reason\":\"Inventario\"}".formatted(id))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ESTOQUE_INSUFICIENTE"));
        assertThat(stockOf(id)).isEqualTo(12);
        // saldo do produto = soma das movimentacoes
        Integer sum = jdbc.queryForObject("select sum(quantity) from erp.stock_movements where product_id = ?",
                Integer.class, id);
        assertThat(sum).isEqualTo(12);
        // estoque nao pode ser alterado pela edicao do produto
        putAs(s, "/api/v1/products/" + id, """
                {"sku":"EDIT-%d","name":"Editado","categoryId":1,"costPrice":10,"salePrice":12,"minStock":1,"initialStock":999}
                """.formatted(id)).andExpect(status().isOk()).andExpect(jsonPath("$.stockQuantity").value(12));
    }

    @Test
    void vendedorNaoRegistraEntradaNemAjuste() throws Exception {
        long id = createProduct(admin(), "10.00", 5);
        Session seller = seller();
        postAs(seller, "/api/v1/stock/entries", "{\"productId\":%d,\"quantity\":1}".formatted(id))
                .andExpect(status().isForbidden());
    }
}
