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
 * Transactional email sender using Brevo's HTTPS REST API (port 443),
 * avoiding outbound SMTP port blocks (25/465/587) on free hosting tiers.
 */
@Component
public class BrevoEmailClient {

    private static final Logger log = LoggerFactory.getLogger(BrevoEmailClient.class);
    private static final URI BREVO_ENDPOINT = URI.create("https://api.brevo.com/v3/smtp/email");

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public BrevoEmailClient(AppProperties appProperties, ObjectMapper objectMapper) {
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public boolean isConfigured() {
        String key = appProperties.getMail().getBrevoApiKey();
        return key != null && !key.isBlank();
    }

    public void sendHtml(String recipientEmail, String subject, String htmlContent) {
        String apiKey = appProperties.getMail().getBrevoApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("BREVO_API_KEY is not configured");
        }
        String fromEmail = appProperties.getMail().getFrom();
        String senderName = appProperties.getMail().getSenderName();

        try {
            String json = objectMapper.writeValueAsString(buildPayload(
                    senderName, fromEmail, recipientEmail, subject, htmlContent));
            HttpRequest request = HttpRequest.newBuilder(BREVO_ENDPOINT)
                    .timeout(Duration.ofSeconds(15))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("api-key", apiKey.trim())
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Brevo API send failed (status={}): {}", response.statusCode(), response.body());
                throw new IllegalStateException("Brevo HTTP " + response.statusCode() + ": " + response.body());
            }
            log.info("Sent email via Brevo HTTPS API to={} subject={}", recipientEmail, subject);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Brevo email send interrupted", ex);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Brevo email send error: " + ex.getMessage(), ex);
        }
    }

    static Map<String, Object> buildPayload(String senderName,
                                            String fromEmail,
                                            String recipientEmail,
                                            String subject,
                                            String htmlContent) {
        String resolvedName = (senderName == null || senderName.isBlank()) ? "Hindustan Goods" : senderName.trim();
        return Map.of(
                "sender", Map.of("name", resolvedName, "email", fromEmail.trim()),
                "to", List.of(Map.of("email", recipientEmail.trim())),
                "subject", subject,
                "htmlContent", htmlContent
        );
    }
}
