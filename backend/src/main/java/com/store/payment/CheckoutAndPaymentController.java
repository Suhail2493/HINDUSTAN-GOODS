package com.store.payment;

import com.store.common.ApiResponse;
import com.store.config.RateLimitService;
import com.store.order.OrderDtos;
import com.store.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
public class CheckoutAndPaymentController {

    private final CheckoutAndPaymentService checkoutService;
    private final RateLimitService rateLimitService;

    public CheckoutAndPaymentController(CheckoutAndPaymentService checkoutService,
                                        RateLimitService rateLimitService) {
        this.checkoutService = checkoutService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/api/v1/checkout/create-order")
    public ResponseEntity<ApiResponse<CheckoutDtos.CheckoutOrderResponse>> createOrder(
            @Valid @RequestBody CheckoutDtos.CreateCheckoutOrderRequest request,
            HttpServletRequest httpRequest) {
        Long userId = SecurityUtils.requireCurrentUserId();
        rateLimitService.checkLimit("checkout:create:" + userId, 15, Duration.ofMinutes(1));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Prepaid order initiated",
                        checkoutService.createPrepaidOrder(userId, request)));
    }

    @PostMapping("/api/v1/checkout/orders/{orderNumber}/retry-payment")
    public ResponseEntity<ApiResponse<CheckoutDtos.CheckoutOrderResponse>> retryPayment(
            @PathVariable String orderNumber) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok("Payment retry initiated",
                checkoutService.retryPayment(userId, orderNumber)));
    }

    @PostMapping("/api/v1/payments/verify")
    public ResponseEntity<ApiResponse<OrderDtos.OrderDetailDto>> verifyPayment(
            @Valid @RequestBody CheckoutDtos.VerifyPaymentRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok("Payment verified and order confirmed",
                checkoutService.verifyAndConfirmPayment(userId, request)));
    }

    @PostMapping("/api/v1/payments/fail")
    public ResponseEntity<ApiResponse<OrderDtos.OrderDetailDto>> failPayment(
            @Valid @RequestBody CheckoutDtos.FailPaymentRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok("Payment failure recorded",
                checkoutService.markPaymentFailed(userId, request)));
    }

    @PostMapping("/api/v1/payments/webhook")
    public ResponseEntity<ApiResponse<Void>> webhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
        checkoutService.handleWebhook(rawPayload, signature, eventId);
        return ResponseEntity.ok(ApiResponse.okMessage("Webhook processed"));
    }
}
