package com.agencecolis.payments.web.dto;

public record ConnectStatusResponse(String stripeAccountId, String status) {
}
