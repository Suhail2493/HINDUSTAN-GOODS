package com.store.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    @Query("""
            SELECT oi FROM OrderItem oi
            JOIN oi.order o
            WHERE o.user.id = :userId
              AND oi.product.id = :productId
              AND o.paymentStatus = com.store.payment.PaymentStatus.PAID
              AND o.orderStatus IN (
                  com.store.order.OrderStatus.CONFIRMED,
                  com.store.order.OrderStatus.PROCESSING,
                  com.store.order.OrderStatus.SHIPPED,
                  com.store.order.OrderStatus.DELIVERED
              )
            ORDER BY o.createdAt DESC
            """)
    List<OrderItem> findEligiblePurchaseItemsForReview(@Param("userId") Long userId,
                                                       @Param("productId") Long productId);
}
