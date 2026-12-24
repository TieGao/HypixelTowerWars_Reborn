package io.github.pako25.towerWars.content.tower;

import java.util.Locale;

/** Maps a tower id to the built-in behaviour it uses. */
public final class TowerBehaviorId {

    private TowerBehaviorId() {
    }

    public static String forTower(String id, boolean support) {
        if (id == null) return "";
        String normalized = id.toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "tesla" -> BuiltinTowerBehaviors.TESLA;
            case "villager" -> BuiltinTowerBehaviors.VILLAGER;
            default -> support ? BuiltinTowerBehaviors.VILLAGER : "";
        };
    }
}
