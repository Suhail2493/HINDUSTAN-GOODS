package com.store.order;

import com.store.payment.Payment;
import com.store.payment.PaymentRepository;
import com.store.payment.Refund;
import com.store.payment.RefundRepository;
import com.store.shipping.Shipment;
import com.store.shipping.ShipmentRepository;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderMapper {

    private final PaymentRepository paymentRepository;
    private final ShipmentRepository shipmentRepository;
    private final RefundRepository refundRepository;

    public OrderMapper(PaymentRepository paymentRepository,
                       ShipmentRepository shipmentRepository,
                       RefundRepository refundRepository) {
        this.paymentRepository = paymentRepository;
        this.shipmentRepository = shipmentRepository;
        this.refundRepository = refundRepository;
    }

    public OrderDtos.OrderSummaryDto toSummary(Order o) {
        int count = o.getItems().stream().mapToInt(OrderItem::getQuantity).sum();
        return new OrderDtos.OrderSummaryDto(
                o.getId(),
                o.getOrderNumber(),
                o.getUser().getFullName(),
                o.getUser().getEmail(),
                o.getOrderStatus(),
                o.getPaymentStatus(),
                o.getPaymentMethod(),
                o.getTotalAmount(),
                o.getCurrency(),
                count,
                o.getCreatedAt()
        );
    }

    public OrderDtos.OrderDetailDto toDetail(Order o) {
        List<OrderDtos.OrderItemDto> items = o.getItems().stream()
                .map(i -> new OrderDtos.OrderItemDto(
                        i.getId(),
                        i.getProduct().getId(),
                        i.getVariant() != null ? i.getVariant().getId() : null,
                        i.getSku(),
                        i.getProductName(),
                        i.getVariantName(),
                        i.getThumbnailUrl(),
                        i.getQuantity(),
                        i.getUnitRegularPrice(),
                        i.getUnitSalePrice(),
                        i.getTaxAmount(),
                        i.getLineTotal()
                ))
                .toList();

        List<OrderDtos.PaymentDto> payments = paymentRepository.findByOrderIdOrderByCreatedAtDesc(o.getId())
                .stream()
                .map(this::toPaymentDto)
                .toList();

        OrderDtos.ShipmentDto shipmentDto = shipmentRepository.findByOrderId(o.getId())
                .map(this::toShipmentDto)
                .orElse(null);

        List<OrderDtos.RefundDto> refunds = refundRepository.findByOrderIdOrderByCreatedAtDesc(o.getId())
                .stream()
                .map(r -> toRefundDto(r, o.getOrderNumber()))
                .toList();

        return new OrderDtos.OrderDetailDto(
                o.getId(),
                o.getOrderNumber(),
                o.getUser().getId(),
                o.getUser().getFullName(),
                o.getUser().getEmail(),
                o.getOrderStatus(),
                o.getPaymentStatus(),
                o.getPaymentMethod(),
                o.getCurrency(),
                o.getSubtotalAmount(),
                o.getProductDiscountAmount(),
                o.getCouponCode(),
                o.getCouponDiscountAmount(),
                o.getShippingAmount(),
                o.getTaxAmount(),
                o.getTotalAmount(),
                o.getShippingFullName(),
                o.getShippingPhone(),
                o.getShippingLine1(),
                o.getShippingLine2(),
                o.getShippingCity(),
                o.getShippingState(),
                o.getShippingPostalCode(),
                o.getShippingCountry(),
                o.getCustomerNotes(),
                o.getConfirmedAt(),
                o.getCancelledAt(),
                o.getCancellationReason(),
                items,
                payments,
                shipmentDto,
                refunds,
                o.getCreatedAt(),
                o.getUpdatedAt()
        );
    }

    public OrderDtos.PaymentDto toPaymentDto(Payment p) {
        return new OrderDtos.PaymentDto(
                p.getId(),
                p.getGateway(),
                p.getGatewayOrderId(),
                p.getGatewayPaymentId(),
                p.getMethodDetail(),
                p.getAmount(),
                p.getCurrency(),
                p.getStatus(),
                p.getFailureCode(),
                p.getFailureDescription(),
                p.getPaidAt(),
                p.getCreatedAt()
        );
    }

    public OrderDtos.ShipmentDto toShipmentDto(Shipment s) {
        return new OrderDtos.ShipmentDto(
                s.getCourierName(),
                s.getTrackingNumber(),
                s.getTrackingUrl(),
                s.getDeliveryStatus(),
                s.getShippedAt(),
                s.getEstimatedDeliveryAt(),
                s.getDeliveredAt(),
                s.getNotes()
        );
    }

    public OrderDtos.RefundDto toRefundDto(Refund r, String orderNumber) {
        return new OrderDtos.RefundDto(
                r.getId(),
                orderNumber,
                r.getGatewayRefundId(),
                r.getAmount(),
                r.getCurrency(),
                r.getStatus(),
                r.getReason(),
                r.getProcessedAt(),
                r.getCreatedAt()
        );
    }

    public OrderDtos.ReturnDto toReturnDto(ReturnRequest r) {
        return new OrderDtos.ReturnDto(
                r.getId(),
                r.getOrder().getOrderNumber(),
                r.getReason(),
                r.getComments(),
                r.getStatus(),
                r.getAdminNotes(),
                r.getRequestedAt(),
                r.getResolvedAt()
        );
    }
}
