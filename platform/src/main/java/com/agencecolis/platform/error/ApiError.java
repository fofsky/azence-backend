package com.agencecolis.platform.error;

public record ApiError(String code, String message, String correlationId) {
}
