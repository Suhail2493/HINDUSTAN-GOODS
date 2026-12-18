package com.store.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    Optional<Inventory> findByProductIdAndVariantIsNull(Long productId);

    Optional<Inventory> findByVariantId(Long variantId);

    List<Inventory> findByProductId(Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.product.id = :productId AND i.variant IS NULL")
    Optional<Inventory> findForUpdateByProductId(@Param("productId") Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.variant.id = :variantId")
    Optional<Inventory> findForUpdateByVariantId(@Param("variantId") Long variantId);

    @Query("""
            SELECT i FROM Inventory i
            WHERE i.product.archived = false
              AND (i.quantityAvailable - i.quantityReserved) <= i.lowStockThreshold
            ORDER BY (i.quantityAvailable - i.quantityReserved) ASC
            """)
    Page<Inventory> findLowStockItems(Pageable pageable);

    @Query("""
            SELECT i FROM Inventory i
            JOIN FETCH i.product p
            WHERE p.archived = false
              AND (:q IS NULL OR :q = ''
                OR LOWER(i.sku) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(p.name) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Inventory> searchInventory(@Param("q") String q, Pageable pageable);
}
