package com.store.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    Optional<Product> findBySlugAndArchivedFalse(String slug);

    Optional<Product> findByIdAndArchivedFalse(Long id);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, Long id);

    List<Product> findTop10ByPublishedTrueAndArchivedFalseAndCategoryIdAndIdNotOrderByTotalSoldDesc(
            Long categoryId, Long excludeProductId);

    @Query("""
            SELECT DISTINCT p.brand FROM Product p
            WHERE p.published = true AND p.archived = false AND p.brand IS NOT NULL AND p.brand <> ''
            ORDER BY p.brand ASC
            """)
    List<String> findDistinctActiveBrands();

    @Query("""
            SELECT p FROM Product p
            WHERE p.published = true AND p.archived = false
              AND (LOWER(p.name) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(COALESCE(p.brand, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(p.category.name) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY p.totalSold DESC, p.createdAt DESC
            """)
    Page<Product> searchSuggestions(@Param("q") String q, Pageable pageable);

    long countByArchivedFalse();
}
