package com.agencecolis.platform.mail;

/**
 * Port public d'envoi d'e-mails transactionnels. Implémenté par notification,
 * consommé par payments et les autres modules sans importer le dispatcher Envoy.
 */
public interface TransactionalMailPort {

    TransactionalMailResult dispatch(TransactionalMailCommand command);

    /**
     * Langue réellement utilisée pour l'envoi : EN si le slug EN est configuré,
     * sinon FR si le slug FR l'est, sinon FR (legacy).
     */
    MailLocale resolveSendLocale(String event, MailLocale requested);
}
