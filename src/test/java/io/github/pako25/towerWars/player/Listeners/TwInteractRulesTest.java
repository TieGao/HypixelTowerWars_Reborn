package io.github.pako25.towerWars.player.Listeners;

import io.github.pako25.towerWars.editor.EditorClickListener;
import io.github.pako25.towerWars.skill.SkillManager;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-JVM tests for TowerWars interact root-cause rules and vanilla-use denial.
 * Uses only paper-api Event/enum classes and JDK dynamic proxies (never a server).
 */
class TwInteractRulesTest {

    private static final Player PLAYER = (Player) Proxy.newProxyInstance(
            Player.class.getClassLoader(), new Class<?>[]{Player.class}, (proxy, method, args) -> {
                if (method.getName().equals("toString")) return "PlayerProxy";
                return defaultValue(method.getReturnType());
            });

    private static final Block BLOCK = (Block) Proxy.newProxyInstance(
            Block.class.getClassLoader(), new Class<?>[]{Block.class}, (proxy, method, args) -> {
                if (method.getName().equals("toString")) return "BlockProxy";
                return defaultValue(method.getReturnType());
            });

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == long.class) return 0L;
        if (type == double.class) return 0.0d;
        if (type == float.class) return 0.0f;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        return 0;
    }

    private static PlayerInteractEvent event(Action action, Block clicked, EquipmentSlot hand) {
        return new PlayerInteractEvent(PLAYER, action, null, clicked, BlockFace.NORTH, hand);
    }

    // ------------------------------------------------------------------
    // Root cause: Bukkit PlayerInteractEvent constructor semantics
    // ------------------------------------------------------------------

    @Test
    void airClicksAreBornCancelledWhileItemUseIsDefault() {
        PlayerInteractEvent rightAir = event(Action.RIGHT_CLICK_AIR, null, EquipmentSlot.HAND);
        assertTrue(rightAir.isCancelled(), "blockClicked == null sets useClickedBlock = DENY");
        assertEquals(Event.Result.DENY, rightAir.useInteractedBlock());
        assertEquals(Event.Result.DEFAULT, rightAir.useItemInHand(),
                "useItemInHand stays DEFAULT — vanilla would throw/place unless denied");

        // Bukkit delivery gate: ignoreCancelled = true silently drops air clicks.
        assertFalse(TwInteractRules.isDeliveredToListener(rightAir.isCancelled(), true));
        assertTrue(TwInteractRules.isDeliveredToListener(rightAir.isCancelled(), false));

        PlayerInteractEvent leftAir = event(Action.LEFT_CLICK_AIR, null, EquipmentSlot.HAND);
        assertTrue(leftAir.isCancelled());
        assertFalse(TwInteractRules.isDeliveredToListener(leftAir.isCancelled(), true));
    }

    @Test
    void blockClicksAreBornUncancelledWithDefaultItemUse() {
        PlayerInteractEvent rightBlock = event(Action.RIGHT_CLICK_BLOCK, BLOCK, EquipmentSlot.HAND);
        assertFalse(rightBlock.isCancelled());
        assertEquals(Event.Result.ALLOW, rightBlock.useInteractedBlock());
        assertEquals(Event.Result.DEFAULT, rightBlock.useItemInHand());
        assertTrue(TwInteractRules.isDeliveredToListener(rightBlock.isCancelled(), true));
    }

    // ------------------------------------------------------------------
    // Hand and action gating
    // ------------------------------------------------------------------

    @Test
    void mainHandRightClickGateIgnoresPreCancelledStateButRejectsOffhandAndLeftClick() {
        assertTrue(TwInteractRules.isMainHandRightClick(
                event(Action.RIGHT_CLICK_AIR, null, EquipmentSlot.HAND)));
        assertTrue(TwInteractRules.isMainHandRightClick(
                event(Action.RIGHT_CLICK_BLOCK, BLOCK, EquipmentSlot.HAND)));

        assertFalse(TwInteractRules.isMainHandRightClick(
                event(Action.RIGHT_CLICK_AIR, null, EquipmentSlot.OFF_HAND)));
        assertFalse(TwInteractRules.isMainHandRightClick(
                event(Action.RIGHT_CLICK_BLOCK, BLOCK, EquipmentSlot.OFF_HAND)));
        assertFalse(TwInteractRules.isMainHandRightClick(
                event(Action.LEFT_CLICK_AIR, null, EquipmentSlot.HAND)));
        assertFalse(TwInteractRules.isMainHandRightClick(
                event(Action.LEFT_CLICK_BLOCK, BLOCK, EquipmentSlot.HAND)));
        assertFalse(TwInteractRules.isMainHandRightClick(null));
    }

    @Test
    void mainHandLeftClickGateOnlyAcceptsMainHandLeftClicks() {
        assertTrue(TwInteractRules.isMainHandLeftClick(
                event(Action.LEFT_CLICK_AIR, null, EquipmentSlot.HAND)));
        assertTrue(TwInteractRules.isMainHandLeftClick(
                event(Action.LEFT_CLICK_BLOCK, BLOCK, EquipmentSlot.HAND)));
        assertFalse(TwInteractRules.isMainHandLeftClick(
                event(Action.LEFT_CLICK_AIR, null, EquipmentSlot.OFF_HAND)));
        assertFalse(TwInteractRules.isMainHandLeftClick(
                event(Action.RIGHT_CLICK_AIR, null, EquipmentSlot.HAND)));
    }

    // ------------------------------------------------------------------
    // Vanilla item denial (handleUseItem / useItemOn contract)
    // ------------------------------------------------------------------

    @Test
    void denyVanillaUseSetsBothDenyFlagsOnAirAndBlock() {
        for (Action action : List.of(Action.RIGHT_CLICK_AIR, Action.RIGHT_CLICK_BLOCK)) {
            PlayerInteractEvent event = event(action, action == Action.RIGHT_CLICK_BLOCK ? BLOCK : null,
                    EquipmentSlot.HAND);
            TwInteractRules.denyVanillaUse(event);
            assertTrue(event.isCancelled());
            assertEquals(Event.Result.DENY, event.useItemInHand(),
                    "handleUseItem returns before ServerPlayerGameMode.useItem only when useItemInHand == DENY");
            assertEquals(Event.Result.DENY, event.useInteractedBlock(),
                    "useInteractedBlock == DENY prevents block activation and useItemOn");
            assertFalse(TwInteractRules.isDeliveredToListener(event.isCancelled(), true));
            assertTrue(TwInteractRules.isDeliveredToListener(event.isCancelled(), false));
        }
    }

    @Test
    void untouchedVanillaEventsKeepDefaultFlags() {
        PlayerInteractEvent plainBlock = event(Action.RIGHT_CLICK_BLOCK, BLOCK, EquipmentSlot.HAND);
        // Listener checks non-TW PDC first and returns without calling denyVanillaUse.
        assertFalse(plainBlock.isCancelled());
        assertEquals(Event.Result.DEFAULT, plainBlock.useItemInHand());
        assertEquals(Event.Result.ALLOW, plainBlock.useInteractedBlock());
    }

    // ------------------------------------------------------------------
    // Place tower targeting and air-menu safety
    // ------------------------------------------------------------------

    @Test
    void placeTowerTargetPriorityPrefersOwnTowerThenValidBlockThenAirMenu() {
        // Own tower entity always wins, even when standing over a grass block.
        assertEquals(TwInteractRules.PlaceTowerTargetKind.OWN_TOWER_ENTITY,
                TwInteractRules.placeTowerTargetKind(true, true, true, true));

        // Legacy grass block click keeps clickOnBlock (place at clicked block) semantics.
        assertEquals(TwInteractRules.PlaceTowerTargetKind.TARGET_BLOCK,
                TwInteractRules.placeTowerTargetKind(false, true, true, true));

        // Air / sky (no target block): open shop in no-target mode (clears remembered block).
        assertEquals(TwInteractRules.PlaceTowerTargetKind.NO_TARGET_BLOCK,
                TwInteractRules.placeTowerTargetKind(false, false, false, false));

        // Non-place-material block (stone, wood, etc.) also opens the shop in no-target mode.
        assertEquals(TwInteractRules.PlaceTowerTargetKind.NO_TARGET_BLOCK,
                TwInteractRules.placeTowerTargetKind(false, true, false, true));

        // Grass outside lane bounds never becomes an active placement target.
        assertEquals(TwInteractRules.PlaceTowerTargetKind.NO_TARGET_BLOCK,
                TwInteractRules.placeTowerTargetKind(false, true, true, false));
    }

    // ------------------------------------------------------------------
    // Lobby / preparation routing and team wool compatibility
    // ------------------------------------------------------------------

    @Test
    void lobbyActionsRouteOnlyKnownPdcIdsInsideLobbyOrPreparation() {
        assertEquals(TwInteractRules.LobbyAction.LEAVE_QUEUE,
                TwInteractRules.lobbyAction(ItemIdentity.LOBBY_LEAVE, true, false));
        assertEquals(TwInteractRules.LobbyAction.OPEN_STATS,
                TwInteractRules.lobbyAction(ItemIdentity.LOBBY_STATS, true, false));
        assertEquals(TwInteractRules.LobbyAction.OPEN_SKILL_MENU,
                TwInteractRules.lobbyAction(ItemIdentity.PREPARATION_SKILL, true, false));
        assertEquals(TwInteractRules.LobbyAction.OPEN_SKILL_MENU,
                TwInteractRules.lobbyAction(ItemIdentity.PREPARATION_SKILL, false, true));

        assertEquals(TwInteractRules.LobbyAction.NONE,
                TwInteractRules.lobbyAction(ItemIdentity.LOBBY_LEAVE, false, false),
                "lobby leave clock must not fire inside an active game");
        assertEquals(TwInteractRules.LobbyAction.NONE,
                TwInteractRules.lobbyAction(null, true, false));
        assertEquals(TwInteractRules.LobbyAction.NONE,
                TwInteractRules.lobbyAction("some_other_plugin_item", true, true));
    }

    @Test
    void preparationWoolBypassOnlyForPreparingWoolClicksWithTeamLane() {
        assertTrue(TwInteractRules.shouldLeaveForTeamWool(true, true, 0));
        assertTrue(TwInteractRules.shouldLeaveForTeamWool(true, true, 3));

        // Air click (no clicked block) and non-wool block (lane = -1) still open the skill menu.
        assertFalse(TwInteractRules.shouldLeaveForTeamWool(true, false, -1));
        assertFalse(TwInteractRules.shouldLeaveForTeamWool(true, true, -1));

        // Queue lobby never uses team wool selection.
        assertFalse(TwInteractRules.shouldLeaveForTeamWool(false, true, 0));
    }

    // ------------------------------------------------------------------
    // Upgrade bottle guard predicates
    // ------------------------------------------------------------------

    @Test
    void upgradeBottleAndEntityInteractGuardIdentitiesAreExact() {
        assertTrue(TwInteractRules.isUpgradeTowerItemId(ItemIdentity.UPGRADE_TOWER));
        assertFalse(TwInteractRules.isUpgradeTowerItemId("normal_bottle"));
        assertFalse(TwInteractRules.isUpgradeTowerItemId(null));

        assertTrue(TwInteractRules.blocksVanillaEntityInteract(ItemIdentity.UPGRADE_TOWER));
        assertTrue(TwInteractRules.blocksVanillaEntityInteract(ItemIdentity.PLACE_TOWER));
        assertFalse(TwInteractRules.blocksVanillaEntityInteract(ItemIdentity.SKILL_ITEM));
        assertFalse(TwInteractRules.blocksVanillaEntityInteract(null));
    }

    // ------------------------------------------------------------------
    // Annotation regression guard: PlayerInteractEvent handlers must never
    // use ignoreCancelled = true (it drops 100% of RIGHT_CLICK_AIR / LEFT_CLICK_AIR).
    // ------------------------------------------------------------------

    @Test
    void allPlayerInteractEventListenersDeclareIgnoreCancelledFalse() {
        List<Class<?>> listenerClasses = List.of(
                PlaceTowerListener.class,
                SummonMobListener.class,
                UpgradeTowerListener.class,
                LobbyItemClickListener.class,
                DebugStickListener.class,
                EditorClickListener.class,
                SkillManager.class);

        for (Class<?> listenerClass : listenerClasses) {
            int found = 0;
            for (Method method : listenerClass.getDeclaredMethods()) {
                EventHandler handler = method.getAnnotation(EventHandler.class);
                if (handler == null) continue;
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 1 && params[0] == PlayerInteractEvent.class) {
                    found++;
                    assertFalse(handler.ignoreCancelled(),
                            listenerClass.getSimpleName() + "#" + method.getName()
                                    + " must use ignoreCancelled = false so air clicks reach it");
                }
            }
            assertTrue(found > 0, listenerClass.getSimpleName() + " should declare a PlayerInteractEvent handler");
        }
    }

    @Test
    void itemUseGuardListenersNeverIgnoreCancelledAndIncludePlayerLaunchEvent() throws Exception {
        for (Method method : TwItemUseGuardListener.class.getDeclaredMethods()) {
            EventHandler handler = method.getAnnotation(EventHandler.class);
            if (handler == null) continue;
            assertFalse(handler.ignoreCancelled(), method.getName() + " must not ignore cancelled events");
        }
        Method launchMethod = TwItemUseGuardListener.class.getDeclaredMethod(
                "onPlayerLaunchProjectile", com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent.class);
        assertNotNull(launchMethod.getAnnotation(EventHandler.class));
    }
}
