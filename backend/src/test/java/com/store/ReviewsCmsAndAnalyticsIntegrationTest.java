package com.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.config.AppProperties;
import com.store.customer.*;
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
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewsCmsAndAnalyticsIntegrationTest {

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
    private AppProperties appProperties;

    @MockitoBean
    private RazorpayGatewayClient razorpayGatewayClient;
    @MockitoBean
    private GcsObjectClient gcsObjectClient;

    private final AtomicInteger seq = new AtomicInteger(500);

    @BeforeEach
    void setup() {
        doNothing().when(gcsObjectClient).putObject(anyString(), any(), anyString(), anyString());
        when(gcsObjectClient.deleteObject(anyString())).thenReturn(true);
        when(razorpayGatewayClient.createRazorpayOrder(anyString(), anyLong(), anyString()))
                .thenAnswer(inv -> "order_rzp_ph5_" + seq.incrementAndGet());
    }

    @Test
    void verifiedReviewsWishlistCmsAnalyticsAndCsvExportWork() throws Exception {
        String adminToken = ensureUserAndLogin("admin.phase5@example.com", RoleName.ADMIN);
        String buyerToken = ensureUserAndLogin("buyer.phase5@example.com", RoleName.CUSTOMER);
        String nonBuyerToken = ensureUserAndLogin("other.phase5@example.com", RoleName.CUSTOMER);

        // 1. Create Category & Product
        MvcResult catRes = mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Leather Goods Phase 5\",\"isFeatured\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        long catId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        MvcResult prodRes = mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "name", "Minimalist Leather Wallet",
                                "sku", "WAL-PH5-001",
                                "regularPrice", 1800.00,
                                "initialStock", 20,
                                "published", true,
                                "isTrending", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long productId = objectMapper.readTree(prodRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        // 2. Non-buyer CANNOT submit a review
        mockMvc.perform(post("/api/v1/reviews/product/" + productId)
                        .header("Authorization", "Bearer " + nonBuyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rating", 5,
                                "title", "Fake review",
                                "comment", "Never bought this"
                        ))))
                .andExpect(status().isForbidden());

        // 3. Buyer completes verified prepaid purchase
        MvcResult checkoutRes = mockMvc.perform(post("/api/v1/checkout/create-order")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Buyer Five",
                                "phone", "9811122233",
                                "addressLine1", "55 Linking Road",
                                "city", "Mumbai",
                                "state", "Maharashtra",
                                "postalCode", "400050",
                                "buyNowItem", Map.of("productId", productId, "quantity", 1)
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode checkout = objectMapper.readTree(checkoutRes.getResponse().getContentAsString()).get("data");
        String orderNumber = checkout.get("orderNumber").asText();
        String rzpOrderId = checkout.get("razorpayOrderId").asText();
        String rzpPayId = "pay_ph5_001";
        String sig = RazorpaySignatureUtils.hmacSha256Hex(
                rzpOrderId + "|" + rzpPayId, appProperties.getRazorpay().getKeySecret());

        mockMvc.perform(post("/api/v1/payments/verify")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderNumber", orderNumber,
                                "razorpayOrderId", rzpOrderId,
                                "razorpayPaymentId", rzpPayId,
                                "razorpaySignature", sig
                        ))))
                .andExpect(status().isOk());

        // 4. Buyer submits verified review with image
        MockMultipartFile reviewJson = new MockMultipartFile(
                "review", "", "application/json",
                objectMapper.writeValueAsString(Map.of(
                        "rating", 5,
                        "title", "Supple full-grain leather",
                        "comment", "Stitching and finish are genuinely top tier."
                )).getBytes(StandardCharsets.UTF_8));
        MockMultipartFile reviewImg = new MockMultipartFile(
                "images", "wallet-photo.png", "image/png", createPngBytes());

        MvcResult revRes = mockMvc.perform(multipart("/api/v1/reviews/product/" + productId)
                        .file(reviewJson)
                        .file(reviewImg)
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.verifiedPurchase").value(true))
                .andExpect(jsonPath("$.data.imageUrls.length()").value(1))
                .andReturn();

        long reviewId = objectMapper.readTree(revRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        // Duplicate review for same purchase item rejected
        mockMvc.perform(post("/api/v1/reviews/product/" + productId)
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rating", 4,
                                "title", "Duplicate",
                                "comment", "Should fail"
                        ))))
                .andExpect(status().isConflict());

        // Report + Admin reply
        mockMvc.perform(post("/api/v1/reviews/" + reviewId + "/report")
                        .header("Authorization", "Bearer " + nonBuyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Checking moderation\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/admin/reviews/" + reviewId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"adminReply\":\"Thank you for your feedback!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.adminReply").value("Thank you for your feedback!"));

        // 5. Wishlist + Newsletter + Banner + Settings
        mockMvc.perform(post("/api/v1/account/wishlist/" + productId)
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/account/wishlist")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(post("/api/v1/newsletter/subscribe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"newsletter.ph5@example.com\"}"))
                .andExpect(status().isOk());

        MockMultipartFile bannerJson = new MockMultipartFile(
                "banner", "", "application/json",
                "{\"title\":\"Winter Collection\",\"placement\":\"HERO\",\"active\":true}".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile bannerImg = new MockMultipartFile(
                "image", "hero.png", "image/png", createPngBytes());

        mockMvc.perform(multipart("/api/v1/admin/cms/banners")
                        .file(bannerJson).file(bannerImg)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/cms/homepage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.banners.length()").value(1))
                .andExpect(jsonPath("$.data.settings['payment.mode']").value("PREPAID_ONLY"));

        // Settings must never expose secret credentials
        MvcResult settingsRes = mockMvc.perform(get("/api/v1/admin/settings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(settingsRes.getResponse().getContentAsString()).doesNotContain("unit_test_razorpay_secret_key");

        // 6. Analytics overview & CSV export
        mockMvc.perform(get("/api/v1/admin/analytics/overview?period=daily")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPaidOrders").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/v1/admin/reports/export?type=orders")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("report-orders.csv")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(orderNumber)));
    }

    private String ensureUserAndLogin(String email, RoleName roleName) throws Exception {
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            Role role = roleRepository.findByName(roleName).orElseThrow();
            User u = new User();
            u.setFirstName("Phase5");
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

    private byte[] createPngBytes() throws Exception {
        BufferedImage img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
