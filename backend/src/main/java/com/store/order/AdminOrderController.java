package com.store.order;

import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import com.store.payment.PaymentStatus;
import com.store.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/orders")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER', 'CUSTOMER_SUPPORT')")
    public ResponseEntity<ApiResponse<PagedResponse<OrderDtos.OrderSummaryDto>>> listOrders(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) OrderStatus orderStatus,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) Instant fromDate,
            @RequestParam(required = false) Instant toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(
                orderService.listAdminOrders(q, orderStatus, paymentStatus, fromDate, toDate, page, size)));
    }

    @GetMapping("/orders/{orderNumber}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER', 'CUSTOMER_SUPPORT')")
    public ResponseEntity<ApiResponse<OrderDtos.OrderDetailDto>> getOrder(@PathVariable String orderNumber) {
        return ResponseEntity.ok(ApiResponse.ok(orderService.getAdminOrder(orderNumber)));
    }

    @PatchMapping("/orders/{orderNumber}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<OrderDtos.OrderDetailDto>> updateStatus(
            @PathVariable String orderNumber,
            @Valid @RequestBody OrderDtos.UpdateOrderStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Order status updated",
                orderService.updateOrderStatus(orderNumber, request)));
    }

    @PutMapping("/orders/{orderNumber}/shipment")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<OrderDtos.OrderDetailDto>> updateShipment(
            @PathVariable String orderNumber,
            @Valid @RequestBody OrderDtos.UpdateShipmentRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Shipment details updated",
                orderService.updateShipment(orderNumber, request)));
    }

    @PostMapping("/orders/{orderNumber}/refund")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<OrderDtos.RefundDto>> initiateRefund(
            @PathVariable String orderNumber,
            @Valid @RequestBody OrderDtos.InitiateRefundRequest request) {
        Long adminId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok("Refund initiated",
                orderService.initiateRefund(orderNumber, request, adminId)));
    }

    @GetMapping("/returns")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER', 'CUSTOMER_SUPPORT')")
    public ResponseEntity<ApiResponse<PagedResponse<OrderDtos.ReturnDto>>> listReturns(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(orderService.listAdminReturns(page, size)));
    }

    @PatchMapping("/returns/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<OrderDtos.ReturnDto>> resolveReturn(
            @PathVariable Long id,
            @Valid @RequestBody OrderDtos.ResolveReturnRequest request) {
        Long adminId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok("Return request resolved",
                orderService.resolveReturn(id, request, adminId)));
    }
}
