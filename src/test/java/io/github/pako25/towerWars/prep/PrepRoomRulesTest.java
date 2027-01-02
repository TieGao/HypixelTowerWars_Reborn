package io.github.pako25.towerWars.prep;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Pure rules of the merged preparation room (no Bukkit needed). */
class PrepRoomRulesTest {

    @Test
    void companionsAreClampedToFreeLanesAndProductLimit() {
        assertEquals(0, PrepRoomRules.clampCompanions(-3, 5));
        assertEquals(3, PrepRoomRules.clampCompanions(3, 5));
        assertEquals(5, PrepRoomRules.clampCompanions(9, 5));
        assertEquals(2, PrepRoomRules.clampCompanions(4, 2));
        assertEquals(0, PrepRoomRules.clampCompanions(4, 0));
    }

    @Test
    void laneCapacityIsRespected() {
        assertEquals(true, PrepRoomRules.canTakeLane(0, 6, List.of(), 1));
        assertEquals(false, PrepRoomRules.canTakeLane(0, 6, List.of(0), 1));
        assertEquals(true, PrepRoomRules.canTakeLane(0, 6, List.of(0), 2));
        assertEquals(false, PrepRoomRules.canTakeLane(0, 6, List.of(0, 0), 2));
        assertEquals(false, PrepRoomRules.canTakeLane(6, 6, List.of(), 1));
        assertEquals(false, PrepRoomRules.canTakeLane(-1, 6, List.of(), 1));
    }

    @Test
    void explicitPicksWinAndOthersAutoFill() {
        List<String> players = List.of("a", "b", "c");
        List<Integer> picks = List.of(2, -1, -1);
        List<List<String>> lanes = PrepRoomRules.assignLanes(players, picks, 4, 1);
        assertEquals(List.of("b"), lanes.get(0));
        assertEquals(List.of("c"), lanes.get(1));
        assertEquals(List.of("a"), lanes.get(2));
        assertEquals(List.of(), lanes.get(3));
    }

    @Test
    void duplicatePicksFallBackToFirstFreeLane() {
        List<String> players = List.of("a", "b");
        List<Integer> picks = List.of(0, 0);
        List<List<String>> lanes = PrepRoomRules.assignLanes(players, picks, 3, 1);
        assertEquals(List.of("a"), lanes.get(0));
        assertEquals(List.of("b"), lanes.get(1));
    }

    @Test
    void startRequiresAPlayerAndZeroSeconds() {
        assertFalse(PrepRoomRules.shouldStart(0, 0));
        assertFalse(PrepRoomRules.shouldStart(1, 5));
        assertTrue(PrepRoomRules.shouldStart(1, 0));
    }

    @Test
    void roomTracksPlayersAndCompanions() {
        PrepRoom room = new PrepRoom(6, 1, 30);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        room.addPlayer(a);
        room.addPlayer(b);
        assertEquals(2, room.playerCount());

        assertEquals(30, room.secondsLeft());
        // Not started while the countdown runs.
        for (int i = 0; i < 29; i++) assertFalse(room.tickSecond());
        assertTrue(room.tickSecond());

        // Two real lanes leave four free lanes for companions.
        assertTrue(room.pickLane(a, 0));
        assertTrue(room.pickLane(b, 1));
        assertEquals(4, room.freeLanes());
        assertEquals(4, room.setCompanions(9));
        assertEquals(3, room.removeCompanion());
        assertEquals(4, room.addCompanion());
    }

    @Test
    void pickedLanesBlockOtherPlayersInSolo() {
        PrepRoom room = new PrepRoom(6, 1, 30);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        room.addPlayer(a);
        room.addPlayer(b);
        assertTrue(room.pickLane(a, 2));
        assertFalse(room.pickLane(b, 2));
        assertTrue(room.pickLane(b, 3));
    }

    @Test
    void closedRoomIgnoresChanges() {
        PrepRoom room = new PrepRoom(6, 1, 5);
        UUID a = UUID.randomUUID();
        room.addPlayer(a);
        room.close();
        assertFalse(room.pickLane(a, 0));
        assertFalse(room.pickSkill(a, "FIREBALL"));
        assertFalse(room.tickSecond());
    }
}
