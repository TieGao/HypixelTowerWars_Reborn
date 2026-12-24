package io.github.pako25.towerWars.domain.ownership;

import java.util.Objects;

/**
 * Immutable PDC ownership tag for every plugin-spawned entity.
 *
 * @param ownerMatch stable match UUID string (or {@code "arena:<name>"} for non-match entities)
 * @param kind       stable kind such as {@code tower}, {@code mob}, {@code projectile},
 *                   {@code display}, {@code indicator}
 */
public record EntityOwnership(String ownerMatch, String kind) {

    public static final String PDC_OWNER_MATCH = "owner_match";
    public static final String PDC_KIND = "kind";

    public EntityOwnership {
        if (ownerMatch == null || ownerMatch.isBlank() || kind == null || kind.isBlank()) {
            throw new IllegalArgumentException("EntityOwnership requires ownerMatch and kind");
        }
    }

    public boolean ownedBy(String matchId) {
        return Objects.equals(ownerMatch, matchId);
    }

    public boolean isKind(String expected) {
        return Objects.equals(kind, expected);
    }
}
