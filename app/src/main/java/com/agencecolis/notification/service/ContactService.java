package com.agencecolis.notification.service;

import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.domain.ContactLead;
import com.agencecolis.notification.domain.Delivery;
import com.agencecolis.notification.domain.DeliveryStatus;
import com.agencecolis.notification.mail.EmailSender;
import com.agencecolis.notification.repo.ContactLeadRepository;
import com.agencecolis.notification.repo.DeliveryRepository;
import com.agencecolis.notification.web.dto.ContactRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ContactService {

    private final ContactLeadRepository contactLeadRepository;
    private final DeliveryRepository deliveryRepository;
    private final EmailSender emailSender;
    private final NotifyProperties notifyProperties;

    @Transactional
    public void submit(ContactRequest request) {
        Instant now = Instant.now();
        contactLeadRepository.save(new ContactLead(
                UUID.randomUUID(),
                request.name().trim(),
                request.email().trim().toLowerCase(),
                request.subject().trim(),
                request.message().trim(),
                now
        ));

        String inbox = notifyProperties.contactInbox();
        Delivery delivery = deliveryRepository.save(new Delivery(
                UUID.randomUUID(),
                "contact-lead",
                inbox,
                DeliveryStatus.PENDING,
                now
        ));
        if (!notifyProperties.emailEnabled()) {
            delivery.markSkipped();
            return;
        }
        try {
            String body = """
                    Nouveau message de contact Agence Colis

                    Nom : %s
                    E-mail : %s
                    Sujet : %s

                    %s
                    """.formatted(
                    request.name().trim(),
                    request.email().trim(),
                    request.subject().trim(),
                    request.message().trim()
            );
            emailSender.send(inbox, "[Contact] " + request.subject().trim(), body);
            delivery.markSent();
        } catch (RuntimeException ex) {
            delivery.markFailed();
            log.warn("Contact notification email failed: {}", ex.getMessage());
        }
    }
}
