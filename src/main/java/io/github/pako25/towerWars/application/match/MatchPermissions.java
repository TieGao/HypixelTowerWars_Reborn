package io.github.pako25.towerWars.application.match;

import io.github.pako25.towerWars.domain.match.JoinSource;

import java.util.List;
import java.util.function.Predicate;

/**
 * Central permission constants and the unified join-permission policy.
 *
 * <p>{@code towerwars.play} is the base permission for every player-initiated
 * join path. Sign interaction additionally requires {@code towerwars.usesign},
 * so revoking {@code towerwars.play} consistently blocks signs, commands and
 * party joins. Internal callers bypass the permission gate explicitly via
 * {@link JoinSource#INTERNAL}.</p>
 */
public final class MatchPermissions {

    public static final String PLAY = "towerwars.play";
    public static final String SKILL = "towerwars.skill";
    public static final String FORCE_START = "towerwars.forcestart";
    public static final String LIST = "towerwars.list";
    public static final String CONFIGURE = "towerwars.configure";
    public static final String DEBUG = "towerwars.debug";
    public static final String PLACE_SIGN = "towerwars.placesign";
    public static final String USE_SIGN = "towerwars.usesign";
    public static final String CONFIG = "towerwars.config";

    /** All permissions declared in {@code plugin.yml}. */
    public static final List<String> ALL = List.of(
            PLAY, SKILL, FORCE_START, LIST, CONFIGURE, DEBUG, PLACE_SIGN, USE_SIGN, CONFIG);

    private MatchPermissions() {
    }

    /** Permissions required for a join through {@code source}. */
    public static List<String> requiredFor(JoinSource source) {
        if (source == null) return List.of(PLAY);
        return switch (source) {
            case COMMAND, PARTY -> List.of(PLAY);
            case SIGN -> List.of(PLAY, USE_SIGN);
            case INTERNAL -> List.of();
        };
    }

    public static boolean allows(JoinSource source, Predicate<String> hasPermission) {
        if (hasPermission == null) return false;
        for (String permission : requiredFor(source)) {
            if (!hasPermission.test(permission)) return false;
        }
        return true;
    }

    public static boolean canForceStart(Predicate<String> hasPermission) {
        return hasPermission != null && hasPermission.test(FORCE_START);
    }
}
