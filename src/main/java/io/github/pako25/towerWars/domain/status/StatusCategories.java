package io.github.pako25.towerWars.domain.status;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Stable category/tag vocabulary shared by status effects, mob tags and immunities.
 *
 * <p>Category-based immunity is the key rule: granting {@link #DEBUFF} immunity
 * (as VillagerAura does) automatically protects against every future debuff whose
 * {@link StatusEffectType} carries the {@code DEBUFF} category, including new
 * {@code CROWD_CONTROL} debuffs added later.</p>
 */
public final class StatusCategories {

    public static final String DEBUFF = "DEBUFF";
    public static final String CROWD_CONTROL = "CROWD_CONTROL";
    public static final String SLOW = "SLOW";
    public static final String WEB = "WEB";
    public static final String STUN = "STUN";
    public static final String BLIND = "BLIND";
    public static final String WEAKNESS = "WEAKNESS";
    public static final String FATIGUE = "FATIGUE";
    public static final String BURN = "BURN";
    public static final String FREEZE = "FREEZE";
    public static final String TELEPORT = "TELEPORT";
    public static final String DAMAGE = "DAMAGE";

    /** VillagerAura grants exactly this category immunity. */
    public static final String VILLAGER_AURA_IMMUNITY = DEBUFF;

    /** Ghast shield tag used by {@link DamageRedirectPolicy}. */
    public static final String GHAST_SHIELD = "GHAST_SHIELD";

    public static final Set<String> ALL = all();

    private StatusCategories() {
    }

    private static Set<String> all() {
        Set<String> values = new LinkedHashSet<>();
        values.add(DEBUFF);
        values.add(CROWD_CONTROL);
        values.add(SLOW);
        values.add(WEB);
        values.add(STUN);
        values.add(BLIND);
        values.add(WEAKNESS);
        values.add(FATIGUE);
        values.add(BURN);
        values.add(FREEZE);
        values.add(TELEPORT);
        values.add(DAMAGE);
        values.add(GHAST_SHIELD);
        return Set.copyOf(values);
    }
}
