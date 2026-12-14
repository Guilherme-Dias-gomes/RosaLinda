package br.com.loja.erp.catalog;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @EntityGraph(attributePaths = "category")
    @Query("""
            select p from Product p
            where (:active is null or p.active = :active)
              and (:categoryId is null or p.category.id = :categoryId)
              and (:q is null
                   or lower(p.name) like lower(concat('%', cast(:q as string), '%'))
                   or lower(p.sku) like lower(concat('%', cast(:q as string), '%'))
                   or p.barcode = :q
                   or lower(p.brand) like lower(concat('%', cast(:q as string), '%')))
              and (:stock is null
                   or (:stock = 'SEM_ESTOQUE' and p.stockQuantity = 0)
                   or (:stock = 'BAIXO' and p.stockQuantity <= p.minStock)
                   or (:stock = 'DISPONIVEL' and p.stockQuantity > 0))
            """)
    Page<Product> search(@Param("q") String q, @Param("categoryId") Long categoryId, @Param("active") Boolean active,
                         @Param("stock") String stock, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    @Query("select p from Product p where p.id in :ids order by p.id")
    List<Product> findAllByIdInOrderById(@Param("ids") Collection<Long> ids);

    @Query("select count(p) > 0 from Product p where lower(p.sku) = lower(:sku) and (:excludeId is null or p.id <> :excludeId)")
    boolean skuInUse(@Param("sku") String sku, @Param("excludeId") Long excludeId);

    @Query("select count(p) > 0 from Product p where p.barcode = :barcode and (:excludeId is null or p.id <> :excludeId)")
    boolean barcodeInUse(@Param("barcode") String barcode, @Param("excludeId") Long excludeId);

    @Query("select count(p) from Product p where p.active = true and p.stockQuantity = 0")
    long countOutOfStock();

    @Query("select count(p) from Product p where p.active = true and p.stockQuantity > 0 and p.stockQuantity <= p.minStock")
    long countLowStock();
}
