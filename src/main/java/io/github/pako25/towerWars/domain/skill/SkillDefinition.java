package io.github.pako25.towerWars.domain.skill;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure, immutable specification of one player skill.
 *
 * <p>Menus, tab completion, lore builders and config lookups read definitions
 * from a {@link SkillRegistry} instead of switching on a fixed enum, so a new
 * skill is added by registering a definition and a behaviour id without
 * editing the engine.</p>
 *
 * @param id                   stable lowercase identifier (matches {@code skills.yml} key)
 * @param iconMaterial         Bukkit material name for the selection menu icon
 * @param defaultCooldownSeconds cooldown used when {@code skills.yml} has no override
 * @param configPrefix         key prefix under {@code skills.yml} (defaults to {@code id})
 * @param tags                 capability tags (e.g. {@code projectile}, {@code buff})
 * @param behaviorId           id of the {@code SkillBehavior} bound to this skill
 */
public final class SkillDefinition {

    private final String id;
    private final String iconMaterial;
    private final int defaultCooldownSeconds;
    private final String configPrefix;
    private final Set<String> tags;
    private final String behaviorId;

    public SkillDefinition(String id, String iconMaterial, int defaultCooldownSeconds,
                           String configPrefix, Collection<String> tags, String behaviorId) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Skill definition requires a non-blank id");
        }
        if (defaultCooldownSeconds < 0) {
            throw new IllegalArgumentException("Cooldown must not be negative: " + id);
        }
        this.id = id;
        this.iconMaterial = iconMaterial == null ? "" : iconMaterial;
        this.defaultCooldownSeconds = defaultCooldownSeconds;
        this.configPrefix = configPrefix == null || configPrefix.isBlank() ? id : configPrefix;
        this.tags = Collections.unmodifiableSet(new LinkedHashSet<>(
                tags == null ? List.of() : tags));
        this.behaviorId = behaviorId == null ? "" : behaviorId;
    }

    public String id() {
        return id;
    }

    public String iconMaterial() {
        return iconMaterial;
    }

    public int defaultCooldownSeconds() {
        return defaultCooldownSeconds;
    }

    public String configPrefix() {
        return configPrefix;
    }

    public Set<String> tags() {
        return tags;
    }

    public String behaviorId() {
        return behaviorId;
    }

    public boolean hasTag(String tag) {
        return tag != null && tags.contains(tag);
    }

    /** Lang key for the display name, e.g. {@code skill.fireball.name}. */
    public String nameKey() {
        return "skill." + configPrefix + ".name";
    }

    /** Lang key for the description, e.g. {@code skill.fireball.description}. */
    public String descriptionKey() {
        return "skill." + configPrefix + ".description";
    }

    /** Config path under {@code skills.yml}, e.g. {@code fireball.cooldown_seconds}. */
    public String configPath(String key) {
        return configPrefix + "." + key;
    }
}
