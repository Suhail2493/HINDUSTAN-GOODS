package com.store.payment;

public interface RazorpayGatewayClient {

    String createRazorpayOrder(String receiptOrderNumber, long amountPaise, String currency);

    String createRefund(String gatewayPaymentId, long amountPaise, String reason);
}
