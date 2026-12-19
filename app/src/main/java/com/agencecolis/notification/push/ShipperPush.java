package com.agencecolis.notification.push;

import java.util.UUID;

public record ShipperPush(UUID userId, String title, String body, String path) {
}
