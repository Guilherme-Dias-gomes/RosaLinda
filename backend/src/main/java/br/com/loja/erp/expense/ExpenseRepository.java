package br.com.loja.erp.expense;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    Optional<Expense> findByIdempotencyKey(String key);

    /** dateField: DUE (vencimento), COMPETENCE (competencia) ou PAID (pagamento). */
    @EntityGraph(attributePaths = "category")
    @Query("""
            select e from Expense e
            where (:status is null or e.status = :status)
              and (:categoryId is null or e.category.id = :categoryId)
              and (:q is null or lower(e.description) like lower(concat('%', cast(:q as string), '%')))
              and ((:dateField = 'DUE' and e.dueDate between :from and :to)
                or (:dateField = 'COMPETENCE' and e.competenceDate between :from and :to)
                or (:dateField = 'PAID' and e.paidDate between :from and :to))
            """)
    Page<Expense> search(@Param("status") ExpenseStatus status, @Param("categoryId") Long categoryId,
                         @Param("q") String q, @Param("dateField") String dateField,
                         @Param("from") LocalDate from, @Param("to") LocalDate to, Pageable pageable);
}
