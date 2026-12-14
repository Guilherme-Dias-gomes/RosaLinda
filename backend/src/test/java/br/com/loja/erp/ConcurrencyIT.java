package br.com.loja.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

/** Teste 12 (vendas concorrentes do mesmo estoque) e concorrencia de pagamentos. */
class ConcurrencyIT extends IntegrationTest {

    @Test
    void vendasConcorrentesNaoVendemAlemDoEstoque() throws Exception {
        Session s = admin();
        long p = createProduct(s, "10.00", 3);
        int threads = 8;
        List<Integer> statuses = runConcurrently(threads, i ->
                sell(s, null, p, 1, "10.00", "PIX", 1).andReturn().getResponse().getStatus());
        assertThat(statuses.stream().filter(x -> x == 201).count()).isEqualTo(3);
        assertThat(statuses.stream().filter(x -> x == 409).count()).isEqualTo(threads - 3);
        assertThat(stockOf(p)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from erp.sale_items where product_id = ?", Long.class, p))
                .isEqualTo(3);
    }

    @Test
    void pagamentosConcorrentesNaoUltrapassamOSaldo() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Concorrencia");
        long p = createProduct(s, "100.00", 1);
        sell(s, c, p, 1, "0", null, 1);
        List<Integer> statuses = runConcurrently(5, i -> postIdem(s, "/api/v1/payments", key(),
                "{\"customerId\":%d,\"amount\":40,\"method\":\"PIX\"}".formatted(c)).andReturn().getResponse().getStatus());
        assertThat(statuses.stream().filter(x -> x == 201).count()).isEqualTo(2);
        getAs(s, "/api/v1/customers/" + c + "/balance").andExpect(jsonPath("$.balance").value(20.0));
    }

    @Test
    void mesmaChaveEmParaleloGeraUmUnicoPagamento() throws Exception {
        Session s = admin();
        long c = createCustomer(s, "Cliente Clique Duplo");
        long p = createProduct(s, "100.00", 1);
        sell(s, c, p, 1, "0", null, 1);
        String k = key();
        List<Integer> statuses = runConcurrently(4, i -> postIdem(s, "/api/v1/payments", k,
                "{\"customerId\":%d,\"amount\":30,\"method\":\"PIX\"}".formatted(c)).andReturn().getResponse().getStatus());
        assertThat(statuses).allMatch(x -> x == 200 || x == 201);
        assertThat(jdbc.queryForObject("select count(*) from erp.payments where idempotency_key = ?", Long.class, k))
                .isEqualTo(1);
        getAs(s, "/api/v1/customers/" + c + "/balance").andExpect(jsonPath("$.balance").value(70.0));
    }

    interface Task {
        int run(int i) throws Exception;
    }

    private static List<Integer> runConcurrently(int n, Task task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int idx = i;
            Callable<Integer> c = () -> {
                start.await();
                return task.run(idx);
            };
            futures.add(pool.submit(c));
        }
        start.countDown();
        List<Integer> result = new ArrayList<>();
        for (Future<Integer> f : futures) {
            result.add(f.get());
        }
        pool.shutdown();
        return result;
    }
}
