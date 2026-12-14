package br.com.loja.erp.finance;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import br.com.loja.erp.common.Money;
import br.com.loja.erp.finance.FinanceDtos.CustomerBalance;
import br.com.loja.erp.finance.FinanceDtos.DebtorView;
import br.com.loja.erp.finance.FinanceDtos.InstallmentView;

/**
 * Consultas financeiras de leitura. Todos os saldos sao CALCULADOS a partir dos registros:
 * parcelas de obrigacoes ativas menos alocacoes de pagamentos confirmados (nao estornados).
 * Nenhum saldo e armazenado ou cacheado.
 */
@Repository
public class FinanceQueries {

    /** Parcelas de obrigacoes ativas com valor pago por pagamentos confirmados. */
    private static final String INSTALLMENTS_CTE = """
            WITH inst AS (
                SELECT i.id, r.sale_id, s.number AS sale_number, r.customer_id, c.name AS customer_name,
                       i.number, i.due_date, i.amount,
                       COALESCE((SELECT SUM(a.amount)
                                   FROM erp.payment_allocations a
                                   JOIN erp.payments p ON p.id = a.payment_id
                                  WHERE a.installment_id = i.id AND p.status = 'CONFIRMED'), 0) AS paid
                  FROM erp.receivable_installments i
                  JOIN erp.receivables r ON r.id = i.receivable_id
                  JOIN erp.sales s ON s.id = r.sale_id
                  LEFT JOIN erp.customers c ON c.id = r.customer_id
                 WHERE r.status = 'ACTIVE'
            )
            """;

    @PersistenceContext
    private EntityManager em;

    private final Clock clock;

    public FinanceQueries(Clock clock) {
        this.clock = clock;
    }

    /** Parcelas em aberto (saldo > 0) de um cliente, opcionalmente de uma venda, mais antigas primeiro. */
    public List<InstallmentView> openInstallments(Long customerId, Long saleId) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(INSTALLMENTS_CTE + """
                SELECT id, sale_id, sale_number, customer_id, customer_name, number, due_date, amount, paid
                  FROM inst
                 WHERE amount - paid > 0
                   AND customer_id = :customerId
                   AND (CAST(:saleId AS bigint) IS NULL OR sale_id = CAST(:saleId AS bigint))
                 ORDER BY due_date, sale_id, number
                """)
                .setParameter("customerId", customerId)
                .setParameter("saleId", saleId)
                .getResultList();
        return rows.stream().map(this::toInstallment).toList();
    }

    /** Todas as parcelas (pagas ou nao) das vendas informadas. */
    public List<InstallmentView> installmentsOfSales(Collection<Long> saleIds) {
        if (saleIds.isEmpty()) {
            return List.of();
        }
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(INSTALLMENTS_CTE + """
                SELECT id, sale_id, sale_number, customer_id, customer_name, number, due_date, amount, paid
                  FROM inst WHERE sale_id IN (:ids)
                 ORDER BY sale_id, number
                """)
                .setParameter("ids", saleIds)
                .getResultList();
        return rows.stream().map(this::toInstallment).toList();
    }

    /** Contas a receber: parcelas em aberto, com filtros e paginacao. */
    public Page<InstallmentView> receivables(Long customerId, boolean overdueOnly, LocalDate dueFrom, LocalDate dueTo,
                                             Pageable pageable) {
        String where = """
                 WHERE amount - paid > 0
                   AND (CAST(:customerId AS bigint) IS NULL OR customer_id = CAST(:customerId AS bigint))
                   AND (:overdueOnly = FALSE OR due_date < :today)
                   AND due_date >= :dueFrom AND due_date <= :dueTo
                """;
        LocalDate today = LocalDate.now(clock);
        LocalDate from = dueFrom == null ? LocalDate.of(1900, 1, 1) : dueFrom;
        LocalDate to = dueTo == null ? LocalDate.of(9999, 12, 31) : dueTo;
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(INSTALLMENTS_CTE
                        + "SELECT id, sale_id, sale_number, customer_id, customer_name, number, due_date, amount, paid FROM inst"
                        + where + " ORDER BY due_date, id LIMIT :limit OFFSET :offset")
                .setParameter("customerId", customerId)
                .setParameter("overdueOnly", overdueOnly)
                .setParameter("today", today)
                .setParameter("dueFrom", from)
                .setParameter("dueTo", to)
                .setParameter("limit", pageable.getPageSize())
                .setParameter("offset", pageable.getOffset())
                .getResultList();
        Number total = (Number) em.createNativeQuery(INSTALLMENTS_CTE + "SELECT COUNT(*) FROM inst" + where)
                .setParameter("customerId", customerId)
                .setParameter("overdueOnly", overdueOnly)
                .setParameter("today", today)
                .setParameter("dueFrom", from)
                .setParameter("dueTo", to)
                .getSingleResult();
        return new PageImpl<>(rows.stream().map(this::toInstallment).toList(), pageable, total.longValue());
    }

    public CustomerBalance customerBalance(Long customerId) {
        LocalDate today = LocalDate.now(clock);
        Object[] r = (Object[]) em.createNativeQuery(INSTALLMENTS_CTE + """
                SELECT
                  (SELECT COALESCE(SUM(total), 0) FROM erp.sales WHERE customer_id = :c AND status = 'CONFIRMED'),
                  (SELECT COALESCE(SUM(amount), 0) FROM erp.payments WHERE customer_id = :c AND status = 'CONFIRMED'),
                  (SELECT COALESCE(SUM(amount - paid), 0) FROM inst WHERE customer_id = :c),
                  (SELECT COALESCE(SUM(amount - paid), 0) FROM inst WHERE customer_id = :c AND due_date < :today),
                  (SELECT COUNT(*) FROM inst WHERE customer_id = :c AND amount - paid > 0),
                  (SELECT COUNT(*) FROM inst WHERE customer_id = :c AND amount - paid > 0 AND due_date < :today),
                  (SELECT MAX(confirmed_at) FROM erp.sales WHERE customer_id = :c AND status = 'CONFIRMED'),
                  (SELECT MAX(paid_at) FROM erp.payments WHERE customer_id = :c AND status = 'CONFIRMED')
                """)
                .setParameter("c", customerId)
                .setParameter("today", today)
                .getSingleResult();
        return new CustomerBalance(customerId, money(r[0]), money(r[1]), money(r[2]), money(r[3]),
                ((Number) r[4]).longValue(), ((Number) r[5]).longValue(), instant(r[6]), instant(r[7]));
    }

    /** Valor pago (pagamentos confirmados) por venda. */
    public Map<Long, BigDecimal> paidBySale(Collection<Long> saleIds) {
        Map<Long, BigDecimal> map = new HashMap<>();
        if (saleIds.isEmpty()) {
            return map;
        }
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery("""
                SELECT r.sale_id, COALESCE(SUM(a.amount) FILTER (WHERE p.status = 'CONFIRMED'), 0)
                  FROM erp.receivables r
                  JOIN erp.receivable_installments i ON i.receivable_id = r.id
                  LEFT JOIN erp.payment_allocations a ON a.installment_id = i.id
                  LEFT JOIN erp.payments p ON p.id = a.payment_id
                 WHERE r.sale_id IN (:ids)
                 GROUP BY r.sale_id
                """)
                .setParameter("ids", saleIds)
                .getResultList();
        for (Object[] row : rows) {
            map.put(((Number) row[0]).longValue(), money(row[1]));
        }
        return map;
    }

    /** Saldo devedor de varios clientes em uma unica consulta (listagem paginada). */
    public Map<Long, BigDecimal[]> balancesFor(Collection<Long> customerIds) {
        Map<Long, BigDecimal[]> map = new HashMap<>();
        if (customerIds.isEmpty()) {
            return map;
        }
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(INSTALLMENTS_CTE + """
                SELECT customer_id, SUM(amount - paid),
                       SUM(CASE WHEN due_date < :today THEN amount - paid ELSE 0 END)
                  FROM inst WHERE customer_id IN (:ids) GROUP BY customer_id
                """)
                .setParameter("ids", customerIds)
                .setParameter("today", LocalDate.now(clock))
                .getResultList();
        for (Object[] r : rows) {
            map.put(((Number) r[0]).longValue(), new BigDecimal[] {money(r[1]), money(r[2])});
        }
        return map;
    }

    /** Clientes com saldo devedor, maior saldo primeiro. */
    public Page<DebtorView> debtors(Pageable pageable) {
        LocalDate today = LocalDate.now(clock);
        String base = INSTALLMENTS_CTE + """
                , debt AS (
                    SELECT customer_id,
                           SUM(amount - paid) AS balance,
                           SUM(CASE WHEN due_date < :today THEN amount - paid ELSE 0 END) AS overdue,
                           MIN(due_date) FILTER (WHERE amount - paid > 0) AS oldest
                      FROM inst WHERE customer_id IS NOT NULL
                     GROUP BY customer_id
                    HAVING SUM(amount - paid) > 0)
                """;
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(base + """
                SELECT d.customer_id, c.name, c.phone, d.balance, d.overdue, d.oldest
                  FROM debt d JOIN erp.customers c ON c.id = d.customer_id
                 ORDER BY d.balance DESC, c.name LIMIT :limit OFFSET :offset
                """)
                .setParameter("today", today)
                .setParameter("limit", pageable.getPageSize())
                .setParameter("offset", pageable.getOffset())
                .getResultList();
        Number total = (Number) em.createNativeQuery(base + "SELECT COUNT(*) FROM debt")
                .setParameter("today", today)
                .getSingleResult();
        List<DebtorView> content = rows.stream().map(r -> new DebtorView(((Number) r[0]).longValue(), (String) r[1],
                (String) r[2], money(r[3]), money(r[4]), localDate(r[5]))).toList();
        return new PageImpl<>(content, pageable, total.longValue());
    }

    /** Totais globais de contas a receber (dashboard). */
    public Object[] receivableTotals() {
        LocalDate today = LocalDate.now(clock);
        return (Object[]) em.createNativeQuery(INSTALLMENTS_CTE + """
                SELECT COALESCE(SUM(amount - paid), 0),
                       COUNT(DISTINCT customer_id) FILTER (WHERE amount - paid > 0),
                       COUNT(*) FILTER (WHERE amount - paid > 0 AND due_date < :today),
                       COALESCE(SUM(amount - paid) FILTER (WHERE due_date < :today), 0)
                  FROM inst
                """)
                .setParameter("today", today)
                .getSingleResult();
    }

    private InstallmentView toInstallment(Object[] r) {
        LocalDate today = LocalDate.now(clock);
        BigDecimal amount = money(r[7]);
        BigDecimal paid = money(r[8]);
        BigDecimal remaining = amount.subtract(paid);
        LocalDate due = localDate(r[6]);
        boolean overdue = remaining.signum() > 0 && due.isBefore(today);
        return new InstallmentView(((Number) r[0]).longValue(), ((Number) r[1]).longValue(),
                r[2] == null ? null : ((Number) r[2]).longValue(),
                r[3] == null ? null : ((Number) r[3]).longValue(), (String) r[4], ((Number) r[5]).intValue(),
                due, amount, paid, remaining, overdue, overdue ? ChronoUnit.DAYS.between(due, today) : 0);
    }

    static BigDecimal money(Object o) {
        return o == null ? Money.zero() : Money.of(new BigDecimal(o.toString()));
    }

    static LocalDate localDate(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof LocalDate d) {
            return d;
        }
        if (o instanceof Date d) {
            return d.toLocalDate();
        }
        return LocalDate.parse(o.toString());
    }

    static Instant instant(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Instant i) {
            return i;
        }
        if (o instanceof Timestamp t) {
            return t.toInstant();
        }
        if (o instanceof java.time.OffsetDateTime odt) {
            return odt.toInstant();
        }
        return Instant.parse(o.toString());
    }
}
