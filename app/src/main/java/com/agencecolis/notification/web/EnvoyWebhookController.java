package com.agencecolis.notification.web;

import com.agencecolis.notification.service.EnvoyWebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class EnvoyWebhookController {

    private final EnvoyWebhookService envoyWebhookService;

    @PostMapping("/api/webhooks/envoy")
    ResponseEntity<Void> webhook(
            @RequestBody String payload,
            @RequestHeader(value = "X-Envoy-Signature", required = false) String signature,
            @RequestHeader(value = "X-Envoy-Delivery", required = false) String deliveryId
    ) {
        envoyWebhookService.handle(payload, signature, deliveryId);
        return ResponseEntity.ok().build();
    }
}
