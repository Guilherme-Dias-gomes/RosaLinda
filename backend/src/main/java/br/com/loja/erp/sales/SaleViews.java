package br.com.loja.erp.sales;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.common.Money;
import br.com.loja.erp.common.NotFoundException;
import br.com.loja.erp.finance.FinanceQueries;
import br.com.loja.erp.sales.SaleDtos.FinancialStatus;
import br.com.loja.erp.sales.SaleDtos.SaleDetail;
import br.com.loja.erp.sales.SaleDtos.SaleItemResponse;
import br.com.loja.erp.sales.SaleDtos.SaleSummary;

/** Leitura de vendas com status financeiro derivado dos pagamentos validos. */
@Component
public class SaleViews {

    @PersistenceContext
    private EntityManager em;

    private final FinanceQueries finance;

    public SaleViews(FinanceQueries finance) {
        this.finance = finance;
    }

    @Transactional(readOnly = true)
    public Page<SaleSummary> search(Long customerId, SaleStatus status, Long number, Instant from, Instant to,
                                    Pageable pageable) {
        String where = """
                 where (:customerId is null or s.customerId = :customerId)
                   and (:status is null or s.status = :status)
                   and (:number is null or s.number = :number)
                   and s.createdAt >= :from and s.createdAt < :to
                """;
        List<Object[]> rows = em.createQuery("""
                        select s, c.name, u.name from Sale s
                        left join Customer c on c.id = s.customerId
                        join User u on u.id = s.userId
                        """ + where + " order by s.createdAt desc, s.id desc", Object[].class)
                .setParameter("customerId", customerId)
                .setParameter("status", status)
                .setParameter("number", number)
                .setParameter("from", from)
                .setParameter("to", to)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        Long total = em.createQuery("select count(s) from Sale s" + where, Long.class)
                .setParameter("customerId", customerId)
                .setParameter("status", status)
                .setParameter("number", number)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        Map<Long, BigDecimal> paid = finance.paidBySale(rows.stream().map(r -> ((Sale) r[0]).getId()).toList());
        List<SaleSummary> content = rows.stream()
                .map(r -> summary((Sale) r[0], (String) r[1], (String) r[2], paid))
                .toList();
        return new PageImpl<>(content, pageable, total);
    }

    @Transactional(readOnly = true)
    public SaleDetail detail(Long id) {
        List<Object[]> rows = em.createQuery("""
                        select s, c.name, u.name, cb.name from Sale s
                        left join Customer c on c.id = s.customerId
                        join User u on u.id = s.userId
                        left join User cb on cb.id = s.cancelledBy
                        where s.id = :id
                        """, Object[].class)
                .setParameter("id", id)
                .getResultList();
        if (rows.isEmpty()) {
            throw new NotFoundException("Venda nao encontrada.");
        }
        Object[] r = rows.get(0);
        Sale s = (Sale) r[0];
        Map<Long, BigDecimal> paid = finance.paidBySale(List.of(id));
        List<SaleItemResponse> items = em.createQuery("""
                        select new br.com.loja.erp.sales.SaleDtos$SaleItemResponse(
                            i.id, i.productId, p.name, p.sku, i.quantity, i.unitPrice, i.total)
                        from SaleItem i join Product p on p.id = i.productId
                        where i.sale.id = :id order by i.id
                        """, SaleItemResponse.class)
                .setParameter("id", id)
                .getResultList();
        return new SaleDetail(summary(s, (String) r[1], (String) r[2], paid), s.getSubtotal(), s.getDiscount(),
                s.getNotes(), s.getCancelledAt(), s.getCancelReason(), (String) r[3], items,
                finance.installmentsOfSales(List.of(id)));
    }

    private static SaleSummary summary(Sale s, String customerName, String userName, Map<Long, BigDecimal> paidMap) {
        BigDecimal paid = s.getStatus() == SaleStatus.CANCELLED ? Money.zero()
                : paidMap.getOrDefault(s.getId(), Money.zero());
        BigDecimal remaining = s.getStatus() == SaleStatus.CANCELLED ? Money.zero() : s.getTotal().subtract(paid);
        FinancialStatus fs;
        if (s.getStatus() == SaleStatus.CANCELLED) {
            fs = FinancialStatus.CANCELADA;
        } else if (remaining.signum() == 0) {
            fs = FinancialStatus.PAGA;
        } else if (paid.signum() > 0) {
            fs = FinancialStatus.PARCIAL;
        } else {
            fs = FinancialStatus.PENDENTE;
        }
        return new SaleSummary(s.getId(), s.getNumber(), s.getCustomerId(), customerName, s.getUserId(), userName,
                s.getStatus(), fs, s.getTotal(), paid, remaining, s.getConfirmedAt() != null ? s.getConfirmedAt()
                : s.getCreatedAt());
    }
}
