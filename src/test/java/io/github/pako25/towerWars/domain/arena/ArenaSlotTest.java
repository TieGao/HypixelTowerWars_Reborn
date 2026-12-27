package io.github.pako25.towerWars.domain.arena;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ArenaSlotTest {

    @Test
    void legacyConfigResolvesToOneSlotNamedAfterTheTemplate() {
        List<ArenaSlot> slots = ArenaSlotCatalog.resolve("arena_flat", "world", null);
        assertEquals(List.of(new ArenaSlot("arena_flat", "arena_flat", "world")), slots);
        assertEquals("arena_flat:arena_flat", slots.get(0).key());
    }

    @Test
    void explicitSlotsResolveInConfigOrder() {
        List<ArenaSlot> slots = ArenaSlotCatalog.resolve("arena_flat", "world", List.of(
                Map.of("id", "main", "worldName", "world"),
                Map.of("id", "copy", "worldName", "world_copy")));
        assertEquals(2, slots.size());
        assertEquals("copy", slots.get(1).slotId());
        assertEquals("world_copy", slots.get(1).worldName());
    }

    @Test
    void malformedSlotsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ArenaSlotCatalog.resolve("arena_flat", "world", List.of("world_copy")));
        assertThrows(IllegalArgumentException.class,
                () -> ArenaSlotCatalog.resolve("arena_flat", "world", List.of(
                        Map.of("id", "same", "worldName", "world"),
                        Map.of("id", "same", "worldName", "world_copy"))));
        assertThrows(IllegalArgumentException.class,
                () -> ArenaSlotCatalog.resolve("arena_flat", " ", List.of()));
    }

    @Test
    void allocatorRunsTwoMatchesOnTheSameTemplateAndReleasesExpectedOwnerOnly() {
        ArenaSlotAllocator allocator = new ArenaSlotAllocator(List.of(
                new ArenaSlot("main", "arena_flat", "world"),
                new ArenaSlot("copy", "arena_flat", "world_copy"),
                new ArenaSlot("main", "arena_other", "other")));
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID stale = UUID.randomUUID();

        ArenaSlot slot1 = allocator.allocate("arena_flat");
        assertEquals("main", slot1.slotId());
        allocator.assign(slot1, first);

        ArenaSlot slot2 = allocator.allocate("arena_flat");
        assertEquals("copy", slot2.slotId());
        allocator.assign(slot2, second);
        assertNull(allocator.allocate("arena_flat"));
        assertEquals(2, allocator.occupiedCount("arena_flat"));

        // A stale cleanup must not free the slot now owned by a newer match.
        assertFalse(allocator.release(slot1, stale));
        assertTrue(allocator.isOccupied(slot1));
        assertTrue(allocator.release(slot1, first));
        assertEquals("main", allocator.allocate("arena_flat").slotId());
        assertThrows(IllegalStateException.class, () -> allocator.assign(slot2, stale));
    }
}
