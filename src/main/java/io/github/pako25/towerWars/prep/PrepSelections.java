package io.github.pako25.towerWars.prep;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * One viewer's selections inside the preparation room.
 *
 * <p>Pure data: the room keeps one of these per player and the container GUI
 * mutates them. Nothing here touches Bukkit so the merge rules can be tested
 * on a plain JVM.</p>
 */
public final class PrepSelections {

    /** Lane index chosen by the player, or -1 for "let the match decide". */
    private int lane = -1;
    /** Skill id chosen by the player, or null to keep the saved skill. */
    private String skillId;

    public int lane() {
        return lane;
    }

    public void setLane(int lane) {
        this.lane = lane;
    }

    public String skillId() {
        return skillId;
    }

    public void setSkillId(String skillId) {
        this.skillId = skillId;
    }

    /** Immutable snapshot used by tests and by the match start. */
    public record Snapshot(int lane, String skillId) {
    }

    public Snapshot snapshot() {
        return new Snapshot(lane, skillId);
    }

    /** Per-player selection map keyed by player id, preserving join order. */
    public static final class Map2 {
        private final Map<UUID, PrepSelections> values = new LinkedHashMap<>();

        public PrepSelections of(UUID id) {
            return values.computeIfAbsent(id, ignored -> new PrepSelections());
        }

        public boolean has(UUID id) {
            return values.containsKey(id);
        }

        public void remove(UUID id) {
            values.remove(id);
        }

        public Map<UUID, PrepSelections> view() {
            return java.util.Collections.unmodifiableMap(values);
        }

        public void clear() {
            values.clear();
        }
    }
}
