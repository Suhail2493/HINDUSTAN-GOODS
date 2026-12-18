package com.store.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:entityType IS NULL OR :entityType = '' OR a.entityType = :entityType)
              AND (:action IS NULL OR :action = '' OR a.action = :action)
            ORDER BY a.createdAt DESC
            """)
    Page<AuditLog> findFiltered(@Param("entityType") String entityType,
                                @Param("action") String action,
                                Pageable pageable);
}
