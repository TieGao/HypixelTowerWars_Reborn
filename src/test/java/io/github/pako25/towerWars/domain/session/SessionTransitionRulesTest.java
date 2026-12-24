package io.github.pako25.towerWars.domain.session;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SessionTransitionRulesTest {

    /** Full expected 7x7 transition matrix (rows = from, columns = to). */
    private static final Map<SessionState, Set<SessionState>> EXPECTED = new EnumMap<>(SessionState.class);

    static {
        for (SessionState state : SessionState.values()) {
            EXPECTED.put(state, EnumSet.of(state, SessionState.IDLE));
        }
        EXPECTED.get(SessionState.IDLE).addAll(EnumSet.of(SessionState.QUEUED, SessionState.EDITING));
        EXPECTED.get(SessionState.QUEUED).addAll(EnumSet.of(SessionState.PREPARING, SessionState.PLAYING));
        EXPECTED.get(SessionState.PREPARING).add(SessionState.PLAYING);
        EXPECTED.get(SessionState.PLAYING).addAll(EnumSet.of(SessionState.SPECTATING, SessionState.RECONNECT_GRACE));
        EXPECTED.get(SessionState.RECONNECT_GRACE).add(SessionState.PLAYING);
    }

    @Test
    void fullTransitionMatrixMatchesContract() {
        for (SessionState from : SessionState.values()) {
            for (SessionState to : SessionState.values()) {
                boolean expected = EXPECTED.get(from).contains(to);
                assertEquals(expected, SessionTransitionRules.canTransition(from, to),
                        "transition " + from + " -> " + to);
                assertEquals(EXPECTED.get(from), SessionTransitionRules.targetsFrom(from),
                        "target set for " + from);
                if (expected) {
                    assertEquals(to, SessionTransitionRules.requireTransition(from, to));
                } else {
                    IllegalStateException ex = assertThrows(IllegalStateException.class,
                            () -> SessionTransitionRules.requireTransition(from, to),
                            "transition " + from + " -> " + to + " must be rejected");
                    assertTrue(ex.getMessage().contains(from + " -> " + to));
                }
            }
        }
    }

    @Test
    void impossibleCrossSessionTransitionsAreRejected() {
        assertFalse(SessionTransitionRules.canTransition(SessionState.EDITING, SessionState.QUEUED));
        assertFalse(SessionTransitionRules.canTransition(SessionState.SPECTATING, SessionState.PLAYING));
        assertFalse(SessionTransitionRules.canTransition(SessionState.PLAYING, SessionState.QUEUED));
        assertFalse(SessionTransitionRules.canTransition(SessionState.RECONNECT_GRACE, SessionState.SPECTATING));
        assertFalse(SessionTransitionRules.canTransition(SessionState.QUEUED, SessionState.EDITING));
    }

    @Test
    void everySessionCanBeReleasedToIdle() {
        for (SessionState from : SessionState.values()) {
            assertTrue(SessionTransitionRules.canTransition(from, SessionState.IDLE));
            assertEquals(SessionScope.EMPTY,
                    SessionTransitionRules.requireTransition(from, SessionState.IDLE,
                            SessionScope.forMatch(UUID.randomUUID(), "lane-1", "arena"),
                            SessionScope.EMPTY));
        }
    }

    @Test
    void matchBoundStatesRequireMatchIdAndCannotSwitchMatches() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        SessionScope firstScope = SessionScope.forMatch(first, "lane-1", "arena");
        SessionScope secondScope = SessionScope.forMatch(second, "lane-2", "arena");

        assertThrows(IllegalArgumentException.class, () -> SessionTransitionRules.requireTransition(
                SessionState.PREPARING, SessionState.PLAYING, firstScope, SessionScope.forQueue("arena")));
        assertThrows(IllegalStateException.class, () -> SessionTransitionRules.requireTransition(
                SessionState.RECONNECT_GRACE, SessionState.PLAYING, firstScope, secondScope));
        assertEquals(firstScope, SessionTransitionRules.requireTransition(
                SessionState.RECONNECT_GRACE, SessionState.PLAYING, firstScope, firstScope));
        assertThrows(IllegalArgumentException.class, () -> SessionTransitionRules.requireTransition(
                SessionState.PLAYING, SessionState.IDLE, firstScope, firstScope));
        assertThrows(IllegalArgumentException.class, () -> SessionTransitionRules.requireTransition(
                SessionState.IDLE, SessionState.QUEUED, SessionScope.EMPTY,
                SessionScope.forMatch(UUID.randomUUID(), "lane-1", "arena")));
    }

    @Test
    void scopeFactoryEnforcesInvariants() {
        assertEquals(SessionScope.EMPTY, SessionScope.EMPTY);
        assertThrows(IllegalArgumentException.class, () -> new SessionScope(null, "lane-1", null));
        assertThrows(IllegalArgumentException.class, () -> SessionScope.forMatch(null, "lane-1", "arena"));
        assertTrue(SessionScope.forMatch(firstMatch(), "lane-1", "arena")
                .matches(SessionScope.forMatch(firstMatch(), "lane-2", "arena")));
        assertFalse(SessionScope.forQueue("arena").matches(SessionScope.forQueue("other")));
    }

    private static UUID firstMatch() {
        return UUID.fromString("11111111-1111-1111-1111-111111111111");
    }
}
