package com.agencecolis.admin.web.dto;

import java.time.LocalDate;
import java.util.UUID;

public record AdminShipmentResponse(
        UUID id,
        String reference,
        String route,
        String agency,
        LocalDate on,
        String step,
        boolean paid,
        UUID shipperId,
        String shipperName
) {
}