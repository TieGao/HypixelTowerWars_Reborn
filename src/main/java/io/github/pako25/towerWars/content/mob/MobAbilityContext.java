package io.github.pako25.towerWars.content.mob;

import io.github.pako25.towerWars.domain.mob.AbilitySpec;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure data passed to ability handlers: mob id, tick, source id and parameters.
 *
 * <p>No Bukkit entities or live game state are exposed here; handlers can therefore
 * be executed and tested on a plain JVM.</p>
 */
public record MobAbilityContext(String mobId, long tick, String source, Map<String, Object> params) {

    public MobAbilityContext {
        if (mobId == null || mobId.isBlank()) {
            throw new IllegalArgumentException("mobId must not be blank");
        }
        params = AbilitySpec.copyMap(params);
    }

    public MobAbilityContext(String mobId, long tick, String source) {
        this(mobId, tick, source, Map.of());
    }

    public MobAbilityContext(String mobId, long tick) {
        this(mobId, tick, "", Map.of());
    }

    /** Returns a copy whose params are {@code extra} overlaid on this context's params. */
    public MobAbilityContext withParams(Map<String, Object> extra) {
        if (extra == null || extra.isEmpty()) return this;
        Map<String, Object> merged = new LinkedHashMap<>(params);
        merged.putAll(extra);
        return new MobAbilityContext(mobId, tick, source, merged);
    }

    public Object param(String key, Object fallback) {
        return key != null && params.containsKey(key) ? params.get(key) : fallback;
    }

    public int intParam(String key, int fallback) {
        Object value = param(key, null);
        if (value instanceof Number n) return n.intValue();
        if (value instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public double doubleParam(String key, double fallback) {
        Object value = param(key, null);
        if (value instanceof Number n) return n.doubleValue();
        if (value instanceof String s) {
            try {
                return Double.parseDouble(s.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
