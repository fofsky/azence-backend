package com.agencecolis.notification.mail;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MailDispatchGuard {

    private final Environment environment;

    public boolean allowsCustomerFacingUrl(String url, String configKey) {
        MailUrlValidator.ValidationResult result = MailUrlValidator.validateCustomerFacingUrl(
                url,
                configKey,
                environment.getActiveProfiles()
        );
        if (!result.allowed()) {
            log.error("Mail blocked in production: {}", result.reason());
            return false;
        }
        return true;
    }
}