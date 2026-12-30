package io.github.pako25.towerWars.game;

import io.github.pako25.towerWars.arena.MobData.MobState;
import io.github.pako25.towerWars.arena.MobData.MobStates;
import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.arena.TWMob;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.player.Inventories.SummonMobInventory;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.player.DisplayNames;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Auto-summon (original TowerWars 0.4: "You can now right-click on a monster to
 * enable auto-summon, this will summon 1 unit of this type every second if you
 * can afford it, this auto mode is disabled every time a monster evolves.").
 *
 * <p>One auto-summon mode is active per player. Right-clicking a monster in the
 * player's own lane toggles that monster's base type: clicking the currently
 * selected type turns it off, clicking another type switches to it. The
 * selection is keyed on the base (shop) type, so right-clicking an evolved
 * monster resolves to the type it evolved from.</p>
 *
 * <p>All state is touched on the server main thread only: the toggle runs in
 * {@link PlayerInteractEntityEvent} and the periodic check is a synchronous
 * {@link BukkitRunnable}. The map is still iterated over a snapshot so a state
 * removed while processing one player cannot affect the loop.</p>
 *
 * <p>Integration: call {@code PluginContext#autoSummonManager().start(plugin)}
 * once (e.g. from {@code TowerWars.instantiateSingletons()} or
 * {@code registerEvents()}). {@code start} registers this listener itself; do
 * not register the singleton a second time via {@code PluginManager}.</p>
 */
public final class AutoSummonManager implements Listener {

    private static AutoSummonManager INSTANCE;

    /** The periodic task runs once per second; the actual summon cadence is configurable. */
    private static final long CHECK_PERIOD_TICKS = 20L;
    /** Minimum time between two "not enough gold/stock" messages for one player. */
    private static final long FAILURE_NOTIFY_COOLDOWN_MILLIS = 5000L;

    private static final String KEY_ENABLED = "summon.auto_summon_enabled";
    private static final String KEY_INTERVAL_SECONDS = "summon.auto_summon_interval_seconds";
    private static final String KEY_DISABLE_ON_EVOLUTION = "summon.auto_summon_disable_on_evolution";

    private static final String LANG_ENABLED = "features.auto_summon.enabled";
    private static final String LANG_DISABLED = "features.auto_summon.disabled";
    private static final String LANG_NOT_UNLOCKED = "features.auto_summon.not_unlocked";
    private static final String LANG_EVOLUTION_OFF = "features.auto_summon.evolution_off";
    private static final String LANG_CANNOT_AFFORD = "features.auto_summon.cannot_afford";
    private static final String LANG_FEATURE_DISABLED = "features.auto_summon.feature_disabled";

    private final Map<UUID, AutoSummonState> active = new HashMap<>();
    private JavaPlugin plugin;
    private BukkitTask task;
    private boolean listenerRegistered;
    private int elapsedSeconds;

    private AutoSummonManager() {
    }

    public static AutoSummonManager getInstance() {
        if (INSTANCE == null) INSTANCE = new AutoSummonManager();
        return INSTANCE;
    }

    /** Clears the singleton on plugin disable so a re-enable gets a fresh instance. */
    public static synchronized void resetInstance() {
        INSTANCE = null;
    }

    /**
     * Registers the right-click listener (once) and starts the one-second
     * repeating check. Safe to call again: the old task is cancelled first and
     * the listener is not registered twice.
     */
    public void start(JavaPlugin plugin) {
        if (plugin == null) return;
        this.plugin = plugin;
        if (!listenerRegistered) {
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
            listenerRegistered = true;
        }
        if (task != null) {
            task.cancel();
            task = null;
        }
        elapsedSeconds = 0;
        task = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, CHECK_PERIOD_TICKS, CHECK_PERIOD_TICKS);
    }

    /**
     * Stops the repeating task, unregisters the listener and turns auto-summon
     * off for every player. Intended for plugin disable / {@code cleanup()}.
     */
    public void stopAll() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (listenerRegistered) {
            HandlerList.unregisterAll(this);
            listenerRegistered = false;
        }
        active.clear();
        elapsedSeconds = 0;
    }

    /** Turns auto-summon off for every player but keeps the task running. */
    public void clearAll() {
        active.clear();
    }

    /** Turns auto-summon off for one player (e.g. when they leave the game). */
    public void stop(Player player) {
        if (player != null) active.remove(player.getUniqueId());
    }

    public boolean isAutoSummoning(Player player) {
        return player != null && active.containsKey(player.getUniqueId());
    }

    /** The base mob type currently auto-summoned by this player, or null. */
    public MobType getAutoSummonType(Player player) {
        if (player == null) return null;
        AutoSummonState state = active.get(player.getUniqueId());
        return state == null ? null : state.baseType;
    }

    // ------------------------------------------------------------------
    // Right-click toggle
    // ------------------------------------------------------------------

    // Paper 26.x dispatches entity right-clicks as PlayerInteractAtEntityEvent (its own HandlerList);
    // PlayerInteractEntityEvent alone never receives them.
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerInteractEntity(PlayerInteractAtEntityEvent event) {
        // Only the main hand: the event fires once per hand.
        if (event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        // TW functional items (PDC tw_item tag) have their own right-click handlers;
        // never toggle auto-summon while the player is using one of them.
        if (plugin != null && io.github.pako25.towerWars.util.ItemIdentity.idOf(
                player.getInventory().getItemInMainHand(), plugin) != null) return;
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame()) return;

        Track track = twPlayer.getTrack();
        if (track == null) return;

        TWMob target = findLaneMob(track, event.getRightClicked());
        if (target == null) return;

        // The clicked entity is one of the monsters walking in this player's lane.
        event.setCancelled(true);
        toggle(player, target.getMobType());
    }

    /**
     * Toggles auto-summon for the given mob type. Advanced types are resolved to
     * the base type they evolved from; unknown/unsummonable types are ignored.
     *
     * @return true when auto-summon is now enabled, false when it was turned off
     *         or could not be enabled
     */
    public boolean toggle(Player player, MobType mobType) {
        if (player == null || mobType == null) return false;
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame()) return false;
        Track track = twPlayer.getTrack();
        if (track == null) return false;
        MobStates mobStates = track.getMobStates();
        if (mobStates == null) return false;

        MobType baseType = resolveBaseType(mobStates, mobType);
        if (baseType == null) return false;
        MobState baseState = mobStates.getMobState(baseType);
        if (baseState == null) return false;
        MobState clickedState = AutoSummonRules.confirmationForm(
                mobStates.getMobState(mobType), baseState);
        int income = twPlayer.getIncome();
        // The shop shows the evolved form at high income; the confirmation
        // must name what the player actually clicked (e.g. Piggy Bank ★),
        // not its base form (Chicken). The state itself stays keyed by the
        // base type so evolution rules still work across both forms.
        Component clickedLabel = displayedMobLabel(player, clickedState, income);

        if (!Settings.getBoolean(KEY_ENABLED)) {
            player.sendMessage(Lang.c(player, LANG_FEATURE_DISABLED));
            return false;
        }

        UUID uuid = player.getUniqueId();
        AutoSummonState current = active.get(uuid);
        if (current != null && current.baseType == baseType) {
            active.remove(uuid);
            player.sendMessage(Lang.c(player, LANG_DISABLED,
                    clickedLabel));
            return false;
        }

        if (income < baseState.getIncomeToUnlock()) {
            player.sendMessage(Lang.c(player, LANG_NOT_UNLOCKED,
                    clickedLabel, baseState.getIncomeToUnlock()));
            return false;
        }

        // Clicking a different type switches the single active auto-summon mode.
        // Record whether it was already evolved when enabled: the original
        // "disabled every time a monster evolves" rule should only fire on a
        // real base->advanced transition, not immediately when a player
        // right-clicks an already-evolved monster (that made right-click look
        // like it did nothing at high income).
        boolean startedEvolved = AutoSummonRules.alreadyEvolvedAtEnable(income, baseState.getIncomeToPrestige());
        active.put(uuid, new AutoSummonState(baseType, startedEvolved));
        player.sendMessage(Lang.c(player, LANG_ENABLED,
                clickedLabel));
        return true;
    }

    // ------------------------------------------------------------------
    // Periodic auto-summon
    // ------------------------------------------------------------------

    private void tick() {
        try {
            if (!Settings.getBoolean(KEY_ENABLED)) {
                elapsedSeconds = 0;
                return;
            }
            int interval = Math.max(1, Settings.getInt(KEY_INTERVAL_SECONDS));
            elapsedSeconds++;
            if (elapsedSeconds < interval) return;
            elapsedSeconds = 0;

            // Snapshot: processPlayer() may remove entries from the map.
            for (UUID uuid : new ArrayList<>(active.keySet())) {
                try {
                    processPlayer(uuid);
                } catch (RuntimeException ex) {
                    // A broken lane/mob must not kill the whole task or spam the
                    // log every second: drop this player's auto-summon.
                    active.remove(uuid);
                    if (plugin != null) {
                        plugin.getLogger().warning("Auto-summon for " + uuid + " stopped after an error: " + ex);
                    }
                }
            }
        } catch (RuntimeException ex) {
            if (plugin != null) plugin.getLogger().warning("Auto-summon tick failed: " + ex);
        }
    }

    private void processPlayer(UUID uuid) {
        AutoSummonState state = active.get(uuid);
        if (state == null) return;

        TWPlayer twPlayer = TWPlayer.getTWPlayer(uuid);
        if (twPlayer == null || !twPlayer.isInGame()) {
            active.remove(uuid);
            return;
        }
        // Mid-match disconnect inside the reconnect grace: pause automatic
        // summoning without forgetting that it was enabled; it resumes when
        // the same TWPlayer is reattached to the returning Player.
        if (twPlayer.isReconnecting() || !twPlayer.isOnline()) return;
        Player player = twPlayer.getPlayer();
        if (player == null || !player.isOnline()) return;
        Track track = twPlayer.getTrack();
        if (track == null || !track.isAlive()) {
            active.remove(uuid);
            return;
        }
        MobStates mobStates = track.getMobStates();
        if (mobStates == null) {
            active.remove(uuid);
            return;
        }
        MobState baseState = mobStates.getMobState(state.baseType);
        if (baseState == null || baseState.isAdvanced()) {
            active.remove(uuid);
            return;
        }

        int income = twPlayer.getIncome();
        if (income < baseState.getIncomeToUnlock()) {
            if (!state.unlockNotified) {
                state.unlockNotified = true;
                player.sendMessage(Lang.c(player, LANG_NOT_UNLOCKED,
                        displayedMobLabel(player, baseState, income), baseState.getIncomeToUnlock()));
            }
            return;
        }
        state.unlockNotified = false;

        MobType typeToSummon = baseState.getMobType();
        MobState stateToSummon = baseState;

        if (income > baseState.getIncomeToPrestige()) {
            // Evolved: the original turns auto-summon off; the setting allows
            // keeping it on and summoning the advanced form instead.
            MobType advancedType = baseState.getAdvancedForm();
            MobState advancedState = advancedType == null ? null : mobStates.getMobState(advancedType);
            Component advancedName = advancedType == null
                    ? displayedMobLabel(player, baseState, income)
                    : displayedMobLabel(player,
                            advancedState != null ? advancedState : baseState, income);

            if (AutoSummonRules.mustDisableOnEvolution(
                    Settings.getBoolean(KEY_DISABLE_ON_EVOLUTION),
                    state.startedEvolved,
                    advancedState != null)) {
                active.remove(uuid);
                player.sendMessage(Lang.c(player, LANG_EVOLUTION_OFF,
                        displayedMobLabel(player, baseState, income), advancedName));
                refreshSummonMenu(player);
                return;
            }
            typeToSummon = advancedType;
            stateToSummon = advancedState;
        }

        int cost = stateToSummon.getCost(income);
        int incomeGain = stateToSummon.getIncome(income);
        // Auto-summon repeats once per second; suppress the manual summon click
        // so it does not become a constant ticking noise.
        TWPlayer.SummonResult result = twPlayer.summonMobResult(typeToSummon, cost, incomeGain, false);
        // A third-party plugin cancelling TowerWarsMobSummonEvent is silent;
        // only genuine failures (gold/stock) trigger the "cannot afford" notice.
        if (result != TWPlayer.SummonResult.SUCCESS && result != TWPlayer.SummonResult.CANCELLED) {
            long now = System.currentTimeMillis();
            if (now - state.lastFailureNotifyMillis >= FAILURE_NOTIFY_COOLDOWN_MILLIS) {
                state.lastFailureNotifyMillis = now;
                player.sendMessage(Lang.c(player, LANG_CANNOT_AFFORD,
                        displayedMobLabel(player, stateToSummon, income)));
            }
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Finds the lane monster behind a clicked entity. Custom-navigator monsters
     * ride an invisible silverfish, so the click can land on either entity.
     */
    private static TWMob findLaneMob(Track track, Entity clicked) {
        if (clicked == null) return null;
        Set<TWMob> activeMobs = track.getActiveMobs();
        if (activeMobs == null) return null;
        UUID clickedId = clicked.getUniqueId();
        synchronized (activeMobs) {
            for (TWMob mob : activeMobs) {
                if (mob == null) continue;
                if (matchesEntity(mob.getCreature(), clickedId)
                        || matchesEntity(mob.getNavigatableCreature(), clickedId)) {
                    return mob;
                }
            }
        }
        return null;
    }

    private static boolean matchesEntity(Entity entity, UUID uuid) {
        return entity != null && entity.getUniqueId().equals(uuid);
    }

    /**
     * Builds the same label the summon menu uses: localised mob name plus the
     * income-evolution stars shown after it (for example "Piggy Bank ★").
     */
    private static Component displayedMobLabel(Player player, MobState state, int income) {
        Component name = DisplayNames.mob(player, state.getMobType(), state.getName());
        String stars = state.getIncomeEvolutionText(income).trim();
        if (stars.isEmpty()) return name;
        return Component.text().append(name)
                .append(Component.text(" " + stars, NamedTextColor.AQUA))
                .build();
    }

    /** Refreshes an open summon menu after auto-summon turned itself off. */
    private static void refreshSummonMenu(Player player) {
        Inventory top = player.getOpenInventory().getTopInventory();
        if (top != null && top.getHolder(false) instanceof SummonMobInventory menu) {
            menu.loadInventory();
        }
    }

    /**
     * Maps an advanced mob type back to the base (shop) type it evolved from.
     * Returns null for unsummonable/unknown types (e.g. MINI_ZOMBIE).
     */
    private static MobType resolveBaseType(MobStates mobStates, MobType clickedType) {
        MobState clickedState = mobStates.getMobState(clickedType);
        if (clickedState == null) return null;
        if (!clickedState.isAdvanced()) {
            return clickedState.isSummonable() ? clickedType : null;
        }
        for (Map.Entry<MobType, MobState> entry : mobStates.getEntrySet()) {
            MobState candidate = entry.getValue();
            if (candidate == null || candidate.isAdvanced() || !candidate.isSummonable()) continue;
            if (candidate.getAdvancedForm() == clickedType) return entry.getKey();
        }
        return null;
    }

    private static final class AutoSummonState {
        private final MobType baseType;
        /** True when the mode was enabled while the monster was already evolved. */
        private final boolean startedEvolved;
        private long lastFailureNotifyMillis;
        private boolean unlockNotified;

        private AutoSummonState(MobType baseType, boolean startedEvolved) {
            this.baseType = baseType;
            this.startedEvolved = startedEvolved;
        }
    }
}
