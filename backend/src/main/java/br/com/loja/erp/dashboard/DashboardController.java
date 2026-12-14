package br.com.loja.erp.dashboard;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.loja.erp.catalog.ProductRepository;
import br.com.loja.erp.common.DateRange;
import br.com.loja.erp.common.Money;
import br.com.loja.erp.finance.FinanceQueries;
import br.com.loja.erp.sales.SaleDtos.SaleSummary;
import br.com.loja.erp.sales.SaleViews;

/**
 * Indicadores calculados a partir dos dados persistidos.
 * Faturamento (vendas confirmadas) != Recebimentos (pagamentos validos) != Contas a receber (saldo em aberto).
 */
@RestController
@RequestMapping("/api/v1/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class DashboardController {

    public record DailyPoint(LocalDate date, BigDecimal revenue, BigDecimal received) {}

    public record Dashboard(LocalDate from, LocalDate to, BigDecimal revenue, BigDecimal received, long salesCount,
                            BigDecimal averageTicket, BigDecimal totalReceivable, long debtorsCount,
                            long overdueInstallments, BigDecimal overdueAmount, long lowStockProducts,
                            long outOfStockProducts, List<SaleSummary> latestSales, List<DailyPoint> daily) {}

    @PersistenceContext
    private EntityManager em;

    private final FinanceQueries finance;
    private final ProductRepository products;
    private final SaleViews sales;
    private final Clock clock;

    public DashboardController(FinanceQueries finance, ProductRepository products, SaleViews sales, Clock clock) {
        this.finance = finance;
        this.products = products;
        this.sales = sales;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Dashboard get(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        DateRange range = DateRange.of(from, to, clock);
        String zone = clock.getZone().getId();

        Object[] s = (Object[]) em.createNativeQuery("""
                SELECT COALESCE(SUM(total), 0), COUNT(*) FROM erp.sales
                 WHERE status = 'CONFIRMED' AND confirmed_at >= :start AND confirmed_at < :end
                """)
                .setParameter("start", range.start()).setParameter("end", range.endExclusive()).getSingleResult();
        BigDecimal revenue = Money.of(new BigDecimal(s[0].toString()));
        long count = ((Number) s[1]).longValue();

        BigDecimal received = Money.of(new BigDecimal(em.createNativeQuery("""
                SELECT COALESCE(SUM(amount), 0) FROM erp.payments
                 WHERE status = 'CONFIRMED' AND paid_at >= :start AND paid_at < :end
                """)
                .setParameter("start", range.start()).setParameter("end", range.endExclusive())
                .getSingleResult().toString()));

        Object[] rt = finance.receivableTotals();

        List<DailyPoint> daily = new ArrayList<>();
        if (ChronoUnit.DAYS.between(range.from(), range.to()) <= 92) {
            Map<LocalDate, BigDecimal[]> map = new HashMap<>();
            @SuppressWarnings("unchecked")
            List<Object[]> rows = em.createNativeQuery("""
                    SELECT d, SUM(rev), SUM(rec) FROM (
                        SELECT (confirmed_at AT TIME ZONE :zone)::date AS d, total AS rev, 0 AS rec FROM erp.sales
                         WHERE status = 'CONFIRMED' AND confirmed_at >= :start AND confirmed_at < :end
                        UNION ALL
                        SELECT (paid_at AT TIME ZONE :zone)::date, 0, amount FROM erp.payments
                         WHERE status = 'CONFIRMED' AND paid_at >= :start AND paid_at < :end
                    ) x GROUP BY d
                    """)
                    .setParameter("zone", zone)
                    .setParameter("start", range.start()).setParameter("end", range.endExclusive())
                    .getResultList();
            for (Object[] r : rows) {
                map.put(toDate(r[0]), new BigDecimal[] {Money.of(new BigDecimal(r[1].toString())),
                        Money.of(new BigDecimal(r[2].toString()))});
            }
            for (LocalDate d = range.from(); !d.isAfter(range.to()); d = d.plusDays(1)) {
                BigDecimal[] v = map.getOrDefault(d, new BigDecimal[] {Money.zero(), Money.zero()});
                daily.add(new DailyPoint(d, v[0], v[1]));
            }
        }

        BigDecimal avg = count == 0 ? Money.zero()
                : revenue.divide(BigDecimal.valueOf(count), Money.SCALE, Money.ROUNDING);
        return new Dashboard(range.from(), range.to(), revenue, received, count, avg,
                Money.of(new BigDecimal(rt[0].toString())), ((Number) rt[1]).longValue(), ((Number) rt[2]).longValue(),
                Money.of(new BigDecimal(rt[3].toString())), products.countLowStock(), products.countOutOfStock(),
                sales.search(null, null, null, LocalDate.of(2000, 1, 1).atStartOfDay(clock.getZone()).toInstant(),
                        LocalDate.now(clock).plusDays(1).atStartOfDay(clock.getZone()).toInstant(),
                        PageRequest.of(0, 8)).getContent(),
                daily);
    }

    private static LocalDate toDate(Object o) {
        return o instanceof java.sql.Date d ? d.toLocalDate() : o instanceof LocalDate l ? l : LocalDate.parse(o.toString());
    }
}
