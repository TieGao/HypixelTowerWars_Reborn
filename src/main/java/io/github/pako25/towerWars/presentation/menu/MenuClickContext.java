package io.github.pako25.towerWars.presentation.menu;

import io.github.pako25.towerWars.util.PdcKeys;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Immutable, pre-validated click description passed to {@link Menu#onClick}. */
public final class MenuClickContext {

    private final UUID playerUuid;
    private final Player player;
    private final ItemStack clickedItem;
    private final int slot;
    private final ClickType clickType;
    private final boolean leftClick;
    private final boolean rightClick;
    private final InventoryClickEvent rawEvent;

    public MenuClickContext(@NotNull UUID playerUuid, @Nullable Player player,
                            @Nullable ItemStack clickedItem, int slot,
                            @NotNull ClickType clickType, boolean leftClick, boolean rightClick,
                            @Nullable InventoryClickEvent rawEvent) {
        this.playerUuid = playerUuid;
        this.player = player;
        this.clickedItem = clickedItem;
        this.slot = slot;
        this.clickType = clickType;
        this.leftClick = leftClick;
        this.rightClick = rightClick;
        this.rawEvent = rawEvent;
    }

    /** Convenience factory from a raw click event. */
    public static MenuClickContext from(@NotNull InventoryClickEvent event, @Nullable Player player) {
        return new MenuClickContext(
                event.getWhoClicked().getUniqueId(),
                player,
                event.getCurrentItem(),
                event.getRawSlot(),
                event.getClick(),
                event.isLeftClick(),
                event.isRightClick(),
                event);
    }

    @NotNull public UUID getPlayerUuid() { return playerUuid; }
    @Nullable public Player getPlayer() { return player; }
    @Nullable public ItemStack getClickedItem() { return clickedItem; }
    public int getSlot() { return slot; }
    @NotNull public ClickType getClickType() { return clickType; }
    public boolean isLeftClick() { return leftClick; }
    public boolean isRightClick() { return rightClick; }
    @Nullable public InventoryClickEvent getRawEvent() { return rawEvent; }

    /** Reads the PDC action id of the clicked item, or null when untagged. */
    @Nullable
    public String action(@NotNull JavaPlugin plugin) {
        return PdcKeys.Storage.readAction(clickedItem, plugin);
    }

    @NotNull public UUID playerUuid() { return playerUuid; }
    @Nullable public Player player() { return player; }
    @Nullable public ItemStack clickedItem() { return clickedItem; }
    public int slot() { return slot; }
    @NotNull public ClickType clickType() { return clickType; }
    public boolean leftClick() { return leftClick; }
    public boolean rightClick() { return rightClick; }
    @Nullable public InventoryClickEvent rawEvent() { return rawEvent; }
}
