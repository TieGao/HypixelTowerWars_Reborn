package io.github.pako25.towerWars.domain.arena;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parses an arena's optional {@code slots:} section.
 *
 * <pre>
 * worldName: Battlehold            # legacy single-slot fallback
 * slots:
 *   - id: main
 *     worldName: Battlehold
 *   - id: copy
 *     worldName: Battlehold_copy
 * </pre>
 *
 * <p>When {@code slots} is absent or empty the legacy single slot is returned,
 * preserving all existing arena files. A malformed non-empty section fails
 * loudly so a typo cannot silently disable the second slot.</p>
 */
public final class ArenaSlotCatalog {

    private ArenaSlotCatalog() {
    }

    public static List<ArenaSlot> resolve(String templateId, String fallbackWorldName, List<?> rawSlots) {
        if (rawSlots == null || rawSlots.isEmpty()) {
            if (fallbackWorldName == null || fallbackWorldName.isBlank()) {
                throw new IllegalArgumentException("Arena '" + templateId + "' has no worldName and no slots");
            }
            return List.of(new ArenaSlot(templateId, templateId, fallbackWorldName));
        }

        List<ArenaSlot> slots = new ArrayList<>(rawSlots.size());
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < rawSlots.size(); i++) {
            Object raw = rawSlots.get(i);
            if (!(raw instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("Arena '" + templateId + "' slots[" + i
                        + "] must be a map with id and worldName");
            }
            Object idValue = map.get("id");
            Object worldValue = map.get("worldName");
            if (idValue == null || worldValue == null) {
                throw new IllegalArgumentException("Arena '" + templateId + "' slots[" + i
                        + "] must contain id and worldName");
            }
            String id = String.valueOf(idValue).trim();
            if (!ids.add(id)) {
                throw new IllegalArgumentException("Arena '" + templateId + "' has duplicate slot id '" + id + "'");
            }
            slots.add(new ArenaSlot(id, templateId, String.valueOf(worldValue)));
        }
        return List.copyOf(slots);
    }
}
