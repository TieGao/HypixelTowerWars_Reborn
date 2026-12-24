package io.github.pako25.towerWars.content.mob;

import io.github.pako25.towerWars.domain.mob.AbilitySpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Pure in-memory record of effects emitted by {@link BuiltinAbilityHandlers}. */
public final class AbilityEffectLog {

    public record Entry(String abilityId, String trigger, String effect, Map<String, Object> params) {
        public Entry {
            params = AbilitySpec.copyMap(params);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void record(String abilityId, String trigger, String effect, Map<String, Object> params) {
        entries.add(new Entry(abilityId, trigger, effect, params));
    }

    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    public List<Entry> ofTrigger(String trigger) {
        return entries.stream().filter(e -> e.trigger().equals(trigger)).toList();
    }

    public List<Entry> ofAbility(String abilityId) {
        return entries.stream().filter(e -> e.abilityId().equals(abilityId)).toList();
    }

    public boolean contains(String effect) {
        return entries.stream().anyMatch(e -> e.effect().equals(effect));
    }

    public void clear() {
        entries.clear();
    }
}
