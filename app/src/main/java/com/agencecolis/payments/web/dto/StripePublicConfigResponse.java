package com.agencecolis.payments.web.dto;

public record StripePublicConfigResponse(String publishableKey, String environment) {
}