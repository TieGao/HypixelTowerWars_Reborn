package io.github.pako25.towerWars.domain.mob;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical stable ability ids, independent of Bukkit and of concrete handler classes.
 *
 * <p>Ids mirror the legacy {@code Arena.MobData.MobAbilities} implementations so a
 * config entry can name exactly one ability without any enum in the domain layer.</p>
 */
public final class AbilityIds {

    public static final String AOE_DODGE = "aoe_dodge";
    public static final String HEAL = "heal";
    public static final String TP_ON_HIT = "tp_on_hit";
    public static final String SLOW = "slow";
    public static final String WEB = "web";
    public static final String BLIND = "blind";
    public static final String STUN = "stun";
    public static final String DAMAGE_ABSORBER = "damage_absorber";
    public static final String REDUCE_SLOW = "reduce_slow";
    public static final String SPLIT = "split";
    public static final String RESPAWN = "respawn";
    public static final String NO_KILL_BONUSES = "no_kill_bonuses";

    private static final Map<String, String> ALIASES = Map.of(
            "absorber", DAMAGE_ABSORBER,
            "tick_heal", HEAL,
            "on_hit_tp", TP_ON_HIT,
            "death_stun", STUN,
            "death_split", SPLIT,
            "respawn_ability", RESPAWN,
            "tp_onhit", TP_ON_HIT
    );

    public static final Set<String> KNOWN_IDS = knownIds();

    private AbilityIds() {
    }

    /** Case-insensitive lookup returning the canonical id, or null when unknown. */
    public static String canonical(String id) {
        if (id == null) return null;
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        if (KNOWN_IDS.contains(normalized)) return normalized;
        return ALIASES.get(normalized);
    }

    public static boolean isKnown(String id) {
        return canonical(id) != null;
    }

    private static Set<String> knownIds() {
        Set<String> ids = new LinkedHashSet<>();
        ids.add(AOE_DODGE);
        ids.add(HEAL);
        ids.add(TP_ON_HIT);
        ids.add(SLOW);
        ids.add(WEB);
        ids.add(BLIND);
        ids.add(STUN);
        ids.add(DAMAGE_ABSORBER);
        ids.add(REDUCE_SLOW);
        ids.add(SPLIT);
        ids.add(RESPAWN);
        ids.add(NO_KILL_BONUSES);
        return Set.copyOf(ids);
    }
}
