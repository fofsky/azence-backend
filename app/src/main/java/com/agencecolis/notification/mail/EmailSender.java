package com.agencecolis.notification.mail;

public interface EmailSender {

    void send(String to, String subject, String bodyText);
}
