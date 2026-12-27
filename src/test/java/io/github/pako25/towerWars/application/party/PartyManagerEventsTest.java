package io.github.pako25.towerWars.application.party;

import io.github.pako25.towerWars.api.PartyDisbandCause;
import io.github.pako25.towerWars.api.event.TowerWarsPartyCreateEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPartyDisbandEvent;
import io.github.pako25.towerWars.application.event.GameEvents;
import org.bukkit.event.Event;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-JVM party lifecycle event test. PartyManager's invite/accept/leave/kick/
 * disband paths never touch Bukkit, so the real business flow can be driven with
 * a recording event sink.
 */
class PartyManagerEventsTest {

    private final List<Event> events = new ArrayList<>();
    private PartyManager manager;

    @BeforeEach
    void setUp() {
        PartyManager.resetInstance();
        manager = PartyManager.getInstance();
        GameEvents.bind(events::add);
    }

    @AfterEach
    void tearDown() {
        GameEvents.bind(null);
        PartyManager.resetInstance();
    }

    @Test
    void inviteAloneDoesNotCreateAPartyUntilItIsAccepted() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        assertEquals(PartyManager.Result.OK, manager.invite(alice, bob));
        assertTrue(events.isEmpty(), "an invite must not fire a party-create event");
        assertFalse(manager.inParty(alice));
        assertFalse(manager.inParty(bob));

        assertEquals(PartyManager.Result.OK, manager.accept(bob));
        assertEquals(1, events.size());
        assertTrue(events.get(0) instanceof TowerWarsPartyCreateEvent);
        TowerWarsPartyCreateEvent created = (TowerWarsPartyCreateEvent) events.get(0);
        assertNotNull(created.getPartyId());
        assertEquals(alice, created.getLeaderId());
        assertEquals(List.of(alice, bob), created.getMemberIds());
        assertEquals(List.of(alice, bob), manager.getPartyMembers(bob));
    }

    @Test
    void leaderDisbandFiresDisbandEventWithAllFormerMembers() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        assertEquals(PartyManager.Result.OK, manager.invite(alice, bob));
        assertEquals(PartyManager.Result.OK, manager.accept(bob));
        String partyId = manager.partyIdOf(alice);
        events.clear();

        assertEquals(PartyManager.Result.OK, manager.disband(alice));

        assertEquals(1, events.size());
        assertTrue(events.get(0) instanceof TowerWarsPartyDisbandEvent);
        TowerWarsPartyDisbandEvent disbanded = (TowerWarsPartyDisbandEvent) events.get(0);
        assertEquals(UUID.fromString(partyId), disbanded.getPartyId());
        assertEquals(alice, disbanded.getLeaderId());
        assertEquals(List.of(alice, bob), disbanded.getFormerMemberIds());
        assertEquals(PartyDisbandCause.DISBANDED, disbanded.getCause());
        assertFalse(manager.inParty(alice));
        assertFalse(manager.inParty(bob));
    }

    @Test
    void memberLeavingATwoPlayerPartyDissolvesItWithMemberLeftCause() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        assertEquals(PartyManager.Result.OK, manager.invite(alice, bob));
        assertEquals(PartyManager.Result.OK, manager.accept(bob));
        String partyId = manager.partyIdOf(alice);
        events.clear();

        assertEquals(PartyManager.Result.OK, manager.leave(alice));

        assertEquals(1, events.size());
        TowerWarsPartyDisbandEvent disbanded = (TowerWarsPartyDisbandEvent) events.get(0);
        assertEquals(UUID.fromString(partyId), disbanded.getPartyId());
        assertEquals(alice, disbanded.getLeaderId());
        assertEquals(List.of(alice, bob), disbanded.getFormerMemberIds(),
                "former members must include the leaving player");
        assertEquals(PartyDisbandCause.MEMBER_LEFT, disbanded.getCause());
        assertFalse(manager.inParty(bob));
    }

    @Test
    void kickingTheLastPartnerDissolvesThePartyWithMemberKickedCause() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        assertEquals(PartyManager.Result.OK, manager.invite(alice, bob));
        assertEquals(PartyManager.Result.OK, manager.accept(bob));
        String partyId = manager.partyIdOf(alice);
        events.clear();

        assertEquals(PartyManager.Result.OK, manager.kick(alice, bob));

        assertEquals(1, events.size());
        TowerWarsPartyDisbandEvent disbanded = (TowerWarsPartyDisbandEvent) events.get(0);
        assertEquals(UUID.fromString(partyId), disbanded.getPartyId());
        assertEquals(alice, disbanded.getLeaderId());
        assertEquals(List.of(alice, bob), disbanded.getFormerMemberIds());
        assertEquals(PartyDisbandCause.MEMBER_KICKED, disbanded.getCause());
        assertFalse(manager.inParty(alice));
    }

    @Test
    void failedOperationsFireNoEvents() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        assertEquals(PartyManager.Result.NOT_IN_PARTY, manager.disband(alice));
        assertEquals(PartyManager.Result.NO_INVITE, manager.accept(bob));
        assertEquals(PartyManager.Result.OK, manager.invite(alice, bob));
        assertEquals(PartyManager.Result.OK, manager.accept(bob));
        events.clear();

        assertEquals(PartyManager.Result.NOT_LEADER, manager.disband(bob));
        assertEquals(PartyManager.Result.NOT_LEADER, manager.kick(bob, alice));
        assertEquals(PartyManager.Result.TARGET_NOT_IN_PARTY, manager.kick(alice, UUID.randomUUID()));
        assertTrue(events.isEmpty(), "failed party operations must not fire lifecycle events");
        assertTrue(manager.inParty(alice));
        assertTrue(manager.inParty(bob));
    }
}
