package com.agencecolis.notification.mail;

import com.agencecolis.notification.domain.Delivery;
import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.TransactionalMailCommand;
import com.agencecolis.platform.mail.TransactionalMailPort;
import com.agencecolis.platform.mail.TransactionalMailResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TransactionalMailAdapter implements TransactionalMailPort {

    private final TemplateEmailDispatcher dispatcher;
    private final EnvoyTemplateRegistry templateRegistry;

    @Override
    public TransactionalMailResult dispatch(TransactionalMailCommand command) {
        AzenceEmailEvent event = AzenceEmailEvent.valueOf(command.event());
        MailLocale sendLocale = templateRegistry.resolveSendLocale(event, command.locale());
        TemplateEmailCommand.Builder builder = TemplateEmailCommand.builder(event, command.recipient())
                .locale(sendLocale == MailLocale.EN ? AzenceEmailLocale.EN : AzenceEmailLocale.FR)
                .idempotencyKey(command.idempotencyKey())
                .legacy(command.legacySubject(), command.legacyBody())
                .replyTo(command.replyTo());
        command.variables().forEach(builder::variable);
        command.tags().forEach(builder::tag);
        Delivery delivery = dispatcher.dispatch(builder.build());
        String status = delivery.getStatus() == null ? "UNKNOWN" : delivery.getStatus().name();
        return new TransactionalMailResult(status, delivery.getEnvoyMessageId());
    }

    @Override
    public MailLocale resolveSendLocale(String event, MailLocale requested) {
        return templateRegistry.resolveSendLocale(AzenceEmailEvent.valueOf(event), requested);
    }
}
