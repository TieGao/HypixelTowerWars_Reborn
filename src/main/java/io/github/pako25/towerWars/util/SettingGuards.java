package io.github.pako25.towerWars.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central range rules for numeric configuration keys.
 *
 * <p>{@code Settings.set} consults this table before writing {@code settings.yml};
 * the same rules document the ranges expected from the other YAML families
 * (for example {@code effects.yml}). The class is pure Java on purpose: it can
 * be covered by plain JUnit tests without a Bukkit/paperweight runtime.</p>
 *
 * <p>{@link #violation(String, Object)} returns {@code null} when the value is
 * acceptable (or when the key has no declared rule), otherwise a short
 * human-readable description of the expected range such as
 * {@code "integer >= 1"} or {@code "number between 0 and 1"}.</p>
 */
public final class SettingGuards {

    /** Numeric shape expected by the rule. */
    public enum Kind {
        INTEGER,
        DECIMAL
    }

    private record Rule(Kind kind, double min, boolean minInclusive,
                        double max, boolean maxInclusive) {

        String describe() {
            StringBuilder text = new StringBuilder();
            text.append(kind == Kind.INTEGER ? "integer" : "number");
            boolean hasMin = Double.isFinite(min);
            boolean hasMax = Double.isFinite(max);
            if (hasMin && hasMax) {
                return text.append(" between ").append(format(min)).append(" and ").append(format(max)).toString();
            }
            if (hasMin) {
                text.append(minInclusive ? " >= " : " > ").append(format(min));
                return text.toString();
            }
            if (hasMax) {
                text.append(maxInclusive ? " <= " : " < ").append(format(max));
                return text.toString();
            }
            return text.toString();
        }
    }

    private static final Map<String, Rule> RULES = new LinkedHashMap<>();

    static {
        // ---- settings.yml ---------------------------------------------------
        atLeast("game.income_period_seconds", 1);
        atLeast("game.lives", 1);
        atLeast("game.rounds", 1, 9);
        atLeast("game.max_game_seconds", 1);
        atLeast("game.summon_protection_seconds", 0);
        atLeast("game.starting_gold", 0);
        atLeast("game.starting_income", 0);
        atLeast("game.starting_stock", 0);
        atLeast("game.first_income_delay_seconds", 0);
        atLeast("game.preparation_seconds", 0);
        atLeast("game.reconnect_grace_seconds", 0);
        atLeast("game.max_towers_per_lane", 1);

        atLeast("stock.cap", 0);
        atLeast("stock.refill_per_second", 0);
        atLeast("stock.refill_speedup_every_seconds", 1);
        atLeast("stock.refill_elimination_bonus", 0);
        atLeast("stock.refill_max_per_tick", 0);

        atLeast("power_creep.interval_seconds", 1);
        greaterThan("power_creep.multiplier", -1);

        between("rewards.kill_gold_percent", 0, 1);
        between("rewards.kill_income_percent", 0, 1);

        atLeast("queue.min_players", 1);
        atLeast("queue.countdown_seconds", 1);

        between("economy.sell_refund_ratio", 0, 1);
        atLeast("economy.sell_full_price_window_seconds", 0);
        atLeast("economy.sell_full_price_uses_per_game", 0);

        atLeast("summon.auto_summon_interval_seconds", 1);

        atLeast("companion.count", 0, 5);

        atLeast("teams.team_size", 2);
        atLeast("teams.min_players", 2);
        atLeast("teams.starting_gold", 0);
        atLeast("teams.starting_income", 0);
        atLeast("teams.starting_stock", 0);

        atLeast("map_events.first_delay_seconds", 0);
        atLeast("map_events.interval_seconds", 1);
        atLeast("map_events.warning_seconds", 0);
        decimalAtLeast("map_events.radius", 0);
        atLeast("map_events.tower_stun_seconds", 0);
        between("map_events.monster_damage_percent", 0, 1);
        atLeast("map_events.monster_stun_seconds", 0);

        // ---- effects.yml ----------------------------------------------------
        greaterThan("mob_evolution.cost_multiplier", 1);
        greaterThan("mob_evolution.income_multiplier", 0);
        atLeast("mob_evolution.income_evolution_base", 1);
        atLeast("mob_evolution.max_evolution", 0, 1000);
        between("mob_evolution.unlock_cost_fraction", 0, 1);
        atLeast("mob_evolution.ghast_evolution_income", 0);

        atLeast("summoning_bonus.max_summons_for_bonus", 1);
        atLeast("death_rider.max_summons_for_bonus", 1);
        decimalAtLeast("death_rider.health_percent_per_summon", 0);
        decimalAtLeast("death_rider.speed_per_summon", 0);
    }

    private SettingGuards() {
    }

    private static void atLeast(String key, long min) {
        RULES.put(key, new Rule(Kind.INTEGER, min, true, Double.POSITIVE_INFINITY, true));
    }

    private static void atLeast(String key, long min, long max) {
        RULES.put(key, new Rule(Kind.INTEGER, min, true, max, true));
    }

    private static void decimalAtLeast(String key, double min) {
        RULES.put(key, new Rule(Kind.DECIMAL, min, true, Double.POSITIVE_INFINITY, true));
    }

    private static void greaterThan(String key, double min) {
        RULES.put(key, new Rule(Kind.DECIMAL, min, false, Double.POSITIVE_INFINITY, true));
    }

    private static void between(String key, double min, double max) {
        RULES.put(key, new Rule(Kind.DECIMAL, min, true, max, true));
    }

    /**
     * @return {@code null} when the value is valid or the key has no rule,
     *         otherwise the expected range in English
     */
    public static String violation(String key, Object value) {
        Rule rule = RULES.get(key);
        if (rule == null || value == null) return null;
        // A guarded key is numeric by contract. If a hand-edited file made the
        // current value a string, refuse to write another string over it.
        if (!(value instanceof Number number)) return rule.describe();
        double candidate = number.doubleValue();
        if (!Double.isFinite(candidate)) return rule.describe();
        if (rule.kind() == Kind.INTEGER && candidate != Math.rint(candidate)) return rule.describe();
        boolean aboveMin = rule.minInclusive() ? candidate >= rule.min() : candidate > rule.min();
        boolean belowMax = rule.maxInclusive() ? candidate <= rule.max() : candidate < rule.max();
        return aboveMin && belowMax ? null : rule.describe();
    }

    /** @return the expected range for {@code key}, or {@code null} when unguarded */
    public static String describe(String key) {
        Rule rule = RULES.get(key);
        return rule == null ? null : rule.describe();
    }

    public static boolean isGuarded(String key) {
        return RULES.containsKey(key);
    }

    private static String format(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }
}
