package com.agencecolis.notification.mail;

public interface EmailSender {

    void send(String to, String subject, String bodyText);

    default void send(String to, String subject, String bodyText, String replyTo) {
        send(to, subject, bodyText);
    }
}
