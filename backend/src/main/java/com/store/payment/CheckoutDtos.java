package com.store.payment;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public final class CheckoutDtos {

    private CheckoutDtos() {
    }

    public record BuyNowItem(
            long productId,
            Long variantId,
            @Min(1) int quantity
    ) {}

    public record CreateCheckoutOrderRequest(
            Long addressId,
            @Size(max = 160) String fullName,
            @Size(max = 30) String phone,
            @Size(max = 255) String addressLine1,
            @Size(max = 255) String addressLine2,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Size(max = 20) String postalCode,
            @Size(max = 80) String country,
            String couponCode,
            @Size(max = 500) String customerNotes,
            BuyNowItem buyNowItem,
            // Explicitly checked to reject any non-prepaid value (e.g. COD)
            String paymentMethod
    ) {}

    public record CheckoutOrderResponse(
            String orderNumber,
            String razorpayOrderId,
            String razorpayKeyId,
            long amountPaise,
            BigDecimal totalAmount,
            String currency,
            String customerName,
            String customerEmail,
            String customerPhone,
            String paymentMode
    ) {}

    public record VerifyPaymentRequest(
            @NotBlank String orderNumber,
            @NotBlank String razorpayOrderId,
            @NotBlank String razorpayPaymentId,
            @NotBlank String razorpaySignature,
            String methodDetail
    ) {}

    public record FailPaymentRequest(
            @NotBlank String orderNumber,
            @NotBlank String razorpayOrderId,
            String failureCode,
            String failureDescription
    ) {}
}
