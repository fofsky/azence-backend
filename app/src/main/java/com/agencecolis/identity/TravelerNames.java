package com.agencecolis.identity;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Names the other modules may show for an agency traveler.
 * Missing profiles are omitted.
 */
public interface TravelerNames {

    Map<UUID, String> namesById(Collection<UUID> travelerIds);
}
