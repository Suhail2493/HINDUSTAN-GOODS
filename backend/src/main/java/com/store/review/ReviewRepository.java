package com.store.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByOrderItemId(Long orderItemId);

    Page<Review> findByProductIdAndStatus(Long productId, String status, Pageable pageable);

    List<Review> findByProductIdAndStatus(Long productId, String status);

    Page<Review> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("""
            SELECT r FROM Review r
            WHERE (:status IS NULL OR :status = '' OR r.status = :status)
              AND (:onlyReported = false OR r.reportedCount > 0)
            ORDER BY r.reportedCount DESC, r.createdAt DESC
            """)
    Page<Review> findForModeration(@Param("status") String status,
                                   @Param("onlyReported") boolean onlyReported,
                                   Pageable pageable);
}
