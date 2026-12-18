package com.store.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {
    List<ReturnRequest> findByUserIdOrderByRequestedAtDesc(Long userId);
    Page<ReturnRequest> findAllByOrderByRequestedAtDesc(Pageable pageable);
}
