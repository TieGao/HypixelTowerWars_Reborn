package io.github.pako25.towerWars.application.match;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SpectatorServiceTest {

    private static final class Player {
        private final String name;

        private Player(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    @Test
    void enterAndLeaveMaintainBothDirections() {
        SpectatorService<Player> service = new SpectatorService<>();
        UUID matchA = UUID.randomUUID();
        Player p1 = new Player("p1");
        Player p2 = new Player("p2");

        assertTrue(service.enter(matchA, p1));
        assertTrue(service.enter(matchA, p2));
        assertTrue(service.enter(matchA, p1), "idempotent re-entry into the same match");
        assertEquals(2, service.size());
        assertEquals(1, service.matchCount());
        assertEquals(matchA, service.matchOf(p1));
        assertEquals(List.of(p1, p2), service.spectatorsOf(matchA));
        assertThrows(UnsupportedOperationException.class, () -> service.spectatorsOf(matchA).clear());

        assertEquals(matchA, service.leave(p1));
        assertNull(service.leave(p1));
        assertNull(service.matchOf(p1));
        assertEquals(List.of(p2), service.spectatorsOf(matchA));
        assertEquals(matchA, service.leave(p2));
        assertEquals(0, service.size());
        assertEquals(0, service.matchCount());
    }

    @Test
    void spectatorCannotBelongToTwoMatchesAtOnce() {
        SpectatorService<Player> service = new SpectatorService<>();
        UUID matchA = UUID.randomUUID();
        UUID matchB = UUID.randomUUID();
        Player p = new Player("p");
        assertTrue(service.enter(matchA, p));
        assertFalse(service.enter(matchB, p));
        assertEquals(matchA, service.matchOf(p));
        assertEquals(List.of(p), service.spectatorsOf(matchA));
        assertTrue(service.spectatorsOf(matchB).isEmpty());
    }

    @Test
    void releaseAllReturnsEverySpectatorOnceAndClearsReverseLinks() {
        SpectatorService<Player> service = new SpectatorService<>();
        UUID matchA = UUID.randomUUID();
        UUID matchB = UUID.randomUUID();
        Player p1 = new Player("p1");
        Player p2 = new Player("p2");
        Player p3 = new Player("p3");
        service.enter(matchA, p1);
        service.enter(matchA, p2);
        service.enter(matchB, p3);

        assertEquals(List.of(p1, p2), service.releaseAll(matchA));
        assertTrue(service.releaseAll(matchA).isEmpty());
        assertNull(service.matchOf(p1));
        assertNull(service.matchOf(p2));
        assertEquals(matchB, service.matchOf(p3));
        assertTrue(service.enter(matchA, p1), "released spectator can enter a new match");

        service.clear();
        assertEquals(0, service.size());
        assertNull(service.matchOf(p3));
    }

    @Test
    void nullInputsAreIgnored() {
        SpectatorService<Player> service = new SpectatorService<>();
        Player p = new Player("p");
        assertFalse(service.enter(null, p));
        assertFalse(service.enter(UUID.randomUUID(), null));
        assertNull(service.leave(null));
        assertNull(service.matchOf(null));
        assertTrue(service.spectatorsOf(null).isEmpty());
        assertTrue(service.releaseAll(null).isEmpty());
    }
}
