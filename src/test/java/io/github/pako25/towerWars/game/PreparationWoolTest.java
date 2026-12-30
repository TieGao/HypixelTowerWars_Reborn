package io.github.pako25.towerWars.game;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PreparationWoolTest {

    @Test
    void mapsSixLanesToDistinctColouredWool() {
        Material[] expected = {
                Material.RED_WOOL,
                Material.BLUE_WOOL,
                Material.LIME_WOOL,
                Material.YELLOW_WOOL,
                Material.ORANGE_WOOL,
                Material.LIGHT_BLUE_WOOL
        };
        for (int lane = 0; lane < expected.length; lane++) {
            assertEquals(expected[lane], PreparationWool.woolForLane(lane), "lane " + lane);
        }
        assertEquals(Material.WHITE_WOOL, PreparationWool.woolForLane(6));
        assertEquals(Material.WHITE_WOOL, PreparationWool.woolForLane(-1));
    }
}
