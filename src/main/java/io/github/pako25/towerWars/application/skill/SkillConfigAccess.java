package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.domain.skill.SkillDefinition;
import io.github.pako25.towerWars.domain.skill.SkillIds;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Live skill configuration access. The interface is Bukkit-free so it can be
 * substituted in tests; {@link FromCustomConfig} reads {@code skills.yml} on
 * every call so {@code /towerwars config reload} takes effect immediately.
 */
public interface SkillConfigAccess {

    int intValue(String path, int fallback);

    double doubleValue(String path, double fallback);

    boolean booleanValue(String path, boolean fallback);

    String stringValue(String path, String fallback);

    default boolean isEnabled(String id) {
        return id != null && booleanValue(id + ".enabled", true);
    }

    default int cooldownSeconds(SkillDefinition definition) {
        if (definition == null) return 0;
        return Math.max(0, intValue(definition.configPrefix() + ".cooldown_seconds",
                definition.defaultCooldownSeconds()));
    }

    default String defaultSkillId() {
        return stringValue("default_skill", SkillIds.FIREBALL);
    }

    /** Live adapter backed by {@code CustomConfig.getFileConfiguration("skills")}. */
    final class FromCustomConfig implements SkillConfigAccess {

        @Override
        public int intValue(String path, int fallback) {
            FileConfiguration cfg = skillsConfig();
            return cfg == null ? fallback : cfg.getInt(path, fallback);
        }

        @Override
        public double doubleValue(String path, double fallback) {
            FileConfiguration cfg = skillsConfig();
            return cfg == null ? fallback : cfg.getDouble(path, fallback);
        }

        @Override
        public boolean booleanValue(String path, boolean fallback) {
            FileConfiguration cfg = skillsConfig();
            return cfg == null ? fallback : cfg.getBoolean(path, fallback);
        }

        @Override
        public String stringValue(String path, String fallback) {
            FileConfiguration cfg = skillsConfig();
            return cfg == null ? fallback : cfg.getString(path, fallback);
        }

        private static FileConfiguration skillsConfig() {
            try {
                return CustomConfig.getFileConfiguration("skills");
            } catch (RuntimeException ex) {
                return null;
            }
        }
    }
}
