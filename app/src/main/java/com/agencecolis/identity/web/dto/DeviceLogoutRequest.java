package com.agencecolis.identity.web.dto;

import jakarta.validation.constraints.Size;

public record DeviceLogoutRequest(@Size(max = 64) String deviceId) {
}
