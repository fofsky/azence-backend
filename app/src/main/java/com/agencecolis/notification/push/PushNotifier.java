package com.agencecolis.notification.push;

import com.agencecolis.identity.service.PushTokenService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class PushNotifier {

    private static final String EXPO_PUSH_URL = "https://exp.host/--/api/v2/push/send";

    private final PushTokenService pushTokenService;
    private final ObjectMapper objectMapper;
    private final RestClient expo;

    public PushNotifier(PushTokenService pushTokenService, ObjectMapper objectMapper, RestClient.Builder restClientBuilder) {
        this.pushTokenService = pushTokenService;
        this.objectMapper = objectMapper;
        this.expo = restClientBuilder.build();
    }

    @Async
    public void send(java.util.UUID userId, String title, String body, String path) {
        if (userId == null || title == null || title.isBlank()) {
            return;
        }
        List<String> tokens = pushTokenService.tokensOf(userId);
        if (tokens.isEmpty()) {
            return;
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        for (String token : tokens) {
            Map<String, Object> message = new LinkedHashMap<>();
            message.put("to", token);
            message.put("title", title);
            message.put("body", body == null ? "" : body);
            message.put("sound", "default");
            message.put("data", Map.of("path", path == null ? "" : path));
            messages.add(message);
        }
        String responseBody;
        try {
            responseBody = expo.post()
                    .uri(EXPO_PUSH_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(messages)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException exception) {
            log.warn("Expo push failed for user {}: {}", userId, exception.getMessage());
            return;
        }
        try {
            List<String> stale = tokensToDrop(objectMapper.readTree(responseBody == null ? "" : responseBody), tokens);
            pushTokenService.deleteTokens(stale);
        } catch (Exception exception) {
            log.warn("Expo push response ignored for user {}: {}", userId, exception.getMessage());
        }
    }

    static List<String> tokensToDrop(JsonNode root, List<String> sentTokens) {
        JsonNode data = root == null ? null : root.get("data");
        if (data == null || !data.isArray() || sentTokens == null) {
            return List.of();
        }
        List<String> drop = new ArrayList<>();
        int limit = Math.min(data.size(), sentTokens.size());
        for (int index = 0; index < limit; index++) {
            JsonNode ticket = data.get(index);
            if (ticket == null) {
                continue;
            }
            String error = ticket.path("details").path("error").asText("");
            if ("DeviceNotRegistered".equals(error)) {
                drop.add(sentTokens.get(index));
            }
        }
        return drop;
    }
}
