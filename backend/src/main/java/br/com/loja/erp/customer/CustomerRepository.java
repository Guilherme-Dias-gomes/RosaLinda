package br.com.loja.erp.customer;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Query("""
            select c from Customer c
            where (:active is null or c.active = :active)
              and (:q is null
                   or lower(c.name) like lower(concat('%', cast(:q as string), '%'))
                   or lower(c.email) like lower(concat('%', cast(:q as string), '%'))
                   or (:digits is not null and (replace(replace(replace(replace(replace(replace(c.phone, '(', ''), ')', ''), '-', ''), ' ', ''), '+', ''), '.', '') like concat('%', cast(:digits as string), '%')
                                                or c.cpf = :digits)))
            """)
    Page<Customer> search(@Param("q") String q, @Param("digits") String digits, @Param("active") Boolean active,
                          Pageable pageable);

    boolean existsByCpfAndIdNot(String cpf, Long id);

    boolean existsByCpf(String cpf);

    /** Serializa operacoes financeiras concorrentes do mesmo cliente. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id = :id")
    Optional<Customer> findByIdForUpdate(@Param("id") Long id);
}
