package io.github.pako25.towerWars.content.tower;

import io.github.pako25.towerWars.domain.tower.TowerDefinition;
import io.github.pako25.towerWars.domain.tower.TowerRegistry;
import io.github.pako25.towerWars.domain.tower.TowerTier;
import io.github.pako25.towerWars.tower.TowerSoundCue;
import io.github.pako25.towerWars.tower.TowerType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Builds immutable {@link TowerDefinition}s from flat {@code towerConfig.yml}
 * data, so adding a 10th tower with a different number of growth tiers needs
 * only a config section plus a registered factory.
 */
public final class TowerCatalog {

    private TowerCatalog() {
    }

    /** Built-in eight tower ids (legacy enum order). */
    public static List<String> builtinIds() {
        List<String> ids = new ArrayList<>();
        for (TowerType type : TowerType.values()) ids.add(type.name());
        return List.copyOf(ids);
    }

    /**
     * @param flat towerConfig entries in dotted form, e.g. {@code ARCHER.levels.1.damage}
     */
    public static TowerRegistry fromFlatConfig(Map<String, Object> flat) {
        TowerRegistry registry = new TowerRegistry();
        for (String id : discoveredIds(flat)) {
            TowerDefinition definition = definitionFor(id, flat);
            if (definition != null) registry.register(definition);
        }
        return registry;
    }

    /** All tower ids declared in the flat config (any id with a {@code .type} key). */
    public static Set<String> discoveredIds(Map<String, Object> flat) {
        Set<String> ids = new LinkedHashSet<>(builtinIds());
        for (String key : flat.keySet()) {
            int dot = key.indexOf('.');
            if (dot > 0 && key.substring(dot).equals(".type")) {
                ids.add(key.substring(0, dot));
            }
        }
        return ids;
    }

    public static TowerDefinition definitionFor(String id, Map<String, Object> flat) {
        if (id == null || id.isBlank()) return null;
        String type = str(flat.get(id + ".type"));
        if (type == null) return null;
        boolean support = "support".equalsIgnoreCase(type);
        int maxLevel = maxLevel(flat, id, support);
        List<TowerTier> tiers = new ArrayList<>();
        for (int level = 1; level <= maxLevel; level++) {
            TowerTier tier = tier(flat, id + ".levels." + level, level, 0);
            if (tier != null) tiers.add(tier);
        }
        for (int prestige = 1; prestige <= 2; prestige++) {
            TowerTier tier = tier(flat, id + ".prestiges." + prestige, maxLevel + 1, prestige);
            if (tier != null) tiers.add(tier);
        }
        if (tiers.isEmpty()) return null;

        Set<String> tags = new LinkedHashSet<>();
        tags.add(type.toLowerCase(Locale.ROOT));
        String behaviorId = TowerBehaviorId.forTower(id, support);
        if (BuiltinTowerBehaviors.TESLA.equals(behaviorId)) tags.add("continuous");
        if (BuiltinTowerBehaviors.VILLAGER.equals(behaviorId)) tags.add("support_aura");

        String attackCue = "";
        try {
            TowerType builtin = TowerType.valueOf(id.toUpperCase(Locale.ROOT));
            io.github.pako25.towerWars.audio.SoundCue cue = TowerSoundCue.attackCueFor(builtin);
            attackCue = cue == null ? "" : cue.id();
        } catch (IllegalArgumentException ignored) {
            // Custom towers provide their own sound cue through their definition.
        }
        return new TowerDefinition(id, maxLevel, tiers,
                str(flat.get(id + ".shop_material")), attackCue, tags, behaviorId);
    }

    private static int maxLevel(Map<String, Object> flat, String id, boolean support) {
        int max = support ? 2 : 3;
        for (int level = 4; level <= 8; level++) {
            if (flat.containsKey(id + ".levels." + level + ".cost")) max = level;
        }
        return max;
    }

    private static TowerTier tier(Map<String, Object> flat, String prefix, int level, int prestige) {
        Integer cost = integer(flat.get(prefix + ".cost"));
        if (cost == null) return null;
        return new TowerTier(level, prestige,
                integer(flat.get(prefix + ".damage")) == null ? 0 : integer(flat.get(prefix + ".damage")),
                decimal(flat.get(prefix + ".reload")) == null ? 1.0 : decimal(flat.get(prefix + ".reload")),
                integer(flat.get(prefix + ".range")) == null ? 0 : integer(flat.get(prefix + ".range")),
                integer(flat.get(prefix + ".splash")) == null ? 0 : integer(flat.get(prefix + ".splash")),
                cost);
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Integer integer(Object value) {
        if (value instanceof Number n) return n.intValue();
        if (value instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Double decimal(Object value) {
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue();
        if (value instanceof String s) {
            try {
                double parsed = Double.parseDouble(s.trim());
                return Double.isFinite(parsed) ? parsed : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
