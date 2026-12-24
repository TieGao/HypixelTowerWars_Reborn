package io.github.pako25.towerWars.domain.tower;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Pure, immutable specification of one tower type.
 *
 * <p>Engines read growth tiers, tags and behaviour ids from the definition
 * instead of switching on a hardcoded enum or instantiating concrete tower
 * subclasses. A new tower (including one with a different number of growth
 * tiers) is added by registering a definition plus a factory, without touching
 * {@code Tower}, {@code Track} or {@code Skill}.</p>
 *
 * @param id          stable lowercase identifier (matches {@code towerConfig.yml} key)
 * @param maxLevel    last normal level (support towers use 2, attack towers 3)
 * @param tiers       all normal and prestige tiers keyed by (level, prestige)
 * @param iconMaterial shop icon material name
 * @param attackCue   stable sound cue id
 * @param tags        capability tags (e.g. {@code support}, {@code continuous})
 * @param behaviorId  id of the {@code TowerBehavior} bound to this tower
 */
public final class TowerDefinition {

    private final String id;
    private final int maxLevel;
    private final Map<TierKey, TowerTier> tiers;
    private final String iconMaterial;
    private final String attackCue;
    private final Set<String> tags;
    private final String behaviorId;

    public record TierKey(int level, int prestige) {
    }

    public TowerDefinition(String id, int maxLevel, java.util.Collection<TowerTier> tiers,
                           String iconMaterial, String attackCue,
                           java.util.Collection<String> tags, String behaviorId) {
        if (id == null || id.isBlank() || maxLevel < 1 || tiers == null || tiers.isEmpty()) {
            throw new IllegalArgumentException("Tower definition requires id, maxLevel >= 1 and tiers");
        }
        this.id = id;
        this.maxLevel = maxLevel;
        Map<TierKey, TowerTier> copy = new LinkedHashMap<>();
        for (TowerTier tier : tiers) {
            if (tier == null) throw new IllegalArgumentException("null tier in " + id);
            TierKey key = new TierKey(tier.level(), tier.prestige());
            if (copy.putIfAbsent(key, tier) != null) {
                throw new IllegalArgumentException("Duplicate tier " + key + " in " + id);
            }
        }
        this.tiers = Collections.unmodifiableMap(copy);
        this.iconMaterial = iconMaterial == null ? "" : iconMaterial;
        this.attackCue = attackCue == null ? "" : attackCue;
        this.tags = Collections.unmodifiableSet(new LinkedHashSet<>(
                tags == null ? Set.of() : tags));
        this.behaviorId = behaviorId == null ? "" : behaviorId;
    }

    public String id() {
        return id;
    }

    public int maxLevel() {
        return maxLevel;
    }

    public Map<TierKey, TowerTier> tiers() {
        return tiers;
    }

    public String iconMaterial() {
        return iconMaterial;
    }

    public String attackCue() {
        return attackCue;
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

    public TowerTier tier(int level, int prestige) {
        return tiers.get(new TierKey(level, prestige));
    }

    public boolean hasTier(int level, int prestige) {
        return tiers.containsKey(new TierKey(level, prestige));
    }
}
