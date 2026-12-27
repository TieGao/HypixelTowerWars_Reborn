package io.github.pako25.towerWars.api;

import io.github.pako25.towerWars.api.event.TowerWarsGameEndEvent;
import io.github.pako25.towerWars.api.event.TowerWarsGameStartEvent;
import io.github.pako25.towerWars.api.event.TowerWarsLaneEliminatedEvent;
import io.github.pako25.towerWars.api.event.TowerWarsMobSummonEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPartyCreateEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPartyDisbandEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPlayerJoinQueueEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectExpireEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectRestoreEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectStartEvent;
import io.github.pako25.towerWars.api.event.TowerWarsSkillCastEvent;
import io.github.pako25.towerWars.api.event.TowerWarsSkillSelectEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerPlaceEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerSellEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerUpgradeEvent;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ApiEventTest {

    private static final UUID PLAYER = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private static final UUID MATCH = UUID.randomUUID();
    private static final UUID LANE = UUID.randomUUID();
    private static final UUID PARTY = UUID.randomUUID();

    @Test
    void joinQueueEventCarriesQueueContextAndIsCancellable() {
        TowerWarsPlayerJoinQueueEvent event = new TowerWarsPlayerJoinQueueEvent(
                PLAYER, "arena1", GameMode.TEAM, 2, 3, 12);
        assertEquals(PLAYER, event.getPlayerId());
        assertEquals("arena1", event.getArenaName());
        assertEquals(GameMode.TEAM, event.getMode());
        assertEquals(2, event.getTeamSize());
        assertEquals(3, event.getPlayersInQueueBefore());
        assertEquals(12, event.getMaxPlayers());
        assertFalse(event.isCancelled());
        event.setCancelled(true);
        assertTrue(event.isCancelled());
        event.setCancelled(false);
        assertFalse(event.isCancelled());
    }

    @Test
    void towerPlaceEventCarriesPlacementDetails() {
        TowerWarsTowerPlaceEvent event = new TowerWarsTowerPlaceEvent(PLAYER, MATCH, "arena1", LANE,
                "ARCHER", 2, 0, 120, "arena_world", 10, 64, 20, 4, 60);
        assertEquals(PLAYER, event.getPlayerId());
        assertEquals(MATCH, event.getMatchId());
        assertEquals("arena1", event.getArenaName());
        assertEquals(LANE, event.getLaneId());
        assertEquals("ARCHER", event.getTowerType());
        assertEquals(2, event.getLevel());
        assertEquals(0, event.getPrestige());
        assertEquals(120, event.getCost());
        assertEquals("arena_world", event.getWorldName());
        assertEquals(10, event.getX());
        assertEquals(64, event.getY());
        assertEquals(20, event.getZ());
        assertEquals(4, event.getTowersPlacedBefore());
        assertEquals(60, event.getMaxTowers());
        assertFalse(event.isCancelled());
    }

    @Test
    void towerUpgradeEventCoversLevelAndPrestigeUpgrades() {
        TowerWarsTowerUpgradeEvent level = new TowerWarsTowerUpgradeEvent(PLAYER, MATCH, "arena1", LANE,
                "ARCHER", TowerUpgradeKind.LEVEL, 1, 0, 2, 0, 80, "arena_world", 10, 64, 20);
        assertEquals(TowerUpgradeKind.LEVEL, level.getKind());
        assertEquals(1, level.getCurrentLevel());
        assertEquals(2, level.getNewLevel());
        assertEquals(0, level.getCurrentPrestige());
        assertEquals(0, level.getNewPrestige());
        assertEquals(80, level.getCost());

        TowerWarsTowerUpgradeEvent prestige = new TowerWarsTowerUpgradeEvent(PLAYER, MATCH, "arena1", LANE,
                "ARCHER", TowerUpgradeKind.PRESTIGE, 3, 0, 4, 2, 300, "arena_world", 10, 64, 20);
        assertEquals(TowerUpgradeKind.PRESTIGE, prestige.getKind());
        assertEquals(3, prestige.getCurrentLevel());
        assertEquals(4, prestige.getNewLevel());
        assertEquals(2, prestige.getNewPrestige());
        assertEquals(300, prestige.getCost());
        assertFalse(prestige.isCancelled());
    }

    @Test
    void towerSellEventCarriesRefundAndPosition() {
        TowerWarsTowerSellEvent event = new TowerWarsTowerSellEvent(PLAYER, MATCH, "arena1", LANE,
                "ARCHER", 2, 0, 120, 96, "arena_world", 10, 64, 20);
        assertEquals(120, event.getOriginalCost());
        assertEquals(96, event.getRefund());
        assertEquals(2, event.getLevel());
        assertEquals("ARCHER", event.getTowerType());
        assertEquals(10, event.getX());
        assertEquals(64, event.getY());
        assertEquals(20, event.getZ());
        assertFalse(event.isCancelled());
    }

    @Test
    void summonEventCarriesEconomyDetails() {
        TowerWarsMobSummonEvent event = new TowerWarsMobSummonEvent(PLAYER, MATCH, "arena1", LANE,
                "ZOMBIE", 25, 5);
        assertEquals(PLAYER, event.getPlayerId());
        assertEquals(MATCH, event.getMatchId());
        assertEquals("arena1", event.getArenaName());
        assertEquals(LANE, event.getLaneId());
        assertEquals("ZOMBIE", event.getMobType());
        assertEquals(25, event.getCost());
        assertEquals(5, event.getIncome());
        assertFalse(event.isCancelled());
    }

    @Test
    void skillSelectEventAllowsLobbyContextWithoutMatchOrLane() {
        TowerWarsSkillSelectEvent lobby = new TowerWarsSkillSelectEvent(PLAYER, null, "arena1", null,
                "fireball", "portal");
        assertNull(lobby.getMatchId());
        assertEquals("arena1", lobby.getArenaName());
        assertNull(lobby.getLaneId());
        assertEquals("fireball", lobby.getPreviousSkillId());
        assertEquals("portal", lobby.getNewSkillId());

        TowerWarsSkillSelectEvent preparation = new TowerWarsSkillSelectEvent(PLAYER, MATCH, "arena1", LANE,
                "fireball", "overcharge");
        assertEquals(MATCH, preparation.getMatchId());
        assertEquals(LANE, preparation.getLaneId());
        assertFalse(preparation.isCancelled());
    }

    @Test
    void skillCastEventCarriesSkillAndCooldown() {
        TowerWarsSkillCastEvent event = new TowerWarsSkillCastEvent(PLAYER, MATCH, "arena1", LANE,
                "fireball", 20);
        assertEquals(PLAYER, event.getPlayerId());
        assertEquals(MATCH, event.getMatchId());
        assertEquals("arena1", event.getArenaName());
        assertEquals(LANE, event.getLaneId());
        assertEquals("fireball", event.getSkillId());
        assertEquals(20, event.getCooldownSeconds());
        assertFalse(event.isCancelled());
    }

    @Test
    void gameStartEventCopiesLanesAndDerivesPlayerIds() {
        TowerSnapshot tower = new TowerSnapshot("ARCHER", 1, 0, 100, 0, 0, 0, "w", 1, 2, 3);
        LaneSnapshot laneA = new LaneSnapshot(LANE, 0, "red", List.of(PLAYER), false, true, 10,
                75, 5, 60, 0, 10, 0, 10, List.of(tower));
        LaneSnapshot laneB = new LaneSnapshot(UUID.randomUUID(), 1, "blue", List.of(OTHER), false, true, 10,
                75, 5, 60, 0, 10, 0, 10, List.of());
        List<LaneSnapshot> mutable = new ArrayList<>(List.of(laneA, laneB));
        TowerWarsGameStartEvent event = new TowerWarsGameStartEvent(MATCH, "arena1", GameMode.SOLO, 1, mutable);
        mutable.clear();

        assertEquals(MATCH, event.getMatchId());
        assertEquals("arena1", event.getArenaName());
        assertEquals(GameMode.SOLO, event.getMode());
        assertEquals(1, event.getTeamSize());
        assertEquals(2, event.getLanes().size());
        assertEquals(List.of(PLAYER, OTHER), event.getPlayerIds());
        assertThrows(UnsupportedOperationException.class, () -> event.getLanes().clear());
        assertThrows(UnsupportedOperationException.class, () -> event.getPlayerIds().clear());
    }

    @Test
    void gameEndEventCarriesResultAndIsNotCancellable() {
        TowerWarsGameEndEvent event = new TowerWarsGameEndEvent(MATCH, "arena1", GameMode.TEAM,
                MatchEndReason.LAST_LANE_STANDING, true, LANE, List.of(PLAYER, OTHER), 2);
        assertEquals(MATCH, event.getMatchId());
        assertEquals("arena1", event.getArenaName());
        assertEquals(GameMode.TEAM, event.getMode());
        assertEquals(MatchEndReason.LAST_LANE_STANDING, event.getReason());
        assertTrue(event.isRanked());
        assertEquals(LANE, event.getWinnerLaneId());
        assertEquals(List.of(PLAYER, OTHER), event.getWinnerPlayerIds());
        assertEquals(2, event.getEliminations());
        assertFalse(Cancellable.class.isAssignableFrom(event.getClass()));

        TowerWarsGameEndEvent timeout = new TowerWarsGameEndEvent(MATCH, "arena1", GameMode.SOLO,
                MatchEndReason.TIMEOUT, true, null, List.of(), 0);
        assertNull(timeout.getWinnerLaneId());
        assertTrue(timeout.getWinnerPlayerIds().isEmpty());
        assertTrue(timeout.isRanked());
    }

    @Test
    void laneEliminatedEventCarriesEliminationSummary() {
        TowerWarsLaneEliminatedEvent event = new TowerWarsLaneEliminatedEvent(MATCH, "arena1", LANE, 3,
                "dark_aqua", List.of(PLAYER), 2);
        assertEquals(MATCH, event.getMatchId());
        assertEquals("arena1", event.getArenaName());
        assertEquals(LANE, event.getLaneId());
        assertEquals(3, event.getLaneIndex());
        assertEquals("dark_aqua", event.getColor());
        assertEquals(List.of(PLAYER), event.getEliminatedPlayerIds());
        assertEquals(2, event.getRemainingLanes());
        assertFalse(Cancellable.class.isAssignableFrom(event.getClass()));
    }

    @Test
    void partyEventsCopyMemberLists() {
        List<UUID> mutableMembers = new ArrayList<>(List.of(PLAYER, OTHER));
        TowerWarsPartyCreateEvent created = new TowerWarsPartyCreateEvent(PARTY, PLAYER, mutableMembers);
        mutableMembers.clear();
        assertEquals(PARTY, created.getPartyId());
        assertEquals(PLAYER, created.getLeaderId());
        assertEquals(List.of(PLAYER, OTHER), created.getMemberIds());
        assertThrows(UnsupportedOperationException.class, () -> created.getMemberIds().clear());

        List<UUID> mutableFormer = new ArrayList<>(List.of(OTHER, PLAYER));
        TowerWarsPartyDisbandEvent disbanded = new TowerWarsPartyDisbandEvent(PARTY, OTHER, mutableFormer,
                PartyDisbandCause.DISBANDED);
        mutableFormer.clear();
        assertEquals(PARTY, disbanded.getPartyId());
        assertEquals(OTHER, disbanded.getLeaderId());
        assertEquals(List.of(OTHER, PLAYER), disbanded.getFormerMemberIds());
        assertEquals(PartyDisbandCause.DISBANDED, disbanded.getCause());
        assertFalse(Cancellable.class.isAssignableFrom(disbanded.getClass()));
    }

    @Test
    void reconnectEventsCarryMatchLaneAndTiming() {
        TowerWarsReconnectStartEvent start = new TowerWarsReconnectStartEvent(PLAYER, MATCH, LANE, 300, 6000L);
        assertEquals(PLAYER, start.getPlayerId());
        assertEquals(MATCH, start.getMatchId());
        assertEquals(LANE, start.getLaneId());
        assertEquals(300, start.getGraceSeconds());
        assertEquals(6000L, start.getExpiresAtTick());

        TowerWarsReconnectRestoreEvent restore = new TowerWarsReconnectRestoreEvent(PLAYER, MATCH, LANE, 250);
        assertEquals(250, restore.getSecondsLeft());
        assertEquals(PLAYER, restore.getPlayerId());
        assertEquals(MATCH, restore.getMatchId());
        assertEquals(LANE, restore.getLaneId());

        TowerWarsReconnectExpireEvent expire = new TowerWarsReconnectExpireEvent(PLAYER, MATCH, LANE);
        assertEquals(PLAYER, expire.getPlayerId());
        assertEquals(MATCH, expire.getMatchId());
        assertEquals(LANE, expire.getLaneId());
        assertFalse(Cancellable.class.isAssignableFrom(start.getClass()));
        assertFalse(Cancellable.class.isAssignableFrom(restore.getClass()));
        assertFalse(Cancellable.class.isAssignableFrom(expire.getClass()));
    }

    @Test
    void everyEventExposesStableHandlerLists() {
        List<Event> events = List.of(
                new TowerWarsPlayerJoinQueueEvent(PLAYER, "a", GameMode.SOLO, 1, 0, 6),
                new TowerWarsGameStartEvent(MATCH, "a", GameMode.SOLO, 1, List.of()),
                new TowerWarsGameEndEvent(MATCH, "a", GameMode.SOLO, MatchEndReason.TIMEOUT, true, null, List.of(), 0),
                new TowerWarsLaneEliminatedEvent(MATCH, "a", LANE, 0, "red", List.of(PLAYER), 0),
                new TowerWarsTowerPlaceEvent(PLAYER, MATCH, "a", LANE, "ARCHER", 1, 0, 100, "w", 0, 0, 0, 0, 60),
                new TowerWarsTowerUpgradeEvent(PLAYER, MATCH, "a", LANE, "ARCHER", TowerUpgradeKind.LEVEL,
                        1, 0, 2, 0, 50, "w", 0, 0, 0),
                new TowerWarsTowerSellEvent(PLAYER, MATCH, "a", LANE, "ARCHER", 1, 0, 100, 80, "w", 0, 0, 0),
                new TowerWarsMobSummonEvent(PLAYER, MATCH, "a", LANE, "ZOMBIE", 10, 2),
                new TowerWarsSkillSelectEvent(PLAYER, MATCH, "a", LANE, "fireball", "portal"),
                new TowerWarsSkillCastEvent(PLAYER, MATCH, "a", LANE, "fireball", 20),
                new TowerWarsPartyCreateEvent(PARTY, PLAYER, List.of(PLAYER, OTHER)),
                new TowerWarsPartyDisbandEvent(PARTY, PLAYER, List.of(PLAYER, OTHER), PartyDisbandCause.MEMBER_LEFT),
                new TowerWarsReconnectStartEvent(PLAYER, MATCH, LANE, 300, 1L),
                new TowerWarsReconnectRestoreEvent(PLAYER, MATCH, LANE, 10),
                new TowerWarsReconnectExpireEvent(PLAYER, MATCH, LANE));

        for (Event event : events) {
            HandlerList handlers = event.getHandlers();
            assertNotNull(handlers, event.getClass().getSimpleName());
            assertSame(handlers, event.getHandlers(), event.getClass().getSimpleName());
        }
        assertSame(TowerWarsPlayerJoinQueueEvent.getHandlerList(),
                events.get(0).getHandlers());
        assertSame(TowerWarsTowerPlaceEvent.getHandlerList(), events.get(4).getHandlers());
        assertSame(TowerWarsSkillCastEvent.getHandlerList(), events.get(9).getHandlers());
        assertSame(TowerWarsReconnectExpireEvent.getHandlerList(), events.get(14).getHandlers());
    }
}
