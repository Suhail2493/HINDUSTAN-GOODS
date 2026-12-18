package com.store.order;

import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import com.store.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/account")
public class CustomerOrderController {

    private final OrderService orderService;

    public CustomerOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/orders")
    public ResponseEntity<ApiResponse<PagedResponse<OrderDtos.OrderSummaryDto>>> listOrders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(orderService.listMyOrders(userId, page, size)));
    }

    @GetMapping("/orders/{orderNumber}")
    public ResponseEntity<ApiResponse<OrderDtos.OrderDetailDto>> getOrder(@PathVariable String orderNumber) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(orderService.getMyOrder(userId, orderNumber)));
    }

    @PostMapping("/orders/{orderNumber}/cancel")
    public ResponseEntity<ApiResponse<OrderDtos.OrderDetailDto>> cancelOrder(
            @PathVariable String orderNumber,
            @RequestBody(required = false) OrderDtos.CancelOrderRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        String reason = request != null ? request.reason() : "Cancelled by customer";
        return ResponseEntity.ok(ApiResponse.ok("Order cancelled",
                orderService.cancelMyOrder(userId, orderNumber, reason)));
    }

    @PostMapping("/orders/{orderNumber}/returns")
    public ResponseEntity<ApiResponse<OrderDtos.ReturnDto>> requestReturn(
            @PathVariable String orderNumber,
            @Valid @RequestBody OrderDtos.CreateReturnRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Return request submitted",
                        orderService.requestReturn(userId, orderNumber, request)));
    }

    @GetMapping("/returns")
    public ResponseEntity<ApiResponse<List<OrderDtos.ReturnDto>>> listReturns() {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(orderService.listMyReturns(userId)));
    }

    @GetMapping("/refunds")
    public ResponseEntity<ApiResponse<List<OrderDtos.RefundDto>>> listRefunds() {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(orderService.listMyRefunds(userId)));
    }
}
