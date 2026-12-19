package com.agencecolis.notification.service;

import com.agencecolis.notification.config.NotifyProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class EnvoyWebhookService {

    private static final Duration MAX_AGE = Duration.ofSeconds(300);
    private static final Duration DEDUP_TTL = Duration.ofMinutes(10);

    private final NotifyProperties notifyProperties;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Instant> seenDeliveries = new ConcurrentHashMap<>();

    public EnvoyWebhookService(NotifyProperties notifyProperties, ObjectMapper objectMapper) {
        this.notifyProperties = notifyProperties;
        this.objectMapper = objectMapper;
    }

    public void handle(String rawBody, String signatureHeader, String deliveryId) {
        String secret = webhookSecret();
        if (secret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Envoy webhook secret is not configured.");
        }
        String body = rawBody == null ? "" : rawBody;
        if (!validSignature(secret, signatureHeader, body)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Envoy webhook signature.");
        }
        String delivery = deliveryId == null ? "" : deliveryId.trim();
        if (!delivery.isBlank() && !firstTime(delivery)) {
            log.info("Ignoring duplicate Envoy webhook delivery {}", delivery);
            return;
        }
        JsonNode root = read(body);
        JsonNode data = root.path("data");
        log.info(
                "Envoy webhook type={} id={} emailId={} messageId={} provider={}",
                text(root, "type"),
                text(root, "id"),
                text(data, "email_id"),
                text(data, "message_id"),
                text(data, "provider")
        );
    }

    private String webhookSecret() {
        if (notifyProperties.envoy() == null || notifyProperties.envoy().webhookSecret() == null) {
            return "";
        }
        return notifyProperties.envoy().webhookSecret().trim();
    }

    private JsonNode read(String body) {
        try {
            return objectMapper.readTree(body);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Envoy webhook payload.");
        }
    }

    private boolean firstTime(String deliveryId) {
        Instant now = Instant.now();
        Instant cutoff = now.minus(DEDUP_TTL);
        Iterator<Map.Entry<String, Instant>> entries = seenDeliveries.entrySet().iterator();
        while (entries.hasNext()) {
            if (entries.next().getValue().isBefore(cutoff)) {
                entries.remove();
            }
        }
        return seenDeliveries.putIfAbsent(deliveryId, now) == null;
    }

    private static boolean validSignature(String secret, String signatureHeader, String rawBody) {
        if (signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        String timestamp = "";
        String given = "";
        for (String piece : signatureHeader.split(",")) {
            int eq = piece.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = piece.substring(0, eq).trim();
            String value = piece.substring(eq + 1).trim();
            if ("t".equals(key)) {
                timestamp = value;
            } else if ("v1".equals(key)) {
                given = value;
            }
        }
        if (!timestamp.chars().allMatch(Character::isDigit) || timestamp.isEmpty() || given.isEmpty()) {
            return false;
        }
        long signedAt;
        try {
            signedAt = Long.parseLong(timestamp);
        } catch (NumberFormatException ex) {
            return false;
        }
        long age = Math.abs(Instant.now().getEpochSecond() - signedAt);
        if (age > MAX_AGE.toSeconds()) {
            return false;
        }
        String expected = hmacHex(secret, timestamp + "." + rawBody);
        byte[] expectedBytes = expected.getBytes(StandardCharsets.US_ASCII);
        byte[] givenBytes = given.toLowerCase().getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expectedBytes, givenBytes);
    }

    private static String hmacHex(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to verify Envoy webhook signature", ex);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asText("");
    }
}
