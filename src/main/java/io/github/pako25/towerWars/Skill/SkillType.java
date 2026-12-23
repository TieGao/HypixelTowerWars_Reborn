package io.github.pako25.towerWars.Skill;

import java.util.Locale;

/**
 * The five original TowerWars player skills (0.4).
 *
 * <p>This enum is deliberately free of Bukkit types: the skill rules and the
 * enum itself are unit-tested without a server classpath.</p>
 */
public enum SkillType {
    FIREBALL("fireball", 60),
    FREEZE("freeze", 60),
    NUKE("nuke", 100),
    COSMIC_ANOMALY("cosmic_anomaly", 60),
    OVERCHARGE("overcharge", 45);

    private final String configKey;
    private final int defaultCooldownSeconds;

    SkillType(String configKey, int defaultCooldownSeconds) {
        this.configKey = configKey;
        this.defaultCooldownSeconds = defaultCooldownSeconds;
    }

    /** Key under {@code skills.yml}, e.g. {@code cosmic_anomaly}. */
    public String configKey() {
        return configKey;
    }

    /** Cooldown from the archived original data (used when the config is absent). */
    public int defaultCooldownSeconds() {
        return defaultCooldownSeconds;
    }

    /** Lang key for the display name, e.g. {@code skill.fireball.name}. */
    public String nameKey() {
        return "skill." + configKey + ".name";
    }

    /** Lang key for the description, e.g. {@code skill.fireball.description}. */
    public String descriptionKey() {
        return "skill." + configKey + ".description";
    }

    /**
     * Parses a command argument or saved value. Accepts the enum name
     * ({@code COSMIC_ANOMALY}), the config key ({@code cosmic_anomaly}) and
     * hyphenated forms ({@code cosmic-anomaly}), case-insensitively.
     *
     * @return the matching skill, or null when the input is unknown
     */
    public static SkillType fromString(String raw) {
        if (raw == null) return null;
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        if (normalized.isEmpty()) return null;
        for (SkillType skill : values()) {
            if (skill.configKey.equals(normalized) || skill.name().toLowerCase(Locale.ROOT).equals(normalized)) {
                return skill;
            }
        }
        return null;
    }
}
