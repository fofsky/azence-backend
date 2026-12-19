package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.NotifyProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;

@Slf4j
public class EnvoyEmailSender implements EmailSender {

    private final NotifyProperties notifyProperties;
    private final RestClient envoy;

    public EnvoyEmailSender(NotifyProperties notifyProperties, RestClient.Builder restClientBuilder) {
        this.notifyProperties = notifyProperties;
        String baseUrl = notifyProperties.envoy().baseUrl().trim();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        this.envoy = restClientBuilder
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + notifyProperties.envoy().apiKey().trim())
                .build();
    }

    @Override
    public void send(String to, String subject, String bodyText) {
        if (to == null || to.isBlank()) {
            throw new IllegalArgumentException("Email recipient is required");
        }
        String safeSubject = oneLine(subject == null || subject.isBlank() ? "Agence Colis" : subject);
        String text = bodyText == null ? "" : bodyText;
        String html = EmailTemplate.render(safeSubject, text);
        String from = notifyProperties.from() == null ? "" : oneLine(notifyProperties.from());
        try {
            envoy.post()
                    .uri("/send")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new SendRequest(to.trim(), safeSubject, text, html, from.isBlank() ? null : from))
                    .retrieve()
                    .onStatus(status -> status.isError(), (request, response) -> {
                        byte[] bytes = response.getBody().readNBytes(300);
                        String detail = new String(bytes, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
                        throw new IllegalStateException(
                                "Envoy rejected the message (" + response.getStatusCode().value() + ")"
                                        + (detail.isBlank() ? "" : ": " + detail)
                        );
                    })
                    .toBodilessEntity();
            log.info("Email queued via Envoy to {} subject={}", to.trim(), safeSubject);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Envoy send failed for " + to.trim(), ex);
        }
    }

    private static String oneLine(String value) {
        return value.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private record SendRequest(String to, String subject, String text, String html, String from) {
    }
}
