package br.com.loja.erp.report;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.common.DateRange;
import br.com.loja.erp.common.Money;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.report.ReportTable.Column;

/**
 * Relatorios somente leitura. Definicoes:
 * - Faturamento: total das vendas CONFIRMADAS (nao canceladas) pela data de confirmacao.
 * - Recebimentos: pagamentos CONFIRMADOS (nao estornados) pela data do pagamento.
 * - Contas a receber: parcelas de obrigacoes ativas com saldo em aberto.
 * - Despesas: obrigacoes registradas (competencia) ou pagas (caixa).
 * - Fluxo de caixa: entradas (recebimentos) e saidas (despesas pagas) efetivamente ocorridas.
 * - Lucro bruto: receita dos itens - custo preservado no momento da venda (unit_cost). Nao e lucro liquido.
 */
@Service
public class ReportService {

    public static final int MAX_ROWS = 5000;

    private static final String OPEN_INSTALLMENTS = """
            WITH inst AS (
                SELECT i.id, s.number AS sale_number, c.name AS customer_name, c.phone, r.customer_id,
                       i.number, i.due_date, i.amount,
                       COALESCE((SELECT SUM(a.amount) FROM erp.payment_allocations a
                                   JOIN erp.payments p ON p.id = a.payment_id
                                  WHERE a.installment_id = i.id AND p.status = 'CONFIRMED'), 0) AS paid
                  FROM erp.receivable_installments i
                  JOIN erp.receivables r ON r.id = i.receivable_id
                  JOIN erp.sales s ON s.id = r.sale_id
                  LEFT JOIN erp.customers c ON c.id = r.customer_id
                 WHERE r.status = 'ACTIVE')
            """;

    private record Def(String title, String description, String sql, List<Column> columns, List<String> totals) {}

    private static final Map<String, Def> DEFS = new LinkedHashMap<>();

    static {
        DEFS.put("vendas", new Def("Vendas por período",
                "Vendas pela data de confirmação. Canceladas aparecem com status, mas não somam no faturamento.",
                """
                SELECT s.number, (s.confirmed_at AT TIME ZONE :zone), c.name, u.name, s.status, s.subtotal, s.discount,
                       CASE WHEN s.status = 'CONFIRMED' THEN s.total ELSE 0 END
                  FROM erp.sales s LEFT JOIN erp.customers c ON c.id = s.customer_id JOIN erp.users u ON u.id = s.user_id
                 WHERE s.confirmed_at >= :start AND s.confirmed_at < :end
                 ORDER BY s.confirmed_at
                """,
                List.of(col("numero", "Venda", "int"), col("data", "Data", "datetime"), col("cliente", "Cliente", "text"),
                        col("vendedor", "Vendedor", "text"), col("status", "Status", "text"),
                        col("subtotal", "Subtotal", "money"), col("desconto", "Desconto", "money"),
                        col("faturamento", "Faturamento", "money")),
                List.of("faturamento", "desconto")));

        DEFS.put("recebimentos", new Def("Recebimentos por período",
                "Pagamentos efetivamente recebidos (estornados não somam).",
                """
                SELECT p.id, (p.paid_at AT TIME ZONE :zone), c.name, p.method, p.status, u.name,
                       CASE WHEN p.status = 'CONFIRMED' THEN p.amount ELSE 0 END
                  FROM erp.payments p LEFT JOIN erp.customers c ON c.id = p.customer_id JOIN erp.users u ON u.id = p.user_id
                 WHERE p.paid_at >= :start AND p.paid_at < :end
                 ORDER BY p.paid_at
                """,
                List.of(col("id", "Pagamento", "int"), col("data", "Data", "datetime"), col("cliente", "Cliente", "text"),
                        col("forma", "Forma", "text"), col("status", "Status", "text"), col("usuario", "Recebido por", "text"),
                        col("valor", "Valor recebido", "money")),
                List.of("valor")));

        DEFS.put("contas-receber", new Def("Contas a receber",
                "Parcelas em aberto com vencimento no período.",
                OPEN_INSTALLMENTS + """
                SELECT sale_number, customer_name, number, due_date, amount, paid, amount - paid,
                       CASE WHEN due_date < :today THEN 'VENCIDA' ELSE 'A VENCER' END
                  FROM inst WHERE amount - paid > 0 AND due_date >= :dfrom AND due_date <= :dto
                 ORDER BY due_date
                """,
                List.of(col("venda", "Venda", "int"), col("cliente", "Cliente", "text"), col("parcela", "Parcela", "int"),
                        col("vencimento", "Vencimento", "date"), col("valor", "Valor", "money"), col("pago", "Pago", "money"),
                        col("restante", "Em aberto", "money"), col("situacao", "Situação", "text")),
                List.of("restante")));

        DEFS.put("parcelas-vencidas", new Def("Parcelas vencidas",
                "Parcelas com vencimento anterior a hoje e saldo em aberto (independente do período).",
                OPEN_INSTALLMENTS + """
                SELECT sale_number, customer_name, phone, number, due_date, (:today - due_date), amount - paid
                  FROM inst WHERE amount - paid > 0 AND due_date < :today
                 ORDER BY due_date
                """,
                List.of(col("venda", "Venda", "int"), col("cliente", "Cliente", "text"), col("telefone", "Telefone", "text"),
                        col("parcela", "Parcela", "int"), col("vencimento", "Vencimento", "date"),
                        col("dias", "Dias em atraso", "int"), col("restante", "Em aberto", "money")),
                List.of("restante")));

        DEFS.put("devedores", new Def("Clientes devedores",
                "Saldo devedor atual por cliente (independente do período).",
                OPEN_INSTALLMENTS + """
                SELECT customer_name, phone, SUM(amount - paid),
                       SUM(CASE WHEN due_date < :today THEN amount - paid ELSE 0 END), MIN(due_date)
                  FROM inst WHERE customer_id IS NOT NULL AND amount - paid > 0
                 GROUP BY customer_id, customer_name, phone
                 ORDER BY 3 DESC
                """,
                List.of(col("cliente", "Cliente", "text"), col("telefone", "Telefone", "text"),
                        col("saldo", "Saldo devedor", "money"), col("vencido", "Vencido", "money"),
                        col("mais_antigo", "Vencimento mais antigo", "date")),
                List.of("saldo", "vencido")));

        DEFS.put("contas-pagar", new Def("Contas a pagar",
                "Despesas pendentes com vencimento no período.",
                """
                SELECT e.description, ec.name, e.competence_date, e.due_date,
                       CASE WHEN e.due_date < :today THEN 'VENCIDA' ELSE 'A VENCER' END, e.amount
                  FROM erp.expenses e JOIN erp.expense_categories ec ON ec.id = e.category_id
                 WHERE e.status = 'PENDENTE' AND e.due_date >= :dfrom AND e.due_date <= :dto
                 ORDER BY e.due_date
                """,
                List.of(col("descricao", "Descrição", "text"), col("categoria", "Categoria", "text"),
                        col("competencia", "Competência", "date"), col("vencimento", "Vencimento", "date"),
                        col("situacao", "Situação", "text"), col("valor", "Valor", "money")),
                List.of("valor")));

        DEFS.put("despesas-categoria", new Def("Despesas por categoria",
                "Despesas não canceladas pela data de competência.",
                """
                SELECT ec.name, COUNT(*), SUM(CASE WHEN e.status = 'PAGA' THEN e.amount ELSE 0 END),
                       SUM(CASE WHEN e.status = 'PENDENTE' THEN e.amount ELSE 0 END), SUM(e.amount)
                  FROM erp.expenses e JOIN erp.expense_categories ec ON ec.id = e.category_id
                 WHERE e.status <> 'CANCELADA' AND e.competence_date >= :dfrom AND e.competence_date <= :dto
                 GROUP BY ec.name ORDER BY 5 DESC
                """,
                List.of(col("categoria", "Categoria", "text"), col("qtd", "Lançamentos", "int"),
                        col("pago", "Pago", "money"), col("pendente", "Pendente", "money"), col("total", "Total", "money")),
                List.of("pago", "pendente", "total")));

        DEFS.put("produtos-mais-vendidos", new Def("Produtos mais vendidos",
                "Vendas confirmadas no período. Lucro bruto = receita - custo registrado no momento da venda (antes de descontos gerais da venda).",
                """
                SELECT p.sku, p.name, SUM(i.quantity), SUM(i.total), SUM(i.unit_cost * i.quantity),
                       SUM(i.total) - SUM(i.unit_cost * i.quantity)
                  FROM erp.sale_items i JOIN erp.sales s ON s.id = i.sale_id JOIN erp.products p ON p.id = i.product_id
                 WHERE s.status = 'CONFIRMED' AND s.confirmed_at >= :start AND s.confirmed_at < :end
                 GROUP BY p.id, p.sku, p.name ORDER BY 3 DESC, 4 DESC
                """,
                List.of(col("sku", "SKU", "text"), col("produto", "Produto", "text"), col("qtd", "Quantidade", "int"),
                        col("receita", "Receita", "money"), col("custo", "Custo", "money"),
                        col("lucro_bruto", "Lucro bruto", "money")),
                List.of("qtd", "receita", "custo", "lucro_bruto")));

        DEFS.put("estoque-atual", new Def("Estoque atual",
                "Posição atual de estoque dos produtos ativos, com valor a custo e a preço de venda.",
                """
                SELECT p.sku, p.name, c.name, p.stock_quantity, p.min_stock, p.cost_price, p.sale_price,
                       p.stock_quantity * p.cost_price
                  FROM erp.products p JOIN erp.categories c ON c.id = p.category_id
                 WHERE p.active ORDER BY p.name
                """,
                List.of(col("sku", "SKU", "text"), col("produto", "Produto", "text"), col("categoria", "Categoria", "text"),
                        col("estoque", "Estoque", "int"), col("minimo", "Mínimo", "int"), col("custo", "Custo", "money"),
                        col("preco", "Preço", "money"), col("valor_custo", "Valor em estoque (custo)", "money")),
                List.of("estoque", "valor_custo")));

        DEFS.put("estoque-baixo", new Def("Estoque abaixo do mínimo",
                "Produtos ativos com estoque igual ou abaixo do mínimo (inclui sem estoque).",
                """
                SELECT p.sku, p.name, c.name, p.stock_quantity, p.min_stock
                  FROM erp.products p JOIN erp.categories c ON c.id = p.category_id
                 WHERE p.active AND p.stock_quantity <= p.min_stock ORDER BY p.stock_quantity, p.name
                """,
                List.of(col("sku", "SKU", "text"), col("produto", "Produto", "text"), col("categoria", "Categoria", "text"),
                        col("estoque", "Estoque", "int"), col("minimo", "Mínimo", "int")),
                List.of()));

        DEFS.put("movimentacoes-estoque", new Def("Movimentações de estoque",
                "Todas as entradas, saídas e ajustes no período.",
                """
                SELECT (m.created_at AT TIME ZONE :zone), p.sku, p.name, m.type, m.quantity, m.balance_after,
                       m.reason, u.name
                  FROM erp.stock_movements m JOIN erp.products p ON p.id = m.product_id JOIN erp.users u ON u.id = m.user_id
                 WHERE m.created_at >= :start AND m.created_at < :end
                 ORDER BY m.created_at, m.id
                """,
                List.of(col("data", "Data", "datetime"), col("sku", "SKU", "text"), col("produto", "Produto", "text"),
                        col("tipo", "Tipo", "text"), col("qtd", "Quantidade", "int"), col("saldo", "Saldo após", "int"),
                        col("motivo", "Motivo", "text"), col("usuario", "Usuário", "text")),
                List.of()));

        DEFS.put("fluxo-caixa", new Def("Fluxo de caixa",
                "Entradas (recebimentos confirmados) e saídas (despesas pagas) por dia, efetivamente ocorridas.",
                """
                SELECT d, SUM(entrada), SUM(saida), SUM(entrada) - SUM(saida) FROM (
                    SELECT (paid_at AT TIME ZONE :zone)::date AS d, amount AS entrada, 0 AS saida FROM erp.payments
                     WHERE status = 'CONFIRMED' AND paid_at >= :start AND paid_at < :end
                    UNION ALL
                    SELECT paid_date, 0, amount FROM erp.expenses
                     WHERE status = 'PAGA' AND paid_date >= :dfrom AND paid_date <= :dto
                ) x GROUP BY d ORDER BY d
                """,
                List.of(col("data", "Data", "date"), col("entradas", "Entradas", "money"), col("saidas", "Saídas", "money"),
                        col("saldo", "Saldo do dia", "money")),
                List.of("entradas", "saidas", "saldo")));
    }

    @PersistenceContext
    private EntityManager em;

    private final Clock clock;

    public ReportService(Clock clock) {
        this.clock = clock;
    }

    public List<Map<String, String>> available() {
        List<Map<String, String>> list = new ArrayList<>();
        DEFS.forEach((k, d) -> list.add(Map.of("type", k, "title", d.title(), "description", d.description())));
        return list;
    }

    @Transactional(readOnly = true)
    public ReportTable run(String type, LocalDate from, LocalDate to) {
        Def def = DEFS.get(type);
        if (def == null) {
            throw new NotFoundException("Relatorio inexistente.");
        }
        DateRange range = DateRange.of(from, to, clock);
        Query q = em.createNativeQuery(def.sql());
        bind(q, def.sql(), "zone", clock.getZone().getId());
        bind(q, def.sql(), "start", range.start());
        bind(q, def.sql(), "end", range.endExclusive());
        bind(q, def.sql(), "dfrom", range.from());
        bind(q, def.sql(), "dto", range.to());
        bind(q, def.sql(), "today", LocalDate.now(clock));
        q.setMaxResults(MAX_ROWS + 1);
        @SuppressWarnings("unchecked")
        List<Object> raw = q.getResultList();
        boolean truncated = raw.size() > MAX_ROWS;
        List<List<Object>> rows = new ArrayList<>();
        for (Object r : raw.subList(0, Math.min(raw.size(), MAX_ROWS))) {
            Object[] arr = r instanceof Object[] a ? a : new Object[] {r};
            List<Object> row = new ArrayList<>(arr.length);
            for (int i = 0; i < arr.length; i++) {
                row.add(normalize(arr[i], def.columns().get(i).kind()));
            }
            rows.add(row);
        }
        Map<String, Object> totals = new LinkedHashMap<>();
        for (String key : def.totals()) {
            int idx = indexOf(def.columns(), key);
            String kind = def.columns().get(idx).kind();
            BigDecimal sum = BigDecimal.ZERO;
            for (List<Object> row : rows) {
                Object v = row.get(idx);
                if (v != null) {
                    sum = sum.add(new BigDecimal(v.toString()));
                }
            }
            totals.put(key, "money".equals(kind) ? Money.of(sum) : sum.longValue());
        }
        return new ReportTable(type, def.title(), def.description(), def.columns(), rows, totals, truncated);
    }

    private static void bind(Query q, String sql, String name, Object value) {
        if (sql.contains(":" + name)) {
            q.setParameter(name, value);
        }
    }

    private static int indexOf(List<Column> cols, String key) {
        for (int i = 0; i < cols.size(); i++) {
            if (cols.get(i).key().equals(key)) {
                return i;
            }
        }
        throw new IllegalStateException("Coluna inexistente: " + key);
    }

    private static Object normalize(Object v, String kind) {
        if (v == null) {
            return null;
        }
        return switch (kind) {
            case "money" -> Money.of(new BigDecimal(v.toString()));
            case "int" -> ((Number) v).longValue();
            case "date" -> v instanceof java.sql.Date d ? d.toLocalDate() : v instanceof LocalDate ? v : v.toString();
            case "datetime" -> v instanceof java.sql.Timestamp t ? t.toLocalDateTime() : v;
            default -> v.toString();
        };
    }

    private static Column col(String key, String label, String kind) {
        return new Column(key, label, kind);
    }
}
