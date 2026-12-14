package br.com.loja.erp.stock;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    @Query(value = """
            select new br.com.loja.erp.stock.StockDtos$MovementResponse(
                m.id, m.productId, p.name, p.sku, m.type, m.quantity, m.balanceAfter, m.reason, m.saleId,
                m.userId, u.name, m.createdAt)
            from StockMovement m
            join Product p on p.id = m.productId
            join User u on u.id = m.userId
            where (:productId is null or m.productId = :productId)
              and (:type is null or m.type = :type)
              and m.createdAt >= :from and m.createdAt < :to
            """,
            countQuery = """
            select count(m) from StockMovement m
            where (:productId is null or m.productId = :productId)
              and (:type is null or m.type = :type)
              and m.createdAt >= :from and m.createdAt < :to
            """)
    Page<StockDtos.MovementResponse> search(@Param("productId") Long productId, @Param("type") MovementType type,
                               @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query("select coalesce(sum(m.quantity), 0) from StockMovement m where m.productId = :productId")
    long sumByProduct(@Param("productId") Long productId);
}
