package com.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.config.AppProperties;
import com.store.contact.ContactMessageRepository;
import com.store.customer.*;
import com.store.inventory.InventoryRepository;
import com.store.order.OrderRepository;
import com.store.order.OrderStatus;
import com.store.payment.PaymentStatus;
import com.store.payment.RazorpayGatewayClient;
import com.store.payment.RazorpaySignatureUtils;
import com.store.storage.GcsObjectClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompleteEcommerceAuditIntegrationTest {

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
    private ContactMessageRepository contactRepository;
    @Autowired
    private AppProperties appProperties;

    @MockitoBean
    private RazorpayGatewayClient razorpayGatewayClient;
    @MockitoBean
    private GcsObjectClient gcsObjectClient;

    private final AtomicInteger seq = new AtomicInteger(900);

    @BeforeEach
    void setup() {
        doNothing().when(gcsObjectClient).putObject(anyString(), any(), anyString(), anyString());
        when(gcsObjectClient.deleteObject(anyString())).thenReturn(true);
        when(razorpayGatewayClient.createRazorpayOrder(anyString(), anyLong(), anyString()))
                .thenAnswer(inv -> "order_rzp_audit_" + seq.incrementAndGet());
        when(razorpayGatewayClient.createRefund(anyString(), anyLong(), anyString()))
                .thenAnswer(inv -> "rfnd_audit_" + seq.incrementAndGet());
    }

    @Test
    void auditAuthCartProductsCheckoutPaymentContactAndAdminDashboard() throws Exception {
        // --- 1. AUTHENTICATION & SECURITY ---
        String email = "audit.user@example.com";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "firstName", "Audit",
                                "lastName", "User",
                                "email", email,
                                "phone", "+919811122233",
                                "password", "AuditPass123!"
                        ))))
                .andExpect(status().isCreated());

        // Duplicate account prevention
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "firstName", "Audit",
                                "lastName", "User",
                                "email", email,
                                "password", "AuditPass123!"
                        ))))
                .andExpect(status().isConflict());

        // Wrong password handling
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "WrongPassword!"
                        ))))
                .andExpect(status().isUnauthorized());

        // Protected route unauthenticated
        mockMvc.perform(get("/api/v1/account/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/analytics/overview")).andExpect(status().isUnauthorized());

        // Valid login & profile update persistence
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "AuditPass123!"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginData = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("data");
        String custToken = loginData.get("accessToken").asText();
        String custRefresh = loginData.get("refreshToken").asText();

        mockMvc.perform(put("/api/v1/account/profile")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "firstName", "AuditUpdated",
                                "lastName", "Tester",
                                "phone", "+919822233344"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("AuditUpdated"));

        mockMvc.perform(get("/api/v1/account/profile")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("AuditUpdated"))
                .andExpect(jsonPath("$.data.lastName").value("Tester"));

        // Customer blocked from admin routes
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isForbidden());

        // --- 2. PRODUCT MANAGEMENT, MULTI-IMAGE UPLOAD & OUT-OF-STOCK ---
        String adminToken = ensureUserAndLogin("audit.admin@example.com", RoleName.SUPER_ADMIN);
        MvcResult catRes = mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Audit Electronics\",\"isFeatured\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        long catId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        MvcResult p1Res = mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "name", "Audit Wireless Speaker",
                                "sku", "AUD-SPK-1",
                                "brand", "Hindustan Sound",
                                "regularPrice", 2500.00,
                                "discountedPrice", 1999.00,
                                "initialStock", 5,
                                "published", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long p1Id = objectMapper.readTree(p1Res.getResponse().getContentAsString()).get("data").get("id").asLong();

        // Out-of-stock product
        MvcResult p2Res = mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "name", "Audit Sold Out Item",
                                "sku", "AUD-OOS-2",
                                "regularPrice", 900.00,
                                "initialStock", 0,
                                "published", true
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.inStock").value(false))
                .andReturn();
        long p2Id = objectMapper.readTree(p2Res.getResponse().getContentAsString()).get("data").get("id").asLong();

        // Simultaneous batch multi-image upload (3 images)
        byte[] png = createPngBytes(120, 120);
        MockMultipartFile img1 = new MockMultipartFile("files", "p1.png", "image/png", png);
        MockMultipartFile img2 = new MockMultipartFile("files", "p2.png", "image/png", png);
        MockMultipartFile img3 = new MockMultipartFile("files", "p3.png", "image/png", png);
        mockMvc.perform(multipart("/api/v1/admin/products/" + p1Id + "/media/batch")
                        .file(img1).file(img2).file(img3)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(3));

        // Search, pagination & sorting
        mockMvc.perform(get("/api/v1/products")
                        .param("q", "Audit")
                        .param("inStock", "true")
                        .param("sort", "price_asc")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].sku").value("AUD-SPK-1"));

        // --- 3. CART EDGE CASES & PERSISTENCE ---
        // Out-of-stock item cannot be added
        mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("productId", p2Id, "quantity", 1))))
                .andExpect(status().isBadRequest());

        // Guest cart add & merge on login
        String guestToken = "gst_audit_guest_1";
        mockMvc.perform(post("/api/v1/cart/items")
                        .header("X-Guest-Token", guestToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("productId", p1Id, "quantity", 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2));

        mockMvc.perform(post("/api/v1/cart/merge")
                        .header("Authorization", "Bearer " + custToken)
                        .header("X-Guest-Token", guestToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2))
                // 2 * 1999 = 3998 >= 1499 free shipping threshold
                .andExpect(jsonPath("$.data.totalPayable").value(3998.00));

        // Logout revokes refresh token; re-login preserves persisted user cart
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", custRefresh))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", custRefresh))))
                .andExpect(status().isUnauthorized());

        MvcResult reloginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "AuditPass123!"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        custToken = objectMapper.readTree(reloginRes.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();

        mockMvc.perform(get("/api/v1/cart")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2));

        // --- 4 & 5. CHECKOUT EDGE CASES & WEBHOOK CONFIRMATION ---
        // Incomplete address rejected
        mockMvc.perform(post("/api/v1/checkout/create-order")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("fullName", "Only Name"))))
                .andExpect(status().isBadRequest());

        // Create valid prepaid order for 2 units (stock 5 -> reserved 2, sellable 3)
        MvcResult ordRes = mockMvc.perform(post("/api/v1/checkout/create-order")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Audit Tester",
                                "phone", "9822233344",
                                "addressLine1", "100 MG Road",
                                "city", "Bengaluru",
                                "state", "Karnataka",
                                "postalCode", "560001"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode ordJson = objectMapper.readTree(ordRes.getResponse().getContentAsString()).get("data");
        String orderNumber = ordJson.get("orderNumber").asText();
        String rzpOrderId = ordJson.get("razorpayOrderId").asText();

        // Confirm via signed webhook (even without /payments/verify)
        String webhookPayload = objectMapper.writeValueAsString(Map.of(
                "event", "payment.captured",
                "payload", Map.of("payment", Map.of("entity", Map.of(
                        "id", "pay_webhook_audit_1",
                        "order_id", rzpOrderId,
                        "method", "card"
                )))
        ));
        String webhookSig = RazorpaySignatureUtils.hmacSha256Hex(
                webhookPayload, appProperties.getRazorpay().getWebhookSecret());

        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("X-Razorpay-Signature", webhookSig)
                        .header("X-Razorpay-Event-Id", "evt_audit_1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk());

        // Duplicate webhook ignored (no double stock deduction)
        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("X-Razorpay-Signature", webhookSig)
                        .header("X-Razorpay-Event-Id", "evt_audit_1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk());

        assertThat(orderRepository.findByOrderNumber(orderNumber).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.CONFIRMED);
        assertThat(orderRepository.findByOrderNumber(orderNumber).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.PAID);
        assertThat(inventoryRepository.findByProductIdAndVariantIsNull(p1Id).orElseThrow().getQuantityAvailable())
                .isEqualTo(3);

        // Cart is now empty -> empty cart checkout rejected
        mockMvc.perform(post("/api/v1/checkout/create-order")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Audit Tester",
                                "phone", "9822233344",
                                "addressLine1", "100 MG Road",
                                "city", "Bengaluru",
                                "state", "Karnataka",
                                "postalCode", "560001"
                        ))))
                .andExpect(status().isBadRequest());

        // --- 6. CONTACT SECTION VALIDATION, SPAM TRAP & PERSISTENCE ---
        // Empty / invalid submission rejected
        mockMvc.perform(post("/api/v1/contact")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "",
                                "email", "bad-email",
                                "phone", "123",
                                "subject", "Hi",
                                "message", "short"
                        ))))
                .andExpect(status().isBadRequest());

        // Honeypot spam trapped
        mockMvc.perform(post("/api/v1/contact")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Bot User",
                                "email", "bot@example.com",
                                "phone", "9876543210",
                                "subject", "Buy cheap links",
                                "message", "Visit my spam website for discounts today.",
                                "website", "https://spam.example.com"
                        ))))
                .andExpect(status().isBadRequest());

        // Valid contact submission persisted & visible to admin
        mockMvc.perform(post("/api/v1/contact")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Kamraan Customer",
                                "email", "kamraan.customer@example.com",
                                "phone", "+91 98765 43210",
                                "subject", "Order inquiry",
                                "message", "Please share dispatch timeline for my recent Bengaluru order."
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("NEW"));

        assertThat(contactRepository.count()).isGreaterThanOrEqualTo(1);

        mockMvc.perform(get("/api/v1/admin/contact-messages")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/contact-messages")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].email").value("kamraan.customer@example.com"));

        // --- 7. ADMIN DASHBOARD & ORDER / INVENTORY / CUSTOMER MANAGEMENT ---
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalOrders").isNumber())
                .andExpect(jsonPath("$.data.totalPaidOrders").isNumber())
                .andExpect(jsonPath("$.data.totalRevenue").isNumber())
                .andExpect(jsonPath("$.data.totalProducts").isNumber())
                .andExpect(jsonPath("$.data.totalCustomers").isNumber());

        // Admin updates order status to PROCESSING, then cancels with restock
        mockMvc.perform(patch("/api/v1/admin/orders/" + orderNumber + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderStatus\":\"PROCESSING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("PROCESSING"));

        mockMvc.perform(patch("/api/v1/admin/orders/" + orderNumber + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderStatus\":\"CANCELLED\",\"notes\":\"Customer requested cancel\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("CANCELLED"));

        // Stock restocked back to 5 after cancellation
        assertThat(inventoryRepository.findByProductIdAndVariantIsNull(p1Id).orElseThrow().getQuantityAvailable())
                .isEqualTo(5);

        // Customer search, disable/enable, and login lockout check
        MvcResult custListRes = mockMvc.perform(get("/api/v1/admin/customers")
                        .param("q", "audit.user")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andReturn();
        long auditCustomerId = objectMapper.readTree(custListRes.getResponse().getContentAsString())
                .get("data").get("items").get(0).get("id").asLong();

        mockMvc.perform(patch("/api/v1/admin/customers/" + auditCustomerId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "AuditPass123!"
                        ))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/v1/admin/customers/" + auditCustomerId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));

        // Inventory search & adjustment
        MvcResult invListRes = mockMvc.perform(get("/api/v1/admin/inventory")
                        .param("q", "AUD-SPK-1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andReturn();
        long invId = objectMapper.readTree(invListRes.getResponse().getContentAsString())
                .get("data").get("items").get(0).get("id").asLong();

        mockMvc.perform(patch("/api/v1/admin/inventory/" + invId + "/adjust")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "quantityDelta", 5,
                                "notes", "Audit restock"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellableQuantity").value(10));

        // Admin CSV report exports
        for (String reportType : new String[]{"sales", "orders", "payments", "products", "customers", "inventory"}) {
            MvcResult csvRes = mockMvc.perform(get("/api/v1/admin/reports/export")
                            .param("type", reportType)
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn();
            assertThat(csvRes.getResponse().getContentAsString()).isNotBlank();
        }

        // Admin audit logs & product archive
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.items.length()").isNotEmpty());

        mockMvc.perform(delete("/api/v1/admin/products/" + p2Id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    private String ensureUserAndLogin(String email, RoleName roleName) throws Exception {
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            Role role = roleRepository.findByName(roleName).orElseThrow();
            User u = new User();
            u.setFirstName("Admin");
            u.setLastName("Audit");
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
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data").get("accessToken").asText();
    }

    private byte[] createPngBytes(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
