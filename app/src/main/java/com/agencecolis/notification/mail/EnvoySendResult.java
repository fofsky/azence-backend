package com.agencecolis.notification.mail;

public record EnvoySendResult(
        String messageId,
        String status,
        String template,
        String templateVersion,
        boolean idempotentReplay
) {
}