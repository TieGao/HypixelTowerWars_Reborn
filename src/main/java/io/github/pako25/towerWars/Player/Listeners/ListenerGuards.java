package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.Player.TWPlayer;

/**
 * Single source of truth for the "is this player inside a plugin-managed
 * session?" checks used by the listeners in this package.
 *
 * <p>Before P0-02 every listener repeated its own combination of the
 * {@link TWPlayer} state booleans, so a state added to one listener silently
 * escaped the others — most visibly {@code isPreparing()}, which was missing
 * from the drop/pickup/hunger protection listeners. This class is deliberately
 * pure: it only reads state and never mutates the player or fires side effects,
 * so it stays safe to call from any listener.</p>
 *
 * <p>P1-01 replaces the underlying boolean bundle with a single
 * {@code PlayerSessionState} machine; until then these predicates are the only
 * place in the listener package that may spell the combination out.</p>
 */
final class ListenerGuards {

    private ListenerGuards() {
    }

    /**
     * True when the player is inside any plugin-managed session: queue lobby,
     * preparation phase, active game, post-elimination spectating, arena
     * editor or the reconnect grace.
     */
    static boolean isInAnySession(TWPlayer player) {
        return player != null && (player.isInGame()
                || player.isPreparing()
                || player.isInLobby()
                || player.isInEditor()
                || player.isSpectating()
                || player.isReconnecting());
    }

    /** True during the preparation phase or an active game. */
    static boolean isPreparationOrGame(TWPlayer player) {
        return player != null && (player.isPreparing() || player.isInGame());
    }

    /** True while the player waits in the queue lobby. */
    static boolean isInLobby(TWPlayer player) {
        return player != null && player.isInLobby();
    }

    /** True while the player is in the pre-match preparation phase. */
    static boolean isPreparing(TWPlayer player) {
        return player != null && player.isPreparing();
    }

    /** True while the player is in an active game. */
    static boolean isInGame(TWPlayer player) {
        return player != null && player.isInGame();
    }

    /** True while the player edits an arena. */
    static boolean isInEditor(TWPlayer player) {
        return player != null && player.isInEditor();
    }

    /** True while the player spectates an active game after elimination. */
    static boolean isSpectating(TWPlayer player) {
        return player != null && player.isSpectating();
    }
}
