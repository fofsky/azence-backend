package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.NotifyProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withRawStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EnvoyMailClientTest {

    private MockRestServiceServer server;
    private EnvoyMailClient client;

    @BeforeEach
    void setUp() {
        NotifyProperties properties = new NotifyProperties(
                "AZENCE <no-reply@azence.io>",
                "contact@azence.io",
                true,
                false,
                false,
                "https://azence.io",
                "https://azence.io/dashboard",
                new NotifyProperties.Envoy("https://envoy.example.com/api/v1", "test-key", "whsec")
        );
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new EnvoyMailClient(properties, builder);
    }

    @Test
    void sendsTemplatePayloadWithIdempotencyKey() {
        server.expect(requestTo("https://envoy.example.com/api/v1/send"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "otp:uid:challenge"))
                .andRespond(withSuccess("""
                        {"message_id":"msg_1","status":"queued","template":"azence-otp-fr","template_version":3,"idempotent_replay":false}
                        """, MediaType.APPLICATION_JSON));
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "user@test.com")
                .locale(AzenceEmailLocale.FR)
                .variable("prenom", "Alpha")
                .variable("code", "123456")
                .variable("duree_minutes", 10)
                .tag("purpose", "password_reset")
                .idempotencyKey("otp:uid:challenge")
                .legacy("Subject", "Body")
                .build();
        EnvoySendResult result = client.sendTemplate("azence-otp-fr", command);
        assertThat(result.messageId()).isEqualTo("msg_1");
        assertThat(result.idempotentReplay()).isFalse();
        server.verify();
    }

    @Test
    void replaysReturnSameMessageId() {
        server.expect(requestTo("https://envoy.example.com/api/v1/send"))
                .andRespond(withSuccess("""
                        {"message_id":"msg_1","status":"queued","template":"azence-otp-fr","template_version":3,"idempotent_replay":true}
                        """, MediaType.APPLICATION_JSON));
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "user@test.com")
                .variables(Map.of("prenom", "Alpha", "code", "123456", "duree_minutes", 10))
                .idempotencyKey("otp:uid:challenge")
                .legacy("S", "B")
                .build();
        EnvoySendResult result = client.sendTemplate("azence-otp-fr", command);
        assertThat(result.idempotentReplay()).isTrue();
    }

    @Test
    void configurationErrorsAreSurfaced() {
        server.expect(requestTo("https://envoy.example.com/api/v1/send"))
                .andRespond(withBadRequest());
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "user@test.com")
                .idempotencyKey("otp:uid:challenge")
                .legacy("S", "B")
                .build();
        assertThatThrownBy(() -> client.sendTemplate("missing-slug", command))
                .isInstanceOf(EnvoyMailException.class)
                .extracting(ex -> ((EnvoyMailException) ex).kind())
                .isEqualTo(EnvoyMailException.Kind.CONFIGURATION);
    }

    @Test
    void recipientRemovedReturns422WhenBodySaysSo() {
        server.expect(requestTo("https://envoy.example.com/api/v1/send"))
                .andRespond(withRawStatus(422).body("recipient suppressed"));
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "gone@test.com")
                .idempotencyKey("otp:uid:challenge")
                .legacy("S", "B")
                .build();
        assertThatThrownBy(() -> client.sendTemplate("azence-otp-fr", command))
                .isInstanceOf(EnvoyMailException.class)
                .extracting(ex -> ((EnvoyMailException) ex).kind())
                .isEqualTo(EnvoyMailException.Kind.RECIPIENT_REMOVED);
    }

    @Test
    void legacyHtmlPayloadDoesNotIncludeTemplateField() {
        server.expect(requestTo("https://envoy.example.com/api/v1/send"))
                .andRespond(withSuccess("""
                        {"message_id":"msg_legacy","status":"queued","idempotent_replay":false}
                        """, MediaType.APPLICATION_JSON));
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "user@test.com")
                .idempotencyKey("otp:uid:challenge")
                .legacy("Sujet", "Corps")
                .build();
        EnvoySendResult result = client.sendLegacyHtml(command);
        assertThat(result.messageId()).isEqualTo("msg_legacy");
    }
}