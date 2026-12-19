package com.agencecolis.identity;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Name shown for an account, or the email when the account has no name.
 * Missing accounts are omitted.
 */
public interface AccountLabels {

    Map<UUID, String> labelsById(Collection<UUID> userIds);
}
