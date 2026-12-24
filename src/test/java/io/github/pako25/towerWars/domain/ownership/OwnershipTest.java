package io.github.pako25.towerWars.domain.ownership;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OwnershipTest {

    @Test
    void blockKeyIsImmutableWorldScopedAndRejectsBlankWorld() {
        BlockKey a = BlockKey.of("world", 10, 64, -20);
        BlockKey b = BlockKey.of("world", 10, 64, -20);
        BlockKey c = BlockKey.of("other_world", 10, 64, -20);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertEquals(10, a.x());
        assertThrows(IllegalArgumentException.class, () -> BlockKey.of(" ", 0, 0, 0));
    }

    @Test
    void entityOwnershipCarriesMatchAndKind() {
        EntityOwnership ownership = new EntityOwnership("match-1", "tower");
        assertTrue(ownership.ownedBy("match-1"));
        assertFalse(ownership.ownedBy("match-2"));
        assertTrue(ownership.isKind("tower"));
        assertThrows(IllegalArgumentException.class, () -> new EntityOwnership("", "mob"));
        assertThrows(IllegalArgumentException.class, () -> new EntityOwnership("match-1", ""));
    }

    @Test
    void pendingSpawnQueueDrainsOnlyDueRequests() {
        UUID match = UUID.randomUUID();
        UUID lane = UUID.randomUUID();
        PendingSpawnQueue queue = new PendingSpawnQueue();
        PendingSpawn early = new PendingSpawn(2, match, lane, "a", "mob");
        PendingSpawn later = new PendingSpawn(5, match, lane, "b", "mob");
        queue.add(early);
        queue.add(later);
        assertTrue(early.isDue(2));
        assertFalse(early.isDue(1));

        assertTrue(queue.drainDue(1).isEmpty());
        assertEquals(List.of(early), queue.drainDue(3));
        assertEquals(1, queue.size());
        assertEquals(List.of(later), queue.clear());
        assertEquals(0, queue.size());
    }

    @Test
    void pendingSpawnRequiresIdentity() {
        assertThrows(IllegalArgumentException.class,
                () -> new PendingSpawn(1, null, UUID.randomUUID(), "a", "mob"));
        assertThrows(IllegalArgumentException.class,
                () -> new PendingSpawn(1, UUID.randomUUID(), null, "a", "mob"));
    }
}
