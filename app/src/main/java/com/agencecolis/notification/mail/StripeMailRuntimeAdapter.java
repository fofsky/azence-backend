package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.platform.mail.StripeMailRuntime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StripeMailRuntimeAdapter implements StripeMailRuntime {

    private final NotifyProperties notifyProperties;
    private final MailDispatchGuard mailDispatchGuard;

    @Override
    public boolean stripeEmailsEnabled() {
        return notifyProperties.stripeEmailsEnabled();
    }

    @Override
    public boolean allowsCustomerFacingUrl(String url, String configKey) {
        return mailDispatchGuard.allowsCustomerFacingUrl(url, configKey);
    }
}
