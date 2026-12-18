package com.store.order;

import com.store.payment.PaymentStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderItemDto(
            Long id,
            Long productId,
            Long variantId,
            String sku,
            String productName,
            String variantName,
            String thumbnailUrl,
            int quantity,
            BigDecimal unitRegularPrice,
            BigDecimal unitSalePrice,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {}

    public record PaymentDto(
            Long id,
            String gateway,
            String gatewayOrderId,
            String gatewayPaymentId,
            String methodDetail,
            BigDecimal amount,
            String currency,
            PaymentStatus status,
            String failureCode,
            String failureDescription,
            Instant paidAt,
            Instant createdAt
    ) {}

    public record ShipmentDto(
            String courierName,
            String trackingNumber,
            String trackingUrl,
            String deliveryStatus,
            Instant shippedAt,
            Instant estimatedDeliveryAt,
            Instant deliveredAt,
            String notes
    ) {}

    public record RefundDto(
            Long id,
            String orderNumber,
            String gatewayRefundId,
            BigDecimal amount,
            String currency,
            String status,
            String reason,
            Instant processedAt,
            Instant createdAt
    ) {}

    public record ReturnDto(
            Long id,
            String orderNumber,
            String reason,
            String comments,
            String status,
            String adminNotes,
            Instant requestedAt,
            Instant resolvedAt
    ) {}

    public record OrderSummaryDto(
            Long id,
            String orderNumber,
            String customerName,
            String customerEmail,
            OrderStatus orderStatus,
            PaymentStatus paymentStatus,
            String paymentMethod,
            BigDecimal totalAmount,
            String currency,
            int itemCount,
            Instant createdAt
    ) {}

    public record OrderDetailDto(
            Long id,
            String orderNumber,
            Long customerId,
            String customerName,
            String customerEmail,
            OrderStatus orderStatus,
            PaymentStatus paymentStatus,
            String paymentMethod,
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal productDiscountAmount,
            String couponCode,
            BigDecimal couponDiscountAmount,
            BigDecimal shippingAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String shippingFullName,
            String shippingPhone,
            String shippingLine1,
            String shippingLine2,
            String shippingCity,
            String shippingState,
            String shippingPostalCode,
            String shippingCountry,
            String customerNotes,
            Instant confirmedAt,
            Instant cancelledAt,
            String cancellationReason,
            List<OrderItemDto> items,
            List<PaymentDto> payments,
            ShipmentDto shipment,
            List<RefundDto> refunds,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record UpdateOrderStatusRequest(
            @NotNull OrderStatus orderStatus,
            String notes
    ) {}

    public record UpdateShipmentRequest(
            @NotBlank @Size(max = 120) String courierName,
            @NotBlank @Size(max = 120) String trackingNumber,
            @Size(max = 512) String trackingUrl,
            @NotBlank @Size(max = 40) String deliveryStatus,
            Instant estimatedDeliveryAt,
            @Size(max = 500) String notes
    ) {}

    public record CancelOrderRequest(
            @Size(max = 500) String reason
    ) {}

    public record InitiateRefundRequest(
            @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(max = 255) String reason
    ) {}

    public record CreateReturnRequest(
            @NotBlank @Size(max = 255) String reason,
            String comments
    ) {}

    public record ResolveReturnRequest(
            @NotBlank String status, // APPROVED, REJECTED, COMPLETED
            String adminNotes,
            boolean issueFullRefund
    ) {}
}
