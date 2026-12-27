package io.github.pako25.towerWars.player.Commands;

import io.github.pako25.towerWars.player.TWPlayer;

import java.util.List;

public interface SubcommandHandler {
    void onCommand(TWPlayer twPlayer, String[] args);

    List<String> onTabComplete(TWPlayer twPlayer, String[] args);
}