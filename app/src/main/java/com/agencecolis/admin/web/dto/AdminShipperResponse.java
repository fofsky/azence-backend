package com.agencecolis.admin.web.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminShipperResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        String city,
        String country,
        long requestCount,
        List<Shipment> shipments,
        boolean suspended,
        String suspensionReason
) {
    public record Shipment(
            String reference,
            String route,
            String agency,
            LocalDate on,
            String step,
            boolean paid
    ) {
    }
}
