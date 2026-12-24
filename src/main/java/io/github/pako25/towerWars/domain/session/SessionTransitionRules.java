package io.github.pako25.towerWars.domain.session;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Pure, static transition rules for {@link SessionState}.
 *
 * <p>Every non-idle session can be released directly back to {@link
 * SessionState#IDLE} (quit, admin abort, plugin disable, failed start), but
 * cross-session jumps are forbidden: a player cannot move from the editor into
 * a queue, from a queue into another arena, or from spectating back into
 * playing without first being released to idle. A transition to the same state
 * is an idempotent no-op so legacy setters remain safe.</p>
 */
public final class SessionTransitionRules {

    private static final Map<SessionState, Set<SessionState>> ALLOWED = new EnumMap<>(SessionState.class);

    static {
        for (SessionState state : SessionState.values()) {
            ALLOWED.put(state, EnumSet.of(state, SessionState.IDLE));
        }
        ALLOWED.get(SessionState.IDLE).add(SessionState.QUEUED);
        ALLOWED.get(SessionState.IDLE).add(SessionState.EDITING);

        ALLOWED.get(SessionState.QUEUED).add(SessionState.PREPARING);
        ALLOWED.get(SessionState.QUEUED).add(SessionState.PLAYING);

        ALLOWED.get(SessionState.PREPARING).add(SessionState.PLAYING);

        ALLOWED.get(SessionState.PLAYING).add(SessionState.SPECTATING);
        ALLOWED.get(SessionState.PLAYING).add(SessionState.RECONNECT_GRACE);

        ALLOWED.get(SessionState.RECONNECT_GRACE).add(SessionState.PLAYING);

        for (Set<SessionState> targets : ALLOWED.values()) {
            targets.add(SessionState.IDLE);
        }
    }

    private SessionTransitionRules() {
    }

    /** True when {@code from -> to} is an allowed (or idempotent) transition. */
    public static boolean canTransition(SessionState from, SessionState to) {
        if (from == null || to == null) return false;
        return ALLOWED.get(from).contains(to);
    }

    /** Unmodifiable view of the allowed target states for one source state. */
    public static Set<SessionState> targetsFrom(SessionState from) {
        if (from == null) return Set.of();
        return Set.copyOf(ALLOWED.get(from));
    }

    /** Returns {@code to} when the transition is legal, otherwise throws. */
    public static SessionState requireTransition(SessionState from, SessionState to) {
        if (!canTransition(from, to)) {
            throw new IllegalStateException("Illegal session state transition: " + from + " -> " + to);
        }
        return to;
    }

    /**
     * Validates both the state transition and the scope carried by it.
     *
     * @return the validated scope for the new state
     */
    public static SessionScope requireTransition(SessionState from, SessionState to,
                                                 SessionScope currentScope, SessionScope nextScope) {
        requireTransition(from, to);
        SessionScope oldScope = currentScope == null ? SessionScope.EMPTY : currentScope;
        SessionScope scope = nextScope == null ? SessionScope.EMPTY : nextScope;
        if (to == SessionState.IDLE) {
            if (scope != SessionScope.EMPTY && !scope.equals(SessionScope.EMPTY)) {
                throw new IllegalArgumentException("IDLE sessions cannot carry a scope: " + scope);
            }
            return SessionScope.EMPTY;
        }
        if (to.isMatchBound() && scope.matchId() == null) {
            throw new IllegalArgumentException(to + " requires a matchId in its scope");
        }
        if ((to == SessionState.QUEUED || to == SessionState.EDITING) && scope.matchId() != null) {
            throw new IllegalArgumentException(to + " cannot carry a matchId in its scope");
        }
        if (oldScope.matchId() != null && scope.matchId() != null
                && !oldScope.matchId().equals(scope.matchId())) {
            throw new IllegalStateException("Cannot switch matches without releasing the session first: "
                    + oldScope.matchId() + " -> " + scope.matchId());
        }
        return scope;
    }
}
