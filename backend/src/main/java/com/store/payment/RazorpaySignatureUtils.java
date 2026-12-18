package com.store.payment;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

public final class RazorpaySignatureUtils {

    private RazorpaySignatureUtils() {
    }

    public static boolean verifyPaymentSignature(String razorpayOrderId,
                                                 String razorpayPaymentId,
                                                 String providedSignature,
                                                 String keySecret) {
        if (razorpayOrderId == null || razorpayPaymentId == null
                || providedSignature == null || keySecret == null || keySecret.isBlank()) {
            return false;
        }
        String payload = razorpayOrderId + "|" + razorpayPaymentId;
        String expected = hmacSha256Hex(payload, keySecret);
        return constantTimeEquals(expected, providedSignature);
    }

    public static boolean verifyWebhookSignature(String rawBody, String providedSignature, String webhookSecret) {
        if (rawBody == null || providedSignature == null
                || webhookSecret == null || webhookSecret.isBlank()) {
            return false;
        }
        String expected = hmacSha256Hex(rawBody, webhookSecret);
        return constantTimeEquals(expected, providedSignature);
    }

    public static String hmacSha256Hex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (Exception e) {
            throw new IllegalStateException("Failed computing HMAC-SHA256", e);
        }
    }

    public static String sha256Hex(String payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
