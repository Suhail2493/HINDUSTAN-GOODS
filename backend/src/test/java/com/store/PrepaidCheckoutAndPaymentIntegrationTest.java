package com.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.config.AppProperties;
import com.store.customer.*;
import com.store.inventory.Inventory;
import com.store.inventory.InventoryRepository;
import com.store.order.OrderRepository;
import com.store.order.OrderStatus;
import com.store.payment.PaymentRepository;
import com.store.payment.PaymentStatus;
import com.store.payment.RazorpayGatewayClient;
import com.store.payment.RazorpaySignatureUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PrepaidCheckoutAndPaymentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private InventoryRepository inventoryRepository;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private AppProperties appProperties;

    @MockitoBean
    private RazorpayGatewayClient razorpayGatewayClient;

    private final AtomicInteger orderSeq = new AtomicInteger(100);

    @BeforeEach
    void setupMocks() {
        when(razorpayGatewayClient.createRazorpayOrder(anyString(), anyLong(), anyString()))
                .thenAnswer(inv -> "order_rzp_test_" + orderSeq.incrementAndGet());
        when(razorpayGatewayClient.createRefund(anyString(), anyLong(), anyString()))
                .thenAnswer(inv -> "rfnd_test_" + orderSeq.incrementAndGet());
    }

    @Test
    void strictPrepaidCheckoutSignatureVerificationWebhookAndRefundLifecycle() throws Exception {
        String adminToken = ensureUserAndLogin("admin.phase4@example.com", RoleName.ADMIN);
        String custToken = ensureUserAndLogin("buyer.phase4@example.com", RoleName.CUSTOMER);

        // 1. Setup Category, Product (price ₹1000, stock 10), and Coupon (SAVE100 fixed ₹100)
        MvcResult catRes = mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Home Decor Phase 4\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long catId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        MvcResult prodRes = mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "name", "Ceramic Table Lamp",
                                "sku", "LAMP-PH4-001",
                                "regularPrice", 1000.00,
                                "initialStock", 10,
                                "published", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long productId = objectMapper.readTree(prodRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        mockMvc.perform(post("/api/v1/admin/coupons")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SAVE100",
                                "discountType", "FIXED",
                                "discountValue", 100.00,
                                "minOrderValue", 500.00,
                                "startsAt", Instant.now().minus(1, ChronoUnit.HOURS).toString(),
                                "expiresAt", Instant.now().plus(7, ChronoUnit.DAYS).toString()
                        ))))
                .andExpect(status().isCreated());

        // 2. Cart: reject quantity > stock, add 1 unit, apply coupon
        mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("productId", productId, "quantity", 99))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("productId", productId, "quantity", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentMode").value("PREPAID_ONLY"));

        mockMvc.perform(post("/api/v1/cart/coupon")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"couponCode\":\"SAVE100\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.couponDiscount").value(100.00))
                // 1000 - 100 = 900 (< 1499 free shipping threshold) + 99 flat shipping = 999
                .andExpect(jsonPath("$.data.totalPayable").value(999.00));

        // 3. COD MUST BE IMPOSSIBLE
        mockMvc.perform(post("/api/v1/checkout/create-order")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Buyer Test",
                                "phone", "9998887770",
                                "addressLine1", "10 Park Street",
                                "city", "Kolkata",
                                "state", "West Bengal",
                                "postalCode", "700016",
                                "paymentMethod", "COD"
                        ))))
                .andExpect(status().isBadRequest());

        // 4. Create Prepaid Order -> reserves 1 unit, total = 999.00 (99900 paise)
        MvcResult checkoutRes = mockMvc.perform(post("/api/v1/checkout/create-order")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Buyer Test",
                                "phone", "9998887770",
                                "addressLine1", "10 Park Street",
                                "city", "Kolkata",
                                "state", "West Bengal",
                                "postalCode", "700016"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amountPaise").value(99900))
                .andExpect(jsonPath("$.data.paymentMode").value("PREPAID_ONLY"))
                .andReturn();

        JsonNode checkoutData = objectMapper.readTree(checkoutRes.getResponse().getContentAsString()).get("data");
        String orderNumber = checkoutData.get("orderNumber").asText();
        String rzpOrderId1 = checkoutData.get("razorpayOrderId").asText();

        Inventory invAfterReserve = inventoryRepository.findByProductIdAndVariantIsNull(productId).orElseThrow();
        assertThat(invAfterReserve.getQuantityReserved()).isEqualTo(1);
        assertThat(invAfterReserve.getSellableQuantity()).isEqualTo(9);

        // Unpaid order CANNOT enter fulfillment
        mockMvc.perform(patch("/api/v1/admin/orders/" + orderNumber + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderStatus\":\"PROCESSING\"}"))
                .andExpect(status().isBadRequest());

        // 5. Tampered signature must NOT confirm order
        mockMvc.perform(post("/api/v1/payments/verify")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderNumber", orderNumber,
                                "razorpayOrderId", rzpOrderId1,
                                "razorpayPaymentId", "pay_forged_1",
                                "razorpaySignature", "tampered_sig"
                        ))))
                .andExpect(status().isBadRequest());
        assertThat(orderRepository.findByOrderNumber(orderNumber).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.PENDING_PAYMENT);

        // 6. Simulate failure + retry payment
        mockMvc.perform(post("/api/v1/payments/fail")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderNumber", orderNumber,
                                "razorpayOrderId", rzpOrderId1,
                                "failureCode", "BAD_REQUEST_ERROR",
                                "failureDescription", "UPI timeout"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentStatus").value("FAILED"));

        MvcResult retryRes = mockMvc.perform(post("/api/v1/checkout/orders/" + orderNumber + "/retry-payment")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andReturn();
        String rzpOrderId2 = objectMapper.readTree(retryRes.getResponse().getContentAsString())
                .get("data").get("razorpayOrderId").asText();
        assertThat(rzpOrderId2).isNotEqualTo(rzpOrderId1);

        // 7. Verify valid Razorpay signature -> confirms order & deducts stock
        String rzpPaymentId = "pay_valid_999";
        String validSignature = RazorpaySignatureUtils.hmacSha256Hex(
                rzpOrderId2 + "|" + rzpPaymentId,
                appProperties.getRazorpay().getKeySecret()
        );

        mockMvc.perform(post("/api/v1/payments/verify")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderNumber", orderNumber,
                                "razorpayOrderId", rzpOrderId2,
                                "razorpayPaymentId", rzpPaymentId,
                                "razorpaySignature", validSignature,
                                "methodDetail", "upi"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("PAID"));

        Inventory invAfterPaid = inventoryRepository.findByProductIdAndVariantIsNull(productId).orElseThrow();
        assertThat(invAfterPaid.getQuantityAvailable()).isEqualTo(9);
        assertThat(invAfterPaid.getQuantityReserved()).isEqualTo(0);

        // 8. Webhook idempotency & signature validation
        String webhookPayload = objectMapper.writeValueAsString(Map.of(
                "event", "payment.captured",
                "payload", Map.of("payment", Map.of("entity", Map.of(
                        "id", rzpPaymentId,
                        "order_id", rzpOrderId2,
                        "method", "upi"
                )))
        ));
        String webhookSig = RazorpaySignatureUtils.hmacSha256Hex(
                webhookPayload, appProperties.getRazorpay().getWebhookSecret());

        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("X-Razorpay-Signature", "invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("X-Razorpay-Signature", webhookSig)
                        .header("X-Razorpay-Event-Id", "evt_unique_1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk());

        // Duplicate webhook returns 200 idempotently
        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("X-Razorpay-Signature", webhookSig)
                        .header("X-Razorpay-Event-Id", "evt_unique_1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk());

        // 9. Admin shipment & refund
        mockMvc.perform(put("/api/v1/admin/orders/" + orderNumber + "/shipment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "courierName", "BlueDart",
                                "trackingNumber", "BD123456789",
                                "deliveryStatus", "IN_TRANSIT"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("SHIPPED"));

        mockMvc.perform(post("/api/v1/admin/orders/" + orderNumber + "/refund")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reason", "Customer requested goodwill partial refund",
                                "amount", 200.00
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROCESSED"));

        assertThat(orderRepository.findByOrderNumber(orderNumber).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
    }

    private String ensureUserAndLogin(String email, RoleName roleName) throws Exception {
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            Role role = roleRepository.findByName(roleName).orElseThrow();
            User u = new User();
            u.setFirstName("Phase4");
            u.setLastName("User");
            u.setEmail(email);
            u.setPasswordHash(passwordEncoder.encode("Password123!"));
            u.setEmailVerified(true);
            u.setEnabled(true);
            u.setRoles(Set.of(role));
            userRepository.save(u);
        }
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "Password123!"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }
}
