package io.github.pako25.towerWars.companion;

/** Pure rule deciding when a companion-filled match has no real players left. */
public final class CompanionMatchRules {

    private CompanionMatchRules() {
    }

    /**
     * @param hasHeadlessLanes       at least one lane is a companion lane
     * @param hasOnlinePlayingHuman  at least one real player is online and PLAYING
     * @param matchEnding            the match is already being torn down
     * @param cancelled              the match was cancelled on plugin disable
     * @return true when companion lanes must not keep the match alive any more
     */
    public static boolean shouldCloseMatch(boolean hasHeadlessLanes,
                                           boolean hasOnlinePlayingHuman,
                                           boolean matchEnding,
                                           boolean cancelled) {
        return !matchEnding && !cancelled && hasHeadlessLanes && !hasOnlinePlayingHuman;
    }
}
