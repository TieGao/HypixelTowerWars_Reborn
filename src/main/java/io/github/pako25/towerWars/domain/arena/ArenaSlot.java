package io.github.pako25.towerWars.domain.arena;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One playable world slot of an arena template.
 *
 * <p>The template id is the arena yml/config name ({@code arena_battlehold}).
 * A slot is the concrete world that can host one running match. The default
 * configuration has one slot whose id equals the template id and whose world is
 * the legacy {@code worldName}; additional slots can be declared under
 * {@code slots:} so two matches of the same template can run concurrently in
 * separate worlds.</p>
 */
public record ArenaSlot(String slotId, String templateId, String worldName) {

    private static final Pattern ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    public ArenaSlot {
        slotId = requireId(slotId, "slotId");
        templateId = requireId(templateId, "templateId");
        worldName = Objects.requireNonNull(worldName, "worldName").trim();
        if (worldName.isEmpty()) {
            throw new IllegalArgumentException("worldName must not be blank");
        }
    }

    /** Globally unique key for this template + slot pair. */
    public String key() {
        return templateId + ":" + slotId;
    }

    private static String requireId(String value, String field) {
        if (value == null || !ID_PATTERN.matcher(value.trim()).matches()) {
            throw new IllegalArgumentException(field + " must match " + ID_PATTERN.pattern());
        }
        return value.trim();
    }
}
