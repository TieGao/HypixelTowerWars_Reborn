package io.github.pako25.towerWars.player.Listeners;

import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Pure, server-independent rules for TowerWars interact listeners.
 *
 * <p>Why {@code ignoreCancelled = false} is mandatory for air clicks:
 * {@link PlayerInteractEvent}'s constructor sets {@code useClickedBlock = DENY}
 * whenever {@code blockClicked == null} (i.e. RIGHT_CLICK_AIR / LEFT_CLICK_AIR)
 * and {@code isCancelled()} only checks {@code useInteractedBlock() == DENY}.
 * Therefore an air click arrives with {@code isCancelled() == true} while
 * {@code useItemInHand()} is still {@code DEFAULT} — Bukkit's
 * {@code ServerGamePacketListenerImpl.handleUseItem} only skips vanilla
 * {@code ItemStack.use} when {@code useItemInHand() == DENY}.</p>
 */
public final class TwInteractRules {

    private TwInteractRules() {
    }

    /** True only for main-hand right-click on air or block, regardless of pre-cancelled state. */
    public static boolean isMainHandRightClick(PlayerInteractEvent event) {
        return event != null
                && event.getHand() == EquipmentSlot.HAND
                && isRightClickAction(event.getAction());
    }

    /** True only for main-hand left-click on air or block, regardless of pre-cancelled state. */
    public static boolean isMainHandLeftClick(PlayerInteractEvent event) {
        return event != null
                && event.getHand() == EquipmentSlot.HAND
                && (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK);
    }

    public static boolean isRightClickAction(Action action) {
        return action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
    }

    /**
     * Mirrors Bukkit's delivery gate: an event reaches a listener only when
     * {@code ignoreCancelled} is false or the event is not cancelled.
     */
    public static boolean isDeliveredToListener(boolean eventCancelled, boolean ignoreCancelled) {
        return !ignoreCancelled || !eventCancelled;
    }

    /**
     * Cancels the interaction and explicitly sets both vanilla use flags to DENY.
     * After this, handleUseItem returns before ServerPlayerGameMode#useItem and
     * useItemOn never calls ItemStack#useOn, so neither an experience bottle nor
     * an armor stand / sign block can be consumed or spawned.
     */
    public static void denyVanillaUse(PlayerInteractEvent event) {
        if (event == null) return;
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }

    /** How a PLACE_TOWER right-click (not a shortcut item) should proceed. */
    public enum PlaceTowerTargetKind {
        /** Crosshair raytrace hit one of the player's own tower entities: open its tower menu. */
        OWN_TOWER_ENTITY,
        /** Targeted block is tower-place material inside lane bounds: legacy clickOnBlock flow. */
        TARGET_BLOCK,
        /** Sky or non-placeable/out-of-lane block: open shop with no pre-selected target block. */
        NO_TARGET_BLOCK
    }

    public static PlaceTowerTargetKind placeTowerTargetKind(boolean hitOwnTowerEntity,
                                                            boolean hasTargetBlock,
                                                            boolean targetBlockIsPlaceMaterial,
                                                            boolean targetBlockInsideTrackBounds) {
        if (hitOwnTowerEntity) return PlaceTowerTargetKind.OWN_TOWER_ENTITY;
        if (hasTargetBlock && targetBlockIsPlaceMaterial && targetBlockInsideTrackBounds) {
            return PlaceTowerTargetKind.TARGET_BLOCK;
        }
        return PlaceTowerTargetKind.NO_TARGET_BLOCK;
    }

    /**
     * Preparation wool team selection compatibility: while preparing, a right-click
     * directly on team wool must stay uncancelled for PreparationListener
     * (HIGHEST, ignoreCancelled = true) to run {@code selectTeam}.
     */
    public static boolean shouldLeaveForTeamWool(boolean preparing,
                                                 boolean hasClickedBlock,
                                                 int preparationTeamLane) {
        return preparing && hasClickedBlock && preparationTeamLane >= 0;
    }

    /** Pure routing for lobby/preparation items once their PDC identity has been read. */
    public enum LobbyAction {
        LEAVE_QUEUE,
        OPEN_STATS,
        OPEN_SKILL_MENU,
        NONE
    }

    public static LobbyAction lobbyAction(String itemIdentityId, boolean inLobby, boolean preparing) {
        if (!inLobby && !preparing) return LobbyAction.NONE;
        if (ItemIdentity.LOBBY_LEAVE.equals(itemIdentityId)) return LobbyAction.LEAVE_QUEUE;
        if (ItemIdentity.LOBBY_STATS.equals(itemIdentityId)) return LobbyAction.OPEN_STATS;
        if (ItemIdentity.PREPARATION_SKILL.equals(itemIdentityId)) return LobbyAction.OPEN_SKILL_MENU;
        return LobbyAction.NONE;
    }

    /** True for the upgrade-bottle PDC identity. */
    public static boolean isUpgradeTowerItemId(String itemIdentityId) {
        return ItemIdentity.UPGRADE_TOWER.equals(itemIdentityId);
    }

    /**
     * TW items that must not trigger vanilla entity slot/armor-stand interactions
     * on PlayerInteractAtEntityEvent (no gameplay action is performed there, so
     * this can never double-trigger an upgrade).
     */
    public static boolean blocksVanillaEntityInteract(String itemIdentityId) {
        return ItemIdentity.UPGRADE_TOWER.equals(itemIdentityId)
                || ItemIdentity.PLACE_TOWER.equals(itemIdentityId);
    }
}
