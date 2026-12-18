package com.store.product;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductMediaRepository extends JpaRepository<ProductMedia, Long> {

    List<ProductMedia> findByProductIdOrderByDisplayOrderAscIdAsc(Long productId);

    List<ProductMedia> findByProductIdAndVariantIdOrderByDisplayOrderAscIdAsc(Long productId, Long variantId);

    Optional<ProductMedia> findByIdAndProductId(Long id, Long productId);

    Optional<ProductMedia> findFirstByProductIdAndIsPrimaryTrue(Long productId);

    @Query("SELECT COALESCE(MAX(m.displayOrder), -1) FROM ProductMedia m WHERE m.product.id = :productId")
    int findMaxDisplayOrder(@Param("productId") Long productId);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE ProductMedia m SET m.isPrimary = false WHERE m.product.id = :productId")
    void clearPrimaryForProduct(@Param("productId") Long productId);

    long countByObjectKey(String objectKey);
}
