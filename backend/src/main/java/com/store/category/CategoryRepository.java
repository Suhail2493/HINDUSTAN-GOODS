package com.store.category;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    Optional<Category> findBySlug(String slug);
    boolean existsBySlug(String slug);
    boolean existsBySlugAndIdNot(String slug, Long id);
    List<Category> findByActiveTrueOrderByDisplayOrderAscNameAsc();
    List<Category> findByParentIsNullAndActiveTrueOrderByDisplayOrderAscNameAsc();
    List<Category> findAllByOrderByDisplayOrderAscNameAsc();
    List<Category> findByParentId(Long parentId);
    long countByImageObjectKey(String objectKey);
}
