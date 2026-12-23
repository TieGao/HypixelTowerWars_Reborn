package io.github.pako25.towerWars.GameManagment;

/**
 * Pure rules for the post-elimination spectator mode.
 *
 * <p>In a multiplayer match an eliminated lane's players stay in the game as
 * spectators while the fight goes on. Two situations deliberately do NOT enter
 * spectator mode:</p>
 * <ul>
 *   <li><b>Final elimination:</b> when only one other lane is left, that lane
 *       wins immediately ({@code Game.trackDied -> gameEnd}). There is nothing
 *       left to watch, so both sides return to the lobby right away (this also
 *       keeps the old final-two behaviour unchanged).</li>
 *   <li><b>Match teardown:</b> stalemate time-ups, {@code /towerwars leave}
 *       and plugin cancellation tear tracks down in bulk. Players affected by
 *       those paths return to the lobby instead of being parked in spectator
 *       mode.</li>
 * </ul>
 *
 * <p>Kept free of Bukkit types so the eligibility rule can be unit tested.</p>
 */
public final class SpectatorRules {

    private SpectatorRules() {
    }

    /**
     * Whether an eliminated lane's members should enter spectator mode.
     *
     * @param otherAliveTracks alive lanes other than the one just eliminated
     * @param matchEnding      the game is already ending / being torn down
     * @param cancelled        the game was cancelled (plugin disable)
     * @return true only when the match genuinely continues without this lane
     */
    public static boolean shouldSpectate(int otherAliveTracks, boolean matchEnding, boolean cancelled) {
        if (matchEnding || cancelled) return false;
        return otherAliveTracks >= 2;
    }
}
