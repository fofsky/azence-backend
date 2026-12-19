package com.agencecolis.payments.service;

import com.agencecolis.payments.config.StripeModeProperties;
import com.agencecolis.payments.config.StripeProperties;
import com.agencecolis.payments.config.StripeSecrets;
import com.agencecolis.payments.web.dto.StripePublicConfigResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StripePublicConfigService {

    private final StripeModeProperties stripeModeProperties;
    private final StripeProperties stripeProperties;

    public StripePublicConfigResponse get() {
        String publishable = StripeSecrets.normalizePublishable(stripeProperties.publishableKey());
        return new StripePublicConfigResponse(
                publishable == null ? "" : publishable,
                stripeModeProperties.resolvedEnvironment());
    }
}