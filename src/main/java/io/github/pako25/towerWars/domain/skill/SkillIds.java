package io.github.pako25.towerWars.domain.skill;

import java.util.List;

/** Stable ids shared by built-in skill definitions and their behaviours. */
public final class SkillIds {

    public static final String FIREBALL = "fireball";
    public static final String FREEZE = "freeze";
    public static final String NUKE = "nuke";
    public static final String COSMIC_ANOMALY = "cosmic_anomaly";
    public static final String OVERCHARGE = "overcharge";

    public static final List<String> BUILTIN_IDS = List.of(
            FIREBALL, FREEZE, NUKE, COSMIC_ANOMALY, OVERCHARGE);

    private SkillIds() {
    }
}
