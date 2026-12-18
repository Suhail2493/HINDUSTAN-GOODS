package com.store.order;

import com.store.audit.AuditLogService;
import com.store.common.PagedResponse;
import com.store.exception.BadRequestException;
import com.store.exception.ResourceNotFoundException;
import com.store.inventory.InventoryService;
import com.store.notification.NotificationService;
import com.store.payment.*;
import com.store.shipping.Shipment;
import com.store.shipping.ShipmentRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final ShipmentRepository shipmentRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final InventoryService inventoryService;
    private final RazorpayGatewayClient razorpayGatewayClient;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final OrderMapper orderMapper;

    public OrderService(OrderRepository orderRepository,
                        PaymentRepository paymentRepository,
                        RefundRepository refundRepository,
                        ShipmentRepository shipmentRepository,
                        ReturnRequestRepository returnRequestRepository,
                        InventoryService inventoryService,
                        RazorpayGatewayClient razorpayGatewayClient,
                        NotificationService notificationService,
                        AuditLogService auditLogService,
                        OrderMapper orderMapper) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.shipmentRepository = shipmentRepository;
        this.returnRequestRepository = returnRequestRepository;
        this.inventoryService = inventoryService;
        this.razorpayGatewayClient = razorpayGatewayClient;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.orderMapper = orderMapper;
    }

    @Transactional(readOnly = true)
    public PagedResponse<OrderDtos.OrderSummaryDto> listMyOrders(Long userId, int page, int size) {
        var pageable = PageRequest.of(page, Math.min(size, 50));
        return PagedResponse.from(orderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(orderMapper::toSummary));
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderDetailDto getMyOrder(Long userId, String orderNumber) {
        Order order = orderRepository.findByOrderNumberAndUserId(orderNumber, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        return orderMapper.toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderDetailDto cancelMyOrder(Long userId, String orderNumber, String reason) {
        Order order = orderRepository.findByOrderNumberAndUserId(orderNumber, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (order.getOrderStatus() == OrderStatus.SHIPPED
                || order.getOrderStatus() == OrderStatus.DELIVERED
                || order.getOrderStatus() == OrderStatus.CANCELLED
                || order.getOrderStatus() == OrderStatus.RETURNED) {
            throw new BadRequestException("Order cannot be cancelled at stage: " + order.getOrderStatus());
        }

        return performCancellation(order, reason, userId, true);
    }

    @Transactional
    public OrderDtos.ReturnDto requestReturn(Long userId, String orderNumber, OrderDtos.CreateReturnRequest req) {
        Order order = orderRepository.findByOrderNumberAndUserId(orderNumber, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (order.getOrderStatus() != OrderStatus.DELIVERED || order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new BadRequestException("Returns can only be requested for delivered prepaid orders");
        }

        ReturnRequest rr = new ReturnRequest();
        rr.setOrder(order);
        rr.setUser(order.getUser());
        rr.setReason(req.reason().trim());
        rr.setComments(req.comments());
        rr.setStatus("REQUESTED");
        rr = returnRequestRepository.save(rr);

        order.setOrderStatus(OrderStatus.RETURN_REQUESTED);
        orderRepository.save(order);

        return orderMapper.toReturnDto(rr);
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.ReturnDto> listMyReturns(Long userId) {
        return returnRequestRepository.findByUserIdOrderByRequestedAtDesc(userId)
                .stream().map(orderMapper::toReturnDto).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.RefundDto> listMyRefunds(Long userId) {
        return refundRepository.findByOrderUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(r -> orderMapper.toRefundDto(r, r.getOrder().getOrderNumber()))
                .toList();
    }

    // --- Admin Order Management ---

    @Transactional(readOnly = true)
    public PagedResponse<OrderDtos.OrderSummaryDto> listAdminOrders(
            String q,
            OrderStatus orderStatus,
            PaymentStatus paymentStatus,
            Instant fromDate,
            Instant toDate,
            int page,
            int size) {
        Specification<Order> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (orderStatus != null) {
                predicates.add(cb.equal(root.get("orderStatus"), orderStatus));
            }
            if (paymentStatus != null) {
                predicates.add(cb.equal(root.get("paymentStatus"), paymentStatus));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                var userJoin = root.join("user");
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("orderNumber")), pattern),
                        cb.like(cb.lower(userJoin.get("email")), pattern),
                        cb.like(cb.lower(root.get("shippingFullName")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        var pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        return PagedResponse.from(orderRepository.findAll(spec, pageable).map(orderMapper::toSummary));
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderDetailDto getAdminOrder(String orderNumber) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        return orderMapper.toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderDetailDto updateOrderStatus(String orderNumber, OrderDtos.UpdateOrderStatusRequest req) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        OrderStatus target = req.orderStatus();
        if ((target == OrderStatus.PROCESSING || target == OrderStatus.SHIPPED || target == OrderStatus.DELIVERED)
                && order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new BadRequestException("Unpaid orders cannot enter fulfillment (" + target + ")");
        }
        if (target == OrderStatus.CANCELLED) {
            return performCancellation(order, req.notes(), null, true);
        }

        order.setOrderStatus(target);
        order = orderRepository.save(order);

        if (target == OrderStatus.DELIVERED) {
            shipmentRepository.findByOrderId(order.getId()).ifPresent(s -> {
                s.setDeliveryStatus("DELIVERED");
                s.setDeliveredAt(Instant.now());
                shipmentRepository.save(s);
            });
            notificationService.sendOrderDeliveredEmail(order.getUser().getEmail(), order.getOrderNumber());
        }

        auditLogService.record("ORDER_STATUS_UPDATED", "Order", orderNumber,
                Map.of("newStatus", target.name()));
        return orderMapper.toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderDetailDto updateShipment(String orderNumber, OrderDtos.UpdateShipmentRequest req) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new BadRequestException("Cannot ship an unpaid order");
        }

        Shipment shipment = shipmentRepository.findByOrderId(order.getId()).orElseGet(() -> {
            Shipment s = new Shipment();
            s.setOrder(order);
            return s;
        });

        shipment.setCourierName(req.courierName().trim());
        shipment.setTrackingNumber(req.trackingNumber().trim());
        shipment.setTrackingUrl(req.trackingUrl());
        shipment.setDeliveryStatus(req.deliveryStatus().trim().toUpperCase(Locale.ROOT));
        shipment.setEstimatedDeliveryAt(req.estimatedDeliveryAt());
        shipment.setNotes(req.notes());
        if (shipment.getShippedAt() == null) {
            shipment.setShippedAt(Instant.now());
        }
        if ("DELIVERED".equals(shipment.getDeliveryStatus())) {
            shipment.setDeliveredAt(Instant.now());
            order.setOrderStatus(OrderStatus.DELIVERED);
            notificationService.sendOrderDeliveredEmail(order.getUser().getEmail(), orderNumber);
        } else {
            order.setOrderStatus(OrderStatus.SHIPPED);
            notificationService.sendOrderShippedEmail(
                    order.getUser().getEmail(), orderNumber, shipment.getCourierName(), shipment.getTrackingNumber());
        }
        shipmentRepository.save(shipment);
        orderRepository.save(order);

        auditLogService.record("ORDER_SHIPMENT_UPDATED", "Order", orderNumber,
                Map.of("courier", shipment.getCourierName(), "trackingNumber", shipment.getTrackingNumber()));
        return orderMapper.toDetail(order);
    }

    @Transactional
    public OrderDtos.RefundDto initiateRefund(String orderNumber, OrderDtos.InitiateRefundRequest req, Long adminUserId) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        Payment paidPayment = paymentRepository.findFirstByOrderIdAndStatusOrderByCreatedAtDesc(
                        order.getId(), PaymentStatus.PAID)
                .or(() -> paymentRepository.findFirstByOrderIdAndStatusOrderByCreatedAtDesc(
                        order.getId(), PaymentStatus.PARTIALLY_REFUNDED))
                .orElseThrow(() -> new BadRequestException("No settled prepaid payment found for refund"));

        BigDecimal alreadyRefunded = refundRepository.findByOrderIdOrderByCreatedAtDesc(order.getId())
                .stream()
                .map(Refund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal refundableRemaining = paidPayment.getAmount().subtract(alreadyRefunded);
        BigDecimal refundAmount = req.amount() != null ? req.amount() : refundableRemaining;

        if (refundAmount.compareTo(BigDecimal.ZERO) <= 0 || refundAmount.compareTo(refundableRemaining) > 0) {
            throw new BadRequestException("Invalid refund amount. Remaining refundable: ₹" + refundableRemaining);
        }

        long amountPaise = refundAmount.multiply(BigDecimal.valueOf(100)).longValueExact();
        String gatewayRefundId = razorpayGatewayClient.createRefund(
                paidPayment.getGatewayPaymentId(), amountPaise, req.reason());

        Refund refund = new Refund();
        refund.setPayment(paidPayment);
        refund.setOrder(order);
        refund.setGatewayRefundId(gatewayRefundId);
        refund.setAmount(refundAmount);
        refund.setCurrency(order.getCurrency());
        refund.setStatus("PROCESSED");
        refund.setReason(req.reason());
        refund.setInitiatedBy(adminUserId);
        refund.setProcessedAt(Instant.now());
        refund = refundRepository.save(refund);

        boolean fullyRefunded = alreadyRefunded.add(refundAmount).compareTo(paidPayment.getAmount()) >= 0;
        PaymentStatus newPayStatus = fullyRefunded ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
        paidPayment.setStatus(newPayStatus);
        paymentRepository.save(paidPayment);

        order.setPaymentStatus(newPayStatus);
        orderRepository.save(order);

        auditLogService.record("REFUND_INITIATED", "Refund", gatewayRefundId,
                Map.of("orderNumber", orderNumber, "amount", refundAmount));
        notificationService.sendRefundConfirmationEmail(
                order.getUser().getEmail(), orderNumber, "₹" + refundAmount, gatewayRefundId);

        return orderMapper.toRefundDto(refund, orderNumber);
    }

    @Transactional(readOnly = true)
    public PagedResponse<OrderDtos.ReturnDto> listAdminReturns(int page, int size) {
        var pageable = PageRequest.of(page, Math.min(size, 100));
        return PagedResponse.from(returnRequestRepository.findAllByOrderByRequestedAtDesc(pageable)
                .map(orderMapper::toReturnDto));
    }

    @Transactional
    public OrderDtos.ReturnDto resolveReturn(Long returnId, OrderDtos.ResolveReturnRequest req, Long adminUserId) {
        ReturnRequest rr = returnRequestRepository.findById(returnId)
                .orElseThrow(() -> new ResourceNotFoundException("Return request not found"));
        String nextStatus = req.status().trim().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVED", "REJECTED", "COMPLETED").contains(nextStatus)) {
            throw new BadRequestException("Return status must be APPROVED, REJECTED, or COMPLETED");
        }
        rr.setStatus(nextStatus);
        rr.setAdminNotes(req.adminNotes());
        rr.setResolvedAt(Instant.now());
        rr = returnRequestRepository.save(rr);

        Order order = rr.getOrder();
        if ("COMPLETED".equals(nextStatus) || ("APPROVED".equals(nextStatus) && req.issueFullRefund())) {
            order.setOrderStatus(OrderStatus.RETURNED);
            for (OrderItem item : order.getItems()) {
                Long variantId = item.getVariant() != null ? item.getVariant().getId() : null;
                inventoryService.restockAfterReturnOrCancel(
                        item.getProduct().getId(), variantId, item.getQuantity(),
                        order.getOrderNumber(), "Restocked on approved return");
            }
            if (req.issueFullRefund()) {
                initiateRefund(order.getOrderNumber(),
                        new OrderDtos.InitiateRefundRequest(null, "Return approved: " + rr.getReason()),
                        adminUserId);
            }
            orderRepository.save(order);
        } else if ("REJECTED".equals(nextStatus)) {
            order.setOrderStatus(OrderStatus.DELIVERED);
            orderRepository.save(order);
        }

        auditLogService.record("RETURN_RESOLVED", "ReturnRequest", returnId.toString(),
                Map.of("status", nextStatus, "orderNumber", order.getOrderNumber()));
        return orderMapper.toReturnDto(rr);
    }

    @Transactional
    public void releaseExpiredReservations() {
        List<Order> expired = orderRepository.findExpiredReservations(Instant.now());
        for (Order order : expired) {
            for (OrderItem item : order.getItems()) {
                Long variantId = item.getVariant() != null ? item.getVariant().getId() : null;
                inventoryService.releaseReservedStock(
                        item.getProduct().getId(), variantId, item.getQuantity(),
                        order.getOrderNumber(), "Released after payment timeout");
            }
            order.setStockReleased(true);
            order.setOrderStatus(OrderStatus.CANCELLED);
            order.setCancelledAt(Instant.now());
            order.setCancellationReason("Prepaid payment window expired");
            orderRepository.save(order);
        }
    }

    private OrderDtos.OrderDetailDto performCancellation(Order order, String reason, Long actorUserId, boolean refundIfPaid) {
        if (order.getOrderStatus() == OrderStatus.PENDING_PAYMENT && !order.isStockReleased()) {
            for (OrderItem item : order.getItems()) {
                Long variantId = item.getVariant() != null ? item.getVariant().getId() : null;
                inventoryService.releaseReservedStock(
                        item.getProduct().getId(), variantId, item.getQuantity(),
                        order.getOrderNumber(), "Order cancelled before payment");
            }
            order.setStockReleased(true);
        } else if (order.getPaymentStatus() == PaymentStatus.PAID) {
            for (OrderItem item : order.getItems()) {
                Long variantId = item.getVariant() != null ? item.getVariant().getId() : null;
                inventoryService.restockAfterReturnOrCancel(
                        item.getProduct().getId(), variantId, item.getQuantity(),
                        order.getOrderNumber(), "Restocked on order cancellation");
            }
            if (refundIfPaid) {
                initiateRefund(order.getOrderNumber(),
                        new OrderDtos.InitiateRefundRequest(null, reason != null ? reason : "Order cancelled"),
                        actorUserId);
            }
        }

        order.setOrderStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(Instant.now());
        order.setCancellationReason(reason != null ? reason : "Cancelled");
        order = orderRepository.save(order);

        auditLogService.record("ORDER_CANCELLED", "Order", order.getOrderNumber(),
                Map.of("reason", order.getCancellationReason()));
        notificationService.sendOrderCancelledEmail(
                order.getUser().getEmail(), order.getOrderNumber(), order.getCancellationReason());

        return orderMapper.toDetail(order);
    }
}
