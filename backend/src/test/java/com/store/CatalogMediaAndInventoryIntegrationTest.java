package com.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.customer.Role;
import com.store.customer.RoleName;
import com.store.customer.RoleRepository;
import com.store.customer.User;
import com.store.customer.UserRepository;
import com.store.product.ProductMediaRepository;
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
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CatalogMediaAndInventoryIntegrationTest {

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
    private ProductMediaRepository productMediaRepository;

    @MockitoBean
    private GcsObjectClient gcsObjectClient;

    @BeforeEach
    void setUpMocks() throws Exception {
        doNothing().when(gcsObjectClient).putObject(anyString(), any(), anyString(), anyString());
        when(gcsObjectClient.deleteObject(anyString())).thenReturn(true);
        when(gcsObjectClient.createSignedUploadUrl(anyString(), anyString(), anyInt()))
                .thenReturn(URI.create("https://storage.googleapis.com/signed-upload").toURL());
    }

    @Test
    void multiMediaUploadReorderPrimaryReplaceDeleteAndCatalogSearchWork() throws Exception {
        String invToken = ensureUserAndLogin("inv.phase3@example.com", RoleName.INVENTORY_MANAGER);
        String custToken = ensureUserAndLogin("cust.phase3@example.com", RoleName.CUSTOMER);

        // 1. Create Category
        MvcResult catRes = mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Audio Gear",
                                "isFeatured", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long catId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        // 2. Create Product with Variant
        MvcResult prodRes = mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "name", "Studio Reference Headphones",
                                "sku", "AUD-HEAD-001",
                                "brand", "SennPro",
                                "shortDescription", "Closed-back studio headphones",
                                "regularPrice", 4999.00,
                                "discountedPrice", 3999.00,
                                "published", true,
                                "isBestseller", true,
                                "variants", List.of(Map.of(
                                        "sku", "AUD-HEAD-001-BLK",
                                        "variantName", "Matte Black",
                                        "color", "Black",
                                        "initialStock", 25,
                                        "lowStockThreshold", 5
                                ))
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.discountPercentage").value(20))
                .andReturn();

        JsonNode prodData = objectMapper.readTree(prodRes.getResponse().getContentAsString()).get("data");
        long productId = prodData.get("id").asLong();
        long variantId = prodData.get("variants").get(0).get("id").asLong();

        // 3. Reject spoofed file (exe/text disguised as .jpg)
        MockMultipartFile spoofed = new MockMultipartFile(
                "file", "malware.jpg", "image/jpeg", "not-a-real-jpeg-file-bytes".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/admin/products/" + productId + "/media")
                        .file(spoofed)
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isBadRequest());

        // Customer must be forbidden from uploading product media
        MockMultipartFile realPng = new MockMultipartFile(
                "file", "front.png", "image/png", createPngBytes(120, 120));
        mockMvc.perform(multipart("/api/v1/admin/products/" + productId + "/media")
                        .file(realPng)
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isForbidden());

        // 4. Batch upload 3 files (2 images + 1 MP4 video)
        byte[] pngBytes = createPngBytes(160, 160);
        byte[] jpgBytes = createJpgBytes(160, 160);
        byte[] mp4Bytes = createMp4HeaderBytes();

        MockMultipartFile f1 = new MockMultipartFile("files", "angle1.png", "image/png", pngBytes);
        MockMultipartFile f2 = new MockMultipartFile("files", "angle2.jpg", "image/jpeg", jpgBytes);
        MockMultipartFile f3 = new MockMultipartFile("files", "demo.mp4", "video/mp4", mp4Bytes);

        MvcResult batchRes = mockMvc.perform(multipart("/api/v1/admin/products/" + productId + "/media/batch")
                        .file(f1).file(f2).file(f3)
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andReturn();

        JsonNode mediaArr = objectMapper.readTree(batchRes.getResponse().getContentAsString()).get("data");
        long m1 = mediaArr.get(0).get("id").asLong();
        long m2 = mediaArr.get(1).get("id").asLong();
        long m3 = mediaArr.get(2).get("id").asLong();
        assertThat(mediaArr.get(0).get("isPrimary").asBoolean()).isTrue();
        assertThat(mediaArr.get(0).get("thumbnailUrl").asText()).contains("products/thumbs/");
        assertThat(mediaArr.get(2).get("mediaType").asText()).isEqualTo("VIDEO");

        // 5. Reorder media (m3, m2, m1) and verify persistence
        mockMvc.perform(put("/api/v1/admin/products/" + productId + "/media/reorder")
                        .header("Authorization", "Bearer " + invToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("mediaIds", List.of(m3, m2, m1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(m3))
                .andExpect(jsonPath("$.data[1].id").value(m2))
                .andExpect(jsonPath("$.data[2].id").value(m1));

        // 6. Set m2 as primary and verify unique primary invariant
        mockMvc.perform(patch("/api/v1/admin/products/" + productId + "/media/" + m2 + "/primary")
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isPrimary").value(true));

        long primaryCount = productMediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId)
                .stream().filter(m -> m.isPrimary()).count();
        assertThat(primaryCount).isEqualTo(1);

        // Link m2 to variant
        mockMvc.perform(patch("/api/v1/admin/products/" + productId + "/media/" + m2 + "/variant")
                        .param("variantId", String.valueOf(variantId))
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.variantId").value(variantId));

        // 7. Delete primary image m2 -> auto-promotes remaining image m1
        mockMvc.perform(delete("/api/v1/admin/products/" + productId + "/media/" + m2)
                        .header("Authorization", "Bearer " + invToken))
                .andExpect(status().isOk());

        assertThat(productMediaRepository.findById(m1).orElseThrow().isPrimary()).isTrue();
        verify(gcsObjectClient, atLeastOnce()).deleteObject(anyString());

        // 8. Public search & autocomplete
        mockMvc.perform(get("/api/v1/products")
                        .param("q", "SennPro")
                        .param("category", "audio-gear")
                        .param("inStock", "true")
                        .param("sort", "price_asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].sku").value("AUD-HEAD-001"));

        mockMvc.perform(get("/api/v1/products/suggestions")
                        .param("q", "Studio"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.products.length()").value(1));

        mockMvc.perform(get("/api/v1/products/studio-reference-headphones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.media.length()").value(2))
                .andExpect(jsonPath("$.data.stockQuantity").value(25));
    }

    private String ensureUserAndLogin(String email, RoleName roleName) throws Exception {
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            Role role = roleRepository.findByName(roleName).orElseThrow();
            User u = new User();
            u.setFirstName("Phase3");
            u.setLastName("Tester");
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

    private byte[] createPngBytes(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private byte[] createJpgBytes(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", out);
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
