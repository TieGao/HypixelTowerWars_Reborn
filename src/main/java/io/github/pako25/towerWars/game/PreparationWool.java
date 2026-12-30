package io.github.pako25.towerWars.game;

import org.bukkit.Material;

/** Coloured wool material used as the inventory team selector per lane. */
public final class PreparationWool {

    private PreparationWool() {
    }

    public static Material woolForLane(int lane) {
        return switch (lane) {
            case 0 -> Material.RED_WOOL;
            case 1 -> Material.BLUE_WOOL;
            case 2 -> Material.LIME_WOOL;
            case 3 -> Material.YELLOW_WOOL;
            case 4 -> Material.ORANGE_WOOL;
            case 5 -> Material.LIGHT_BLUE_WOOL;
            default -> Material.WHITE_WOOL;
        };
    }
}
