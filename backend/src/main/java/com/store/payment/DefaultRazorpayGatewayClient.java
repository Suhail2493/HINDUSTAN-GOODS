package com.store.payment;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import com.store.config.AppProperties;
import com.store.exception.PaymentException;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

@Component
public class DefaultRazorpayGatewayClient implements RazorpayGatewayClient {

    private final AppProperties appProperties;
    private volatile RazorpayClient client;

    public DefaultRazorpayGatewayClient(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    @Override
    public String createRazorpayOrder(String receiptOrderNumber, long amountPaise, String currency) {
        try {
            JSONObject options = new JSONObject();
            options.put("amount", amountPaise);
            options.put("currency", currency);
            options.put("receipt", receiptOrderNumber);
            options.put("payment_capture", 1);
            Order order = getClient().orders.create(options);
            return order.get("id");
        } catch (RazorpayException ex) {
            throw new PaymentException("Failed to create Razorpay prepaid order: " + ex.getMessage(), ex);
        }
    }

    @Override
    public String createRefund(String gatewayPaymentId, long amountPaise, String reason) {
        try {
            JSONObject options = new JSONObject();
            options.put("amount", amountPaise);
            if (reason != null && !reason.isBlank()) {
                options.put("notes", new JSONObject().put("reason", reason));
            }
            Refund refund = getClient().payments.refund(gatewayPaymentId, options);
            return refund.get("id");
        } catch (RazorpayException ex) {
            throw new PaymentException("Failed to initiate Razorpay refund: " + ex.getMessage(), ex);
        }
    }

    private RazorpayClient getClient() throws RazorpayException {
        if (client != null) {
            return client;
        }
        synchronized (this) {
            if (client != null) {
                return client;
            }
            if (!appProperties.getRazorpay().isConfigured()) {
                throw new PaymentException("Razorpay gateway credentials are not configured on the server");
            }
            client = new RazorpayClient(
                    appProperties.getRazorpay().getKeyId(),
                    appProperties.getRazorpay().getKeySecret()
            );
            return client;
        }
    }
}
