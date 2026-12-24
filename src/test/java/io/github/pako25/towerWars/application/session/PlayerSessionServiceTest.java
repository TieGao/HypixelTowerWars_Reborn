package io.github.pako25.towerWars.application.session;

import io.github.pako25.towerWars.domain.session.SessionState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlayerSessionServiceTest {

    private record Participant(UUID id, SessionState state) implements SessionParticipant {
    }

    @Test
    void registrationsAreKeyedByUuidAndRejectDuplicates() {
        PlayerSessionService<Participant, String> service = new PlayerSessionService<>();
        UUID id = UUID.randomUUID();
        Participant first = new Participant(id, SessionState.IDLE);
        Participant duplicate = new Participant(id, SessionState.QUEUED);
        Participant other = new Participant(UUID.randomUUID(), SessionState.PLAYING);

        assertTrue(service.register(first));
        assertFalse(service.register(duplicate));
        assertTrue(service.register(other));
        assertEquals(2, service.size());
        assertSame(first, service.get(id));
        assertThrows(UnsupportedOperationException.class, () -> service.all().clear());
        assertThrows(UnsupportedOperationException.class, () -> service.asMap().clear());
    }

    @Test
    void expectedValueRemovalNeverEvictsNewerSession() {
        PlayerSessionService<Participant, String> service = new PlayerSessionService<>();
        UUID id = UUID.randomUUID();
        Participant old = new Participant(id, SessionState.RECONNECT_GRACE);
        Participant current = new Participant(id, SessionState.IDLE);

        assertTrue(service.register(old));
        assertFalse(service.remove(id, current));
        assertSame(old, service.get(id));
        assertTrue(service.remove(id, old));
        assertNull(service.get(id));
    }

    @Test
    void expectedValueRemovalIsIdentityBasedEvenForEqualValues() {
        PlayerSessionService<Participant, String> service = new PlayerSessionService<>();
        UUID id = UUID.randomUUID();
        SessionState state = SessionState.IDLE;
        Participant registered = new Participant(id, state);
        Participant equalButStale = new Participant(id, state);

        assertEquals(registered, equalButStale);
        assertTrue(service.register(registered));
        assertFalse(service.remove(id, equalButStale));
        assertSame(registered, service.get(id));
    }

    @Test
    void pendingSnapshotsAreOwnedByTheServiceAndClearedOnClose() {
        PlayerSessionService<Participant, String> service = new PlayerSessionService<>();
        UUID id = UUID.randomUUID();
        service.putPendingSnapshot(id, "snapshot");
        service.putPendingSnapshot(null, "ignored");
        assertEquals(1, service.pendingSnapshotCount());
        assertEquals("snapshot", service.takePendingSnapshot(id));
        assertNull(service.takePendingSnapshot(id));

        service.putPendingSnapshot(id, "second");
        service.register(new Participant(id, SessionState.PLAYING));
        assertEquals(1, service.countActive(p -> p.state()));
        service.clear();
        assertEquals(0, service.size());
        assertEquals(0, service.pendingSnapshotCount());
    }

    @Test
    void snapshotIsSafeToIterateWhileRemoving() {
        PlayerSessionService<Participant, String> service = new PlayerSessionService<>();
        for (int i = 0; i < 3; i++) {
            service.register(new Participant(UUID.randomUUID(), SessionState.QUEUED));
        }
        int removed = 0;
        for (Participant participant : new ArrayList<>(service.snapshot())) {
            if (service.remove(participant.id()) != null) removed++;
        }
        assertEquals(3, removed);
        assertEquals(0, service.size());
    }
}
