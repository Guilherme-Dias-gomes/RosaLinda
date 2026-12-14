package br.com.loja.erp.finance;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.loja.erp.finance.FinanceDtos.AllocationView;
import br.com.loja.erp.finance.FinanceDtos.PaymentResponse;

/** Leitura de pagamentos com nomes e alocacoes, sem N+1 (duas consultas por pagina). */
@Component
public class PaymentViews {

    @PersistenceContext
    private EntityManager em;

    @Transactional(readOnly = true)
    public Page<PaymentResponse> search(Long customerId, Long saleId, PaymentStatus status, Instant from, Instant to,
                                        Pageable pageable) {
        String where = """
                 where (:customerId is null or p.customerId = :customerId)
                   and (:status is null or p.status = :status)
                   and p.paidAt >= :from and p.paidAt < :to
                   and (:saleId is null or p.saleId = :saleId
                        or exists (select 1 from PaymentAllocation a, Installment i
                                    where a.payment = p and i.id = a.installmentId and i.receivable.saleId = :saleId))
                """;
        List<Object[]> rows = em.createQuery("""
                        select p, c.name, u.name, s.number from Payment p
                        left join Customer c on c.id = p.customerId
                        join User u on u.id = p.userId
                        left join Sale s on s.id = p.saleId
                        """ + where + " order by p.paidAt desc, p.id desc", Object[].class)
                .setParameter("customerId", customerId)
                .setParameter("saleId", saleId)
                .setParameter("status", status)
                .setParameter("from", from)
                .setParameter("to", to)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        Long total = em.createQuery("select count(p) from Payment p" + where, Long.class)
                .setParameter("customerId", customerId)
                .setParameter("saleId", saleId)
                .setParameter("status", status)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        List<Long> ids = rows.stream().map(r -> ((Payment) r[0]).getId()).toList();
        Map<Long, List<AllocationView>> allocations = allocations(ids);
        List<PaymentResponse> content = rows.stream().map(r -> {
            Payment p = (Payment) r[0];
            return toResponse(p, (String) r[1], (String) r[2], (Long) r[3], allocations.getOrDefault(p.getId(), List.of()),
                    null);
        }).toList();
        return new PageImpl<>(content, pageable, total);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(Long id, BigDecimal balanceAfter) {
        Object[] r = em.createQuery("""
                        select p, c.name, u.name, s.number from Payment p
                        left join Customer c on c.id = p.customerId
                        join User u on u.id = p.userId
                        left join Sale s on s.id = p.saleId
                        where p.id = :id
                        """, Object[].class)
                .setParameter("id", id)
                .getSingleResult();
        Payment p = (Payment) r[0];
        return toResponse(p, (String) r[1], (String) r[2], (Long) r[3],
                allocations(List.of(id)).getOrDefault(id, List.of()), balanceAfter);
    }

    private Map<Long, List<AllocationView>> allocations(List<Long> paymentIds) {
        if (paymentIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = em.createQuery("""
                        select a.payment.id, i.id, s.id, s.number, i.number, a.amount
                        from PaymentAllocation a, Installment i, Sale s
                        where i.id = a.installmentId and s.id = i.receivable.saleId and a.payment.id in :ids
                        order by a.id
                        """, Object[].class)
                .setParameter("ids", paymentIds)
                .getResultList();
        return rows.stream().collect(Collectors.groupingBy(r -> (Long) r[0],
                Collectors.mapping(r -> new AllocationView((Long) r[1], (Long) r[2], (Long) r[3], (Integer) r[4],
                        (BigDecimal) r[5]), Collectors.toList())));
    }

    private static PaymentResponse toResponse(Payment p, String customerName, String userName, Long saleNumber,
                                              List<AllocationView> allocations, BigDecimal balanceAfter) {
        return new PaymentResponse(p.getId(), p.getCustomerId(), customerName, p.getSaleId(), saleNumber,
                p.getAmount(), p.getMethod(), p.getStatus(), p.getPaidAt(), p.getUserId(), userName, p.getNotes(),
                p.getReversedAt(), p.getReversalReason(), allocations, balanceAfter);
    }
}
