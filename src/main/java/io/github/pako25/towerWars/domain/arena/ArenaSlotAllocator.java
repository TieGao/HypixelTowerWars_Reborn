package io.github.pako25.towerWars.domain.arena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure slot occupancy table for arena templates.
 *
 * <p>Each {@link ArenaSlot} can host at most one match. Allocation is first-fit
 * in configuration order and assignment is explicit, so the game registry can
 * keep its own match-id map while this class remains testable without Bukkit.</p>
 */
public final class ArenaSlotAllocator {

    private final Map<String, ArenaSlot> slotsByKey = new LinkedHashMap<>();
    private final Map<String, UUID> owners = new LinkedHashMap<>();

    public ArenaSlotAllocator(Collection<ArenaSlot> slots) {
        Objects.requireNonNull(slots, "slots");
        for (ArenaSlot slot : slots) {
            Objects.requireNonNull(slot, "slot");
            if (slotsByKey.putIfAbsent(slot.key(), slot) != null) {
                throw new IllegalArgumentException("Duplicate arena slot key: " + slot.key());
            }
        }
    }

    /** First free slot of the template, or null when every slot is occupied. */
    public ArenaSlot allocate(String templateId) {
        for (ArenaSlot slot : slotsByKey.values()) {
            if (slot.templateId().equals(templateId) && !owners.containsKey(slot.key())) {
                return slot;
            }
        }
        return null;
    }

    public boolean isFree(String templateId) {
        return allocate(templateId) != null;
    }

    public boolean isOccupied(ArenaSlot slot) {
        return slot != null && owners.containsKey(slot.key());
    }

    /** Assigns a slot to a match; rejects a slot already owned by another match. */
    public void assign(ArenaSlot slot, UUID matchId) {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(matchId, "matchId");
        if (!slotsByKey.containsKey(slot.key())) {
            throw new IllegalArgumentException("Unknown arena slot: " + slot.key());
        }
        UUID previous = owners.putIfAbsent(slot.key(), matchId);
        if (previous != null && !previous.equals(matchId)) {
            throw new IllegalStateException("Arena slot " + slot.key() + " is already owned by " + previous);
        }
    }

    /** Releases only when the slot is still owned by the expected match. */
    public boolean release(ArenaSlot slot, UUID expectedMatchId) {
        if (slot == null || expectedMatchId == null) return false;
        return owners.remove(slot.key(), expectedMatchId);
    }

    public List<ArenaSlot> slotsFor(String templateId) {
        List<ArenaSlot> result = new ArrayList<>();
        for (ArenaSlot slot : slotsByKey.values()) {
            if (slot.templateId().equals(templateId)) result.add(slot);
        }
        return List.copyOf(result);
    }

    public List<ArenaSlot> allSlots() {
        return List.copyOf(slotsByKey.values());
    }

    public int occupiedCount(String templateId) {
        int count = 0;
        for (ArenaSlot slot : slotsByKey.values()) {
            if (slot.templateId().equals(templateId) && owners.containsKey(slot.key())) count++;
        }
        return count;
    }

    public void clear() {
        owners.clear();
    }
}
