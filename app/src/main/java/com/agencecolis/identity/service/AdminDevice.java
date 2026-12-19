package com.agencecolis.identity.service;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Locale;
import java.util.regex.Pattern;

/** Identifiant d’appareil envoyé par la console admin. */
public final class AdminDevice {

    public static final String HEADER = "X-Azence-Device-Id";

    private static final Pattern UUID_TEXT = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    );

    private AdminDevice() {
    }

    public static String current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servlet)) {
            return null;
        }
        return normalize(servlet.getRequest().getHeader(HEADER));
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (!UUID_TEXT.matcher(trimmed).matches()) {
            return null;
        }
        return trimmed;
    }
}
