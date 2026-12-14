package br.com.loja.erp.finance;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReceivableRepository extends JpaRepository<Receivable, Long> {
    Optional<Receivable> findBySaleId(Long saleId);
}
