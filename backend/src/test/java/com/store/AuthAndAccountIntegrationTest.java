package com.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.auth.EmailVerificationTokenRepository;
import com.store.auth.PasswordResetTokenRepository;
import com.store.customer.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndAccountIntegrationTest {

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
    private EmailVerificationTokenRepository emailVerificationTokenRepository;
    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Test
    void fullCustomerAuthRefreshAddressAndResetFlow() throws Exception {
        String email = "alice.phase2@example.com";
        // 1. Register
        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "firstName", "Alice",
                                "lastName", "Verma",
                                "email", email,
                                "phone", "+919800011122",
                                "password", "SecurePass123!"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode regData = objectMapper.readTree(regResult.getResponse().getContentAsString()).get("data");
        String accessToken = regData.get("accessToken").asText();
        String refreshToken1 = regData.get("refreshToken").asText();

        User savedUser = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("SecurePass123!");
        assertThat(passwordEncoder.matches("SecurePass123!", savedUser.getPasswordHash())).isTrue();
        assertThat(savedUser.isEmailVerified()).isFalse();

        // 2. Verify email
        String verifToken = emailVerificationTokenRepository.findAll().stream()
                .filter(t -> t.getUser().getId().equals(savedUser.getId()))
                .findFirst().orElseThrow().getToken();

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", verifToken))))
                .andExpect(status().isOk());

        assertThat(userRepository.findByEmailIgnoreCase(email).orElseThrow().isEmailVerified()).isTrue();

        // 3. Profile & Address CRUD
        mockMvc.perform(get("/api/v1/account/profile")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailVerified").value(true));

        MvcResult addrRes = mockMvc.perform(post("/api/v1/account/addresses")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "label", "Home",
                                "fullName", "Alice Verma",
                                "phone", "9800011122",
                                "addressLine1", "12 MG Road",
                                "city", "Bengaluru",
                                "state", "Karnataka",
                                "postalCode", "560001",
                                "country", "India",
                                "isDefault", true
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.isDefault").value(true))
                .andReturn();

        long addressId = objectMapper.readTree(addrRes.getResponse().getContentAsString())
                .get("data").get("id").asLong();

        mockMvc.perform(get("/api/v1/account/addresses")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(delete("/api/v1/account/addresses/" + addressId)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        // 4. Refresh token rotation & reuse detection
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken1))))
                .andExpect(status().isOk())
                .andReturn();
        String refreshToken2 = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
                .get("data").get("refreshToken").asText();

        // Reusing refreshToken1 must fail AND revoke family (so refreshToken2 fails next)
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken1))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken2))))
                .andExpect(status().isUnauthorized());

        // 5. Forgot & reset password
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isOk());

        String resetToken = passwordResetTokenRepository.findAll().stream()
                .filter(t -> t.getUser().getId().equals(savedUser.getId()))
                .findFirst().orElseThrow().getToken();

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", resetToken,
                                "newPassword", "NewSecurePass99!"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "NewSecurePass99!"
                        ))))
                .andExpect(status().isOk());
    }

    @Test
    void rbacEnforcesAdminRolesAndProtectsCustomerEndpoints() throws Exception {
        String customerToken = createUserAndLogin("cust.rbac@example.com", RoleName.CUSTOMER);
        String supportToken = createUserAndLogin("support.rbac@example.com", RoleName.CUSTOMER_SUPPORT);
        String superAdminToken = createUserAndLogin("super.rbac@example.com", RoleName.SUPER_ADMIN);

        User customer = userRepository.findByEmailIgnoreCase("cust.rbac@example.com").orElseThrow();

        // Customer blocked from admin endpoints
        mockMvc.perform(get("/api/v1/admin/customers")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Support can view customers, cannot disable or update roles
        mockMvc.perform(get("/api/v1/admin/customers")
                        .header("Authorization", "Bearer " + supportToken))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/admin/customers/" + customer.getId() + "/status")
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/admin/customers/" + customer.getId() + "/roles")
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"ORDER_MANAGER\"]}"))
                .andExpect(status().isForbidden());

        // Super Admin can update roles and inspect audit logs
        mockMvc.perform(put("/api/v1/admin/customers/" + customer.getId() + "/roles")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"CUSTOMER\",\"ORDER_MANAGER\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles.length()").value(2));

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray());
    }

    private String createUserAndLogin(String email, RoleName roleName) throws Exception {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User u = new User();
        u.setFirstName("Test");
        u.setLastName(roleName.name());
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setEmailVerified(true);
        u.setEnabled(true);
        u.setRoles(Set.of(role));
        userRepository.save(u);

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
