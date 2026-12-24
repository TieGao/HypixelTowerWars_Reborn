package io.github.pako25.towerWars.domain.status;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Pure rules replacing the duplicated {@code findAbsorbingGhast} / absorber logic in {@code TWMob}.
 *
 * <p>Key rules:</p>
 * <ul>
 *   <li>A Ghast shield (tagged {@link StatusCategories#GHAST_SHIELD} or id {@code GHAST})
 *       never shields itself; it only redirects effects/damage for other nearby mobs.</li>
 *   <li>When several shields are in range, the nearest alive one wins; ties break by id
 *       so the outcome is deterministic.</li>
 *   <li>{@link #canHeal(String, String)} encodes the {@code HealAbility} rule that a
 *       healer never heals itself.</li>
 * </ul>
 */
public final class DamageRedirectPolicy {

    public static final String GHAST_ID = "GHAST";

    /** Pure description of a nearby mob considered for redirection. */
    public record RedirectCandidate(String id, double distanceSquared, boolean alive,
                                    Set<String> tags, Set<String> immunities) {

        public RedirectCandidate {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("candidate id must not be blank");
            if (!Double.isFinite(distanceSquared) || distanceSquared < 0) {
                throw new IllegalArgumentException("distanceSquared must be finite and non-negative");
            }
            tags = canonicalSet(tags);
            immunities = canonicalSet(immunities);
        }

        public RedirectCandidate(String id, double distanceSquared) {
            this(id, distanceSquared, true, Set.of(), Set.of());
        }

        public RedirectCandidate(String id, double distanceSquared, boolean alive,
                                 Collection<String> tags, Collection<String> immunities) {
            this(id, distanceSquared, alive,
                    tags == null ? Set.of() : new LinkedHashSet<>(tags),
                    immunities == null ? Set.of() : new LinkedHashSet<>(immunities));
        }

        public boolean hasTag(String tag) {
            return tag != null && tags.contains(tag.trim().toUpperCase(Locale.ROOT));
        }

        public boolean isImmuneTo(String token) {
            return token != null && immunities.contains(token.trim().toUpperCase(Locale.ROOT));
        }

        public boolean isImmuneTo(StatusEffectType type) {
            if (type == null) return false;
            if (isImmuneTo(type.id())) return true;
            for (String category : type.categories()) {
                if (isImmuneTo(category)) return true;
            }
            return false;
        }

        private static Set<String> canonicalSet(Collection<String> values) {
            if (values == null || values.isEmpty()) return Set.of();
            Set<String> copy = new LinkedHashSet<>();
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    copy.add(value.trim().toUpperCase(Locale.ROOT));
                }
            }
            return Set.copyOf(copy);
        }
    }

    private DamageRedirectPolicy() {
    }

    public static boolean isShield(RedirectCandidate candidate) {
        return candidate != null && candidate.alive()
                && (candidate.hasTag(StatusCategories.GHAST_SHIELD) || GHAST_ID.equals(candidate.id()));
    }

    /** True when {@code candidate} can absorb effects/damage meant for {@code sourceId}. */
    public static boolean shouldRedirect(String sourceId, RedirectCandidate candidate) {
        return sourceId != null && isShield(candidate) && !sourceId.equals(candidate.id());
    }

    /** Nearest alive shield excluding {@code sourceId}, with a deterministic id tie-break. */
    public static Optional<RedirectCandidate> findShield(String sourceId,
                                                         Collection<RedirectCandidate> nearby) {
        if (sourceId == null || nearby == null || nearby.isEmpty()) return Optional.empty();
        return nearby.stream()
                .filter(candidate -> shouldRedirect(sourceId, candidate))
                .sorted(Comparator.comparingDouble(RedirectCandidate::distanceSquared)
                        .thenComparing(RedirectCandidate::id))
                .findFirst();
    }

    /**
     * Damage a shield of {@code shieldHealth} absorbs from a raw {@code damage} hit.
     * Mirrors {@code DamageAbsorber.absorbDamage} (fraction truncated to int) while
     * also respecting the shield's remaining health and never exceeding the hit.
     */
    public static int absorbedDamage(int damage, double fraction, int shieldHealth) {
        if (damage <= 0 || shieldHealth <= 0) return 0;
        double safeFraction = Double.isFinite(fraction) ? Math.max(0.0, Math.min(1.0, fraction)) : 0.0;
        int raw = (int) Math.floor(damage * safeFraction);
        return Math.max(0, Math.min(raw, Math.min(damage, shieldHealth)));
    }

    public static int remainingDamage(int damage, int absorbed) {
        return Math.max(0, damage - Math.max(0, absorbed));
    }

    /** {@code HealAbility} self-exclusion: a healer never heals itself. */
    public static boolean canHeal(String healerId, String targetId) {
        return healerId != null && targetId != null && !healerId.equals(targetId);
    }
}
