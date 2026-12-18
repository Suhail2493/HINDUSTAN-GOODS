package com.store.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    Optional<Order> findByOrderNumber(String orderNumber);

    Optional<Order> findByOrderNumberAndUserId(String orderNumber, Long userId);

    Page<Order> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("""
            SELECT o FROM Order o
            WHERE o.orderStatus = com.store.order.OrderStatus.PENDING_PAYMENT
              AND o.stockReleased = false
              AND o.stockReservedUntil IS NOT NULL
              AND o.stockReservedUntil < :now
            """)
    List<Order> findExpiredReservations(@Param("now") Instant now);

    long countByOrderStatus(OrderStatus status);
}
