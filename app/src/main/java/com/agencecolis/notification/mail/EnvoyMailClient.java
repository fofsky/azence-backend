package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.NotifyProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Slf4j
public class EnvoyMailClient {

    private final NotifyProperties notifyProperties;
    private final RestClient envoy;

    public EnvoyMailClient(NotifyProperties notifyProperties, RestClient.Builder restClientBuilder) {
        this.notifyProperties = notifyProperties;
        NotifyProperties.Envoy envoyProperties = notifyProperties == null ? null : notifyProperties.envoy();
        String baseUrl = envoyProperties == null || envoyProperties.baseUrl() == null
                ? ""
                : envoyProperties.baseUrl().trim();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String apiKey = envoyProperties == null || envoyProperties.apiKey() == null
                ? ""
                : envoyProperties.apiKey().trim();
        RestClient.Builder builder = restClientBuilder == null ? RestClient.builder() : restClientBuilder;
        if (!baseUrl.isBlank()) {
            builder = builder.baseUrl(baseUrl);
        }
        if (!apiKey.isBlank()) {
            builder = builder.defaultHeader("Authorization", "Bearer " + apiKey);
        }
        this.envoy = builder.build();
    }

    public boolean configured() {
        return notifyProperties != null
                && notifyProperties.envoy() != null
                && notifyProperties.envoy().configured();
    }

    public EnvoySendResult sendLegacyHtml(TemplateEmailCommand command) {
        String safeSubject = oneLine(command.legacySubject() == null || command.legacySubject().isBlank()
                ? "AZENCE"
                : command.legacySubject());
        String text = command.legacyBody() == null ? "" : command.legacyBody();
        String html = EmailTemplate.render(safeSubject, text);
        String from = notifyProperties.from() == null ? "" : oneLine(notifyProperties.from());
        LegacyHtmlPayload body = new LegacyHtmlPayload(
                List.of(command.recipient()),
                safeSubject,
                text,
                html,
                from.isBlank() ? null : from,
                command.replyTo()
        );
        return postSend(body, command.idempotencyKey(), "legacy-html");
    }

    public EnvoySendResult sendTemplate(String slug, TemplateEmailCommand command) {
        EnvoyTemplatePayload body = new EnvoyTemplatePayload(
                List.of(command.recipient()),
                slug,
                command.variables(),
                command.mergedTags(),
                command.replyTo()
        );
        return postSend(body, command.idempotencyKey(), slug);
    }

    private EnvoySendResult postSend(Object body, String idempotencyKey, String logLabel) {
        try {
            SendResponse response = envoy.post()
                    .uri("/send")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Idempotency-Key", idempotencyKey)
                    .body(body)
                    .retrieve()
                    .onStatus(status -> status.isError(), (request, httpResponse) -> {
                        throw classified(httpResponse);
                    })
                    .body(SendResponse.class);
            if (response == null) {
                throw new EnvoyMailException(0, EnvoyMailException.Kind.OTHER, "Empty Envoy response");
            }
            log.info("Envoy {} queued to={} replay={}", logLabel, body instanceof EnvoyTemplatePayload p ? p.to().getFirst()
                    : body instanceof LegacyHtmlPayload legacy ? legacy.to().getFirst() : "?", response.idempotentReplay);
            return new EnvoySendResult(
                    response.messageId,
                    response.status,
                    response.template,
                    response.templateVersion == null ? null : String.valueOf(response.templateVersion),
                    Boolean.TRUE.equals(response.idempotentReplay)
            );
        } catch (EnvoyMailException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new EnvoyMailException(0, EnvoyMailException.Kind.OTHER,
                    ex.getMessage() == null ? "Envoy send failed" : ex.getMessage());
        }
    }

    private static EnvoyMailException classified(org.springframework.http.client.ClientHttpResponse response) {
        try {
            int code = response.getStatusCode().value();
            String body = readBody(response);
            EnvoyMailException.Kind kind = EnvoyErrorClassifier.kindForHttpError(code, body);
            return new EnvoyMailException(code, kind, "Envoy rejected the message (" + code + ")" + (body.isBlank() ? "" : ": " + body));
        } catch (java.io.IOException ex) {
            return new EnvoyMailException(0, EnvoyMailException.Kind.OTHER, "Envoy rejected the message");
        }
    }

    private static String readBody(org.springframework.http.client.ClientHttpResponse response) {
        try {
            byte[] bytes = response.getBody().readNBytes(400);
            return new String(bytes, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
        } catch (Exception ex) {
            return "";
        }
    }

    private static String oneLine(String value) {
        return value.replace('\r', ' ').replace('\n', ' ').trim();
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record LegacyHtmlPayload(
            List<String> to,
            String subject,
            String text,
            String html,
            String from,
            @JsonProperty("reply_to") String replyTo
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record EnvoyTemplatePayload(
            List<String> to,
            String template,
            Map<String, Object> variables,
            Map<String, String> tags,
            @JsonProperty("reply_to") String replyTo
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static final class SendResponse {
        @JsonProperty("message_id")
        String messageId;
        String status;
        String template;
        @JsonProperty("template_version")
        Object templateVersion;
        @JsonProperty("idempotent_replay")
        Boolean idempotentReplay;
    }

}