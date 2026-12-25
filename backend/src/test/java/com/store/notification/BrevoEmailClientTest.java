package com.store.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BrevoEmailClientTest {

    @Test
    void detectsConfiguredStateFromApiKey() {
        AppProperties props = new AppProperties();
        BrevoEmailClient client = new BrevoEmailClient(props, new ObjectMapper());
        assertThat(client.isConfigured()).isFalse();

        props.getMail().setBrevoApiKey("xkeysib-test-key");
        assertThat(client.isConfigured()).isTrue();
    }

    @Test
    void buildsExpectedBrevoPayload() {
        Map<String, Object> payload = BrevoEmailClient.buildPayload(
                "Hindustan Goods",
                "a7390972493@gmail.com",
                "buyer@example.com",
                "Order Confirmed",
                "<p>Hello</p>"
        );

        assertThat(payload.get("sender")).isEqualTo(Map.of(
                "name", "Hindustan Goods",
                "email", "a7390972493@gmail.com"
        ));
        assertThat(payload.get("to")).isEqualTo(List.of(Map.of("email", "buyer@example.com")));
        assertThat(payload.get("subject")).isEqualTo("Order Confirmed");
        assertThat(payload.get("htmlContent")).isEqualTo("<p>Hello</p>");
    }
}
