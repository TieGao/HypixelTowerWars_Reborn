package io.github.pako25.towerWars.domain.mapevent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * One pending occurrence of a registered {@link MapEventType} in a match.
 *
 * @param warningTick game tick at which the warning hook fires (negative disables warnings)
 * @param impactTick  game tick at which the impact hook fires
 * @param params      resolved target/event parameters produced by {@link TargetSelector}
 */
public record ScheduledEvent(
        String typeId,
        int warningTick,
        int impactTick,
        Map<String, Object> params) {

    public ScheduledEvent {
        if (typeId == null || typeId.isBlank()) throw new IllegalArgumentException("typeId must not be blank");
        typeId = typeId.trim().toLowerCase(Locale.ROOT);
        params = params == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(params));
    }

    /** True once the warning tick has been reached (the due tick itself is due). */
    public boolean isWarningDue(int currentTick) {
        return warningTick >= 0 && currentTick >= warningTick;
    }

    /** True once the impact tick has been reached (the due tick itself is due). */
    public boolean isImpactDue(int currentTick) {
        return currentTick >= impactTick;
    }

    /** Typed access to a parameter produced by the target selector. */
    public <T> T param(String key, Class<T> type) {
        Object value = params.get(key);
        return type != null && type.isInstance(value) ? type.cast(value) : null;
    }
}
