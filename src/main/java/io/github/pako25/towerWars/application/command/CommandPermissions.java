package io.github.pako25.towerWars.application.command;

import java.util.List;

/** Single source of truth for all nine {@code towerwars.*} permission names. */
public final class CommandPermissions {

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

    private CommandPermissions() {
    }
}
