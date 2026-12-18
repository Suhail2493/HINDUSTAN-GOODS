package com.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.storage.GoogleCloudStorageClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("preview")
class PreviewModeAndMediaFallbackIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private final List<Path> createdLocalFiles = new ArrayList<>();

    @AfterEach
    void cleanupLocalFiles() throws Exception {
        for (Path p : createdLocalFiles) {
            Files.deleteIfExists(p);
        }
        createdLocalFiles.clear();
    }

    @Test
    void previewDummyGoodsOrdersAdminLoginAndLocalMediaUploadsAllWorkEndToEnd() throws Exception {
        // 1. Storefront Homepage & Dummy Goods
        mockMvc.perform(get("/api/v1/cms/homepage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.settings['store.name']").value("Hindustan Goods"))
                .andExpect(jsonPath("$.data.featuredCategories.length()").value(4));

        MvcResult productsRes = mockMvc.perform(get("/api/v1/products").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(8))
                .andReturn();
        JsonNode products = objectMapper.readTree(productsRes.getResponse().getContentAsString())
                .get("data").get("items");
        long firstProductId = products.get(0).get("id").asLong();
        assertThat(products.get(0).get("primaryImageUrl").asText()).startsWith("/images/products/");

        // 2. Demo Customer Login & Sample Orders / Details / Tracking
        String customerToken = login("customer@hindustangoods.com", "Customer123!");
        mockMvc.perform(get("/api/v1/account/orders")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(3));

        mockMvc.perform(get("/api/v1/account/orders/HG-2026-1001")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("SHIPPED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.data.couponCode").value("WELCOME10"))
                .andExpect(jsonPath("$.data.shipment.courierName").value("BlueDart Express"))
                .andExpect(jsonPath("$.data.shipment.trackingNumber").value("BD98451230IN"))
                .andExpect(jsonPath("$.data.items.length()").value(2));

        // 3. Admin Login & Admin Orders
        String adminToken = login("admin@hindustangoods.com", "AdminPreview123!");
        mockMvc.perform(get("/api/v1/admin/orders")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(3));

        // 4. Banner Upload using real Local Media Fallback (no GCS credentials)
        byte[] jpgBytes = createJpgBytes(160, 120);
        MockMultipartFile bannerJson = new MockMultipartFile(
                "banner", "", "application/json",
                objectMapper.writeValueAsString(Map.of(
                        "title", "Hindustan Goods Festival",
                        "subtitle", "Handcrafted Picks",
                        "placement", "PROMO",
                        "ctaUrl", "/products",
                        "active", true
                )).getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile bannerImg = new MockMultipartFile("image", "promo-banner.jpg", "image/jpeg", jpgBytes);

        MvcResult bannerRes = mockMvc.perform(multipart("/api/v1/admin/cms/banners")
                        .file(bannerJson)
                        .file(bannerImg)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Hindustan Goods Festival"))
                .andReturn();

        String bannerImageUrl = objectMapper.readTree(bannerRes.getResponse().getContentAsString())
                .get("data").get("imageUrl").asText();
        assertThat(bannerImageUrl).contains("/api/v1/media/local/banners/");
        String bannerPath = URI.create(bannerImageUrl).getPath();
        trackCreatedFileFromPath(bannerPath);

        // Fetch uploaded banner image via public LocalMediaController
        mockMvc.perform(get(bannerPath))
                .andExpect(status().isOk());

        // Homepage now exposes the published banner
        mockMvc.perform(get("/api/v1/cms/homepage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.banners[0].title").value("Hindustan Goods Festival"));

        // 4b. Video Banner Upload (VIDEO placement) via Local Media Fallback
        MockMultipartFile videoJson = new MockMultipartFile(
                "banner", "", "application/json",
                objectMapper.writeValueAsString(Map.of(
                        "title", "Craftsmanship Showcase",
                        "subtitle", "Watch in motion",
                        "placement", "VIDEO",
                        "ctaUrl", "/products",
                        "active", true
                )).getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile videoFile = new MockMultipartFile(
                "image", "showcase.mp4", "video/mp4", createMp4HeaderBytes());

        MvcResult videoRes = mockMvc.perform(multipart("/api/v1/admin/cms/banners")
                        .file(videoJson)
                        .file(videoFile)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.placement").value("VIDEO"))
                .andReturn();

        String videoUrl = objectMapper.readTree(videoRes.getResponse().getContentAsString())
                .get("data").get("imageUrl").asText();
        assertThat(videoUrl).endsWith(".mp4");
        String videoPath = URI.create(videoUrl).getPath();
        trackCreatedFileFromPath(videoPath);

        mockMvc.perform(get(videoPath))
                .andExpect(status().isOk());

        // 5. Product Image Upload via Local Media Fallback
        byte[] pngBytes = createPngBytes(120, 120);
        MockMultipartFile prodImg = new MockMultipartFile("file", "product-extra.png", "image/png", pngBytes);
        MvcResult prodMediaRes = mockMvc.perform(multipart("/api/v1/admin/products/" + firstProductId + "/media")
                        .file(prodImg)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.storageProvider").value("LOCAL"))
                .andReturn();

        String prodMediaUrl = objectMapper.readTree(prodMediaRes.getResponse().getContentAsString())
                .get("data").get("publicUrl").asText();
        String prodMediaPath = URI.create(prodMediaUrl).getPath();
        trackCreatedFileFromPath(prodMediaPath);

        mockMvc.perform(get(prodMediaPath))
                .andExpect(status().isOk());

        // 6. Store Logo Upload via Local Media Fallback
        MockMultipartFile logoImg = new MockMultipartFile("file", "store-logo.png", "image/png", pngBytes);
        MvcResult logoRes = mockMvc.perform(multipart("/api/v1/admin/settings/logo")
                        .file(logoImg)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        String logoUrl = objectMapper.readTree(logoRes.getResponse().getContentAsString())
                .get("data").get("logoUrl").asText();
        String logoPath = URI.create(logoUrl).getPath();
        trackCreatedFileFromPath(logoPath);

        mockMvc.perform(get(logoPath))
                .andExpect(status().isOk());
    }

    private void trackCreatedFileFromPath(String urlPath) {
        String prefix = "/api/v1/media/local/";
        int idx = urlPath.indexOf(prefix);
        if (idx >= 0) {
            String key = urlPath.substring(idx + prefix.length());
            createdLocalFiles.add(GoogleCloudStorageClient.resolveSafeLocalPath(key));
        }
    }

    private String login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data").get("accessToken").asText();
    }

    private byte[] createJpgBytes(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", out);
        return out.toByteArray();
    }

    private byte[] createPngBytes(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private byte[] createMp4HeaderBytes() {
        byte[] bytes = new byte[32];
        bytes[4] = 'f';
        bytes[5] = 't';
        bytes[6] = 'y';
        bytes[7] = 'p';
        bytes[8] = 'i';
        bytes[9] = 's';
        bytes[10] = 'o';
        bytes[11] = 'm';
        return bytes;
    }
}
