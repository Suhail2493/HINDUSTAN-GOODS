package com.store.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Transactional email sender using Resend's HTTPS REST API (port 443),
 * avoiding outbound SMTP port blocks (25/465/587) on free hosting tiers.
 */
@Component
public class ResendEmailClient {

    private static final Logger log = LoggerFactory.getLogger(ResendEmailClient.class);
    private static final URI RESEND_ENDPOINT = URI.create("https://api.resend.com/emails");
    static final String SANDBOX_SENDER = "onboarding@resend.dev";

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public ResendEmailClient(AppProperties appProperties, ObjectMapper objectMapper) {
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public boolean isConfigured() {
        String key = appProperties.getMail().getResendApiKey();
        return key != null && !key.isBlank();
    }

    public void sendHtml(String recipientEmail, String subject, String htmlContent) {
        String apiKey = appProperties.getMail().getResendApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("RESEND_API_KEY is not configured");
        }
        String fromAddress = resolveFrom(
                appProperties.getMail().getResendFrom(),
                appProperties.getMail().getFrom()
        );
        String senderName = appProperties.getMail().getSenderName();

        try {
            String json = objectMapper.writeValueAsString(buildPayload(
                    senderName, fromAddress, recipientEmail, subject, htmlContent));
            HttpRequest request = HttpRequest.newBuilder(RESEND_ENDPOINT)
                    .timeout(Duration.ofSeconds(15))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Resend API send failed (status={}): {}", response.statusCode(), response.body());
                throw new IllegalStateException("Resend HTTP " + response.statusCode() + ": " + response.body());
            }
            log.info("Sent email via Resend HTTPS API to={} subject={}", recipientEmail, subject);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Resend email send interrupted", ex);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Resend email send error: " + ex.getMessage(), ex);
        }
    }

    static String resolveFrom(String resendFrom, String fallbackMailFrom) {
        if (resendFrom != null && !resendFrom.isBlank()) {
            return resendFrom.trim();
        }
        if (fallbackMailFrom == null || fallbackMailFrom.isBlank()) {
            return SANDBOX_SENDER;
        }
        String lower = fallbackMailFrom.trim().toLowerCase();
        // Resend rejects unverified public mailbox domains and placeholder defaults as From
        if (lower.equals("noreply@hindustangoods.com")
                || lower.endsWith("@gmail.com")
                || lower.endsWith("@yahoo.com")
                || lower.endsWith("@outlook.com")
                || lower.endsWith("@hotmail.com")) {
            return SANDBOX_SENDER;
        }
        return fallbackMailFrom.trim();
    }

    static Map<String, Object> buildPayload(String senderName,
                                            String fromAddress,
                                            String recipientEmail,
                                            String subject,
                                            String htmlContent) {
        String resolvedName = (senderName == null || senderName.isBlank()) ? "Hindustan Goods" : senderName.trim();
        String fromHeader = fromAddress.contains("<")
                ? fromAddress
                : resolvedName + " <" + fromAddress.trim() + ">";
        return Map.of(
                "from", fromHeader,
                "to", List.of(recipientEmail.trim()),
                "subject", subject,
                "html", htmlContent
        );
    }
}
