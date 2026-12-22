package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.domain.Delivery;
import com.agencecolis.notification.domain.DeliveryStatus;
import com.agencecolis.notification.repo.DeliveryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TemplateEmailDispatcher {

    private static final int MAX_SERVER_RETRIES = 3;
    private static final String LEGACY_SLUG = "legacy-html";

    private final DeliveryRepository deliveryRepository;
    private final EmailSender emailSender;
    private final Optional<EnvoyMailClient> envoyMailClient;
    private final EnvoyTemplateRegistry templateRegistry;
    private final NotifyProperties notifyProperties;

    @Transactional
    public Delivery dispatch(TemplateEmailCommand command) {
        String idempotencyHash = IdempotencyKeyHasher.hash(command.idempotencyKey());
        Delivery delivery = findOrCreateDelivery(command, idempotencyHash);
        if (delivery.getStatus() == DeliveryStatus.SENT && delivery.getEnvoyMessageId() != null) {
            return delivery;
        }

        if (!notifyProperties.emailEnabled()) {
            delivery.markSkipped();
            return deliveryRepository.save(delivery);
        }
        if (command.recipient().isBlank()) {
            delivery.markFailed("missing recipient");
            return deliveryRepository.save(delivery);
        }

        boolean envoyReady = envoyMailClient.map(EnvoyMailClient::configured).orElse(false);
        AzenceEmailLocale sendLocale = templateRegistry.resolveSendLocale(command.event(), command.locale());
        String slug = templateRegistry.slug(command.event(), sendLocale);
        boolean useTemplate = envoyReady && slug != null && !slug.isBlank();

        if (useTemplate) {
            return sendViaEnvoyTemplate(command, delivery, slug);
        }
        return sendLegacy(command, delivery, envoyReady);
    }

    private Delivery findOrCreateDelivery(TemplateEmailCommand command, String idempotencyHash) {
        Optional<Delivery> existing = deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(
                command.event().name(),
                command.recipient(),
                idempotencyHash
        );
        if (existing.isPresent()) {
            return existing.get();
        }
        Delivery created = new Delivery(
                UUID.randomUUID(),
                command.event().internalTemplate(),
                command.event().name(),
                command.recipient(),
                DeliveryStatus.PENDING,
                Instant.now(),
                null,
                null,
                null,
                idempotencyHash,
                null
        );
        try {
            return deliveryRepository.saveAndFlush(created);
        } catch (DataIntegrityViolationException ex) {
            return deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(
                    command.event().name(),
                    command.recipient(),
                    idempotencyHash
            ).orElseThrow(() -> ex);
        }
    }

    private Delivery sendViaEnvoyTemplate(TemplateEmailCommand command, Delivery delivery, String slug) {
        EnvoyMailClient client = envoyMailClient.orElseThrow();
        EnvoyMailException lastServerError = null;
        for (int attempt = 1; attempt <= MAX_SERVER_RETRIES; attempt++) {
            try {
                EnvoySendResult result = client.sendTemplate(slug, command);
                delivery.recordEnvoySuccess(slug, result);
                return deliveryRepository.save(delivery);
            } catch (EnvoyMailException ex) {
                if (ex.kind() == EnvoyMailException.Kind.SERVER) {
                    lastServerError = ex;
                    log.warn("Envoy server error attempt={} event={}: {}", attempt, command.event(), ex.getMessage());
                    continue;
                }
                return handleEnvoyFailure(command, delivery, slug, ex, true);
            }
        }
        delivery.markFailed(lastServerError == null ? "Envoy unavailable" : lastServerError.getMessage());
        deliveryRepository.save(delivery);
        log.error("Envoy failed after retries event={} to={} — no legacy fallback", command.event(), command.recipient());
        return delivery;
    }

    private Delivery handleEnvoyFailure(
            TemplateEmailCommand command,
            Delivery delivery,
            String slug,
            EnvoyMailException ex,
            boolean envoyConfigured
    ) {
        delivery.recordEnvoyAttempt(slug, ex.getMessage());
        switch (ex.kind()) {
            case IDEMPOTENCY_CONFLICT -> {
                delivery.markFailed("idempotency conflict: " + ex.getMessage());
                log.error("Envoy idempotency conflict event={}", command.event());
            }
            case RECIPIENT_REMOVED -> {
                delivery.markFailed("recipient removed");
                log.warn("Envoy recipient removed event={} to={}", command.event(), command.recipient());
            }
            case CONFIGURATION -> {
                log.error("Envoy configuration error event={} slug={}: {}", command.event(), slug, ex.getMessage());
                if (notifyProperties.legacyFallbackOnConfigError()) {
                    return sendLegacy(command, delivery, envoyConfigured);
                }
                delivery.markFailed(ex.getMessage());
            }
            default -> delivery.markFailed(ex.getMessage());
        }
        return deliveryRepository.save(delivery);
    }

    private Delivery sendLegacy(TemplateEmailCommand command, Delivery delivery, boolean envoyConfigured) {
        try {
            if (envoyConfigured) {
                EnvoySendResult result = envoyMailClient.orElseThrow().sendLegacyHtml(command);
                delivery.recordEnvoySuccess(LEGACY_SLUG, result);
            } else {
                emailSender.send(
                        command.recipient(),
                        command.legacySubject(),
                        command.legacyBody(),
                        command.replyTo()
                );
                delivery.markSent();
            }
        } catch (RuntimeException ex) {
            delivery.markFailed(ex.getMessage());
            log.warn("Legacy email failed event={} to={}: {}", command.event(), command.recipient(), ex.getMessage());
        }
        return deliveryRepository.save(delivery);
    }
}