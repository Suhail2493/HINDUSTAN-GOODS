package com.store.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ResendEmailClientTest {

    @Test
    void detectsConfiguredStateFromApiKey() {
        AppProperties props = new AppProperties();
        ResendEmailClient client = new ResendEmailClient(props, new ObjectMapper());
        assertThat(client.isConfigured()).isFalse();

        props.getMail().setResendApiKey("re_test_key");
        assertThat(client.isConfigured()).isTrue();
    }

    @Test
    void fallsBackToOnboardingSenderForGmailOrPlaceholder() {
        assertThat(ResendEmailClient.resolveFrom("", "a7390972493@gmail.com"))
                .isEqualTo("onboarding@resend.dev");
        assertThat(ResendEmailClient.resolveFrom("", "noreply@hindustangoods.com"))
                .isEqualTo("onboarding@resend.dev");
        assertThat(ResendEmailClient.resolveFrom("orders@mydomain.com", "a7390972493@gmail.com"))
                .isEqualTo("orders@mydomain.com");
    }

    @Test
    void buildsExpectedResendPayload() {
        Map<String, Object> payload = ResendEmailClient.buildPayload(
                "Hindustan Goods",
                "onboarding@resend.dev",
                "a7390972493@gmail.com",
                "Contact Inquiry #1",
                "<p>Hello</p>"
        );

        assertThat(payload.get("from")).isEqualTo("Hindustan Goods <onboarding@resend.dev>");
        assertThat(payload.get("to")).isEqualTo(List.of("a7390972493@gmail.com"));
        assertThat(payload.get("subject")).isEqualTo("Contact Inquiry #1");
        assertThat(payload.get("html")).isEqualTo("<p>Hello</p>");
    }
}
