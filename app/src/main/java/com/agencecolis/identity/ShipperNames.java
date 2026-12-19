package com.agencecolis.identity;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Names the other modules may show for a shipper.
 * Missing profiles are omitted.
 */
public interface ShipperNames {

    Map<UUID, String> namesById(Collection<UUID> shipperIds);

    Map<UUID, String> phonesById(Collection<UUID> shipperIds);
}
