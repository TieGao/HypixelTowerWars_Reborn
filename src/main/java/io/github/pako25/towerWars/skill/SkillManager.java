package io.github.pako25.towerWars.skill;

import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.tower.TowerType;
import io.github.pako25.towerWars.api.event.TowerWarsSkillCastEvent;
import io.github.pako25.towerWars.api.event.TowerWarsSkillSelectEvent;
import io.github.pako25.towerWars.application.api.ApiSnapshots;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.application.skill.FireballSkillHandler;
import io.github.pako25.towerWars.application.skill.OverChargeBuffService;
import io.github.pako25.towerWars.application.skill.PortalSkillHandler;
import io.github.pako25.towerWars.application.skill.SkillBehaviorDispatcher;
import io.github.pako25.towerWars.application.skill.SkillConfigAccess;
import io.github.pako25.towerWars.application.skill.SkillContexts;
import io.github.pako25.towerWars.application.skill.SkillFeedbackThrottle;
import io.github.pako25.towerWars.application.skill.SkillItemService;
import io.github.pako25.towerWars.application.skill.SkillLoreBuilder;
import io.github.pako25.towerWars.application.skill.SkillLaneSupport;
import io.github.pako25.towerWars.application.skill.SkillSelectionStore;
import io.github.pako25.towerWars.application.skill.SkillSelectionPolicy;
import io.github.pako25.towerWars.content.skill.SkillBehavior;
import io.github.pako25.towerWars.domain.session.SessionScope;
import io.github.pako25.towerWars.domain.skill.SkillDefinition;
import io.github.pako25.towerWars.domain.skill.SkillRegistry;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application orchestration for player skills: selection, cooldowns,
 * persistence and cast dispatch through the {@link SkillRegistry} and
 * {@link SkillBehavior} SPI. Stateful gameplay lives in extracted collaborators.
 *
 * <p>Cooldowns use {@code Game.tickCounter} (4 increments per second), so they
 * pause with the game and reset when a new game starts.</p>
 */
public final class SkillManager implements Listener {
    private static SkillManager INSTANCE;
    private static final long CAST_DEDUPE_MILLIS = 100L;

    private final SkillRegistry registry = SkillRegistry.builtins();
    private final SkillConfigAccess config = new SkillConfigAccess.FromCustomConfig();
    private final SkillSelectionStore store = new SkillSelectionStore();
    private final SkillBehaviorDispatcher behaviors = new SkillBehaviorDispatcher();
    private final SkillFeedbackThrottle feedback = new SkillFeedbackThrottle();
    private final Map<UUID, Long> lastSuccessfulCastMillis = new HashMap<>();
    private SkillItemService items;
    private SkillContexts contexts;
    private FireballSkillHandler fireballs;
    private PortalSkillHandler portals;
    private OverChargeBuffService overcharges;
    private JavaPlugin plugin;
    private BukkitTask tickTask;
    private boolean listenersRegistered;
    private int taskRuns;

    private SkillManager() {
    }
    public static SkillManager getInstance() {
        if (INSTANCE == null) INSTANCE = new SkillManager();
        return INSTANCE;
    }
    /** Clears the singleton on plugin disable so a re-enable gets a fresh instance. */
    public static synchronized void resetInstance() {
        INSTANCE = null;
    }
    public SkillRegistry getRegistry() {
        return registry;
    }
    public SkillConfigAccess getConfigAccess() {
        return config;
    }
    public void registerBehavior(String behaviorId, SkillBehavior behavior) {
        behaviors.register(behaviorId, behavior);
    }
    public void start(JavaPlugin plugin) {
        if (plugin == null) return;
        this.plugin = plugin;
        store.start(plugin);
        items = new SkillItemService(plugin, registry, config, this::remainingCooldownSeconds, this::getActiveSkillId);
        fireballs = new FireballSkillHandler();
        portals = new PortalSkillHandler(feedback::sendThrottled);
        overcharges = new OverChargeBuffService(feedback::sendThrottled);
        contexts = new SkillContexts(plugin, config, feedback::sendThrottled, fireballs, portals, overcharges);
        lastSuccessfulCastMillis.clear();
        feedback.clearAll();
        items.clearCache();
        taskRuns = 0;
        if (!listenersRegistered) {
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
            listenersRegistered = true;
        }
        if (tickTask != null) tickTask.cancel();
        // Five server ticks matches Game.tickGame's cadence (4 game ticks/sec).
        tickTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
    }
    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (contexts != null) behaviors.cleanupAll(registry, contexts, "stop");
        if (fireballs != null) fireballs.clear();
        if (portals != null) portals.clear();
        store.stop();
        if (listenersRegistered && plugin != null) {
            HandlerList.unregisterAll(this);
            listenersRegistered = false;
        }
        lastSuccessfulCastMillis.clear();
        feedback.clearAll();
        if (items != null) items.clearCache();
    }

    public boolean isEnabled(SkillType skill) {
        return skill != null && config.isEnabled(skill.configKey());
    }
    public int getCooldownSeconds(SkillType skill) {
        if (skill == null) return 0;
        SkillDefinition def = registry.get(skill.configKey());
        return def == null ? Math.max(0, skill.defaultCooldownSeconds()) : config.cooldownSeconds(def);
    }
    /** Configured default skill, or the first enabled skill when it is disabled/invalid. */
    public SkillType getDefaultSkill() {
        SkillType configured = SkillType.fromString(config.defaultSkillId());
        if (configured != null && config.isEnabled(configured.configKey())) return configured;
        for (SkillType skill : SkillType.values()) {
            if (config.isEnabled(skill.configKey())) return skill;
        }
        return configured != null ? configured : SkillType.FIREBALL;
    }
    /** Active skill id from TWPlayer, skills-data.yml or config (any registered id). */
    public String getActiveSkillId(TWPlayer twPlayer) {
        if (twPlayer == null) return config.defaultSkillId();
        SkillType selected = twPlayer.getSkillType();
        if (selected != null) return selected.configKey();
        String stored = store.get(twPlayer.getPlayer().getUniqueId());
        if (stored == null || !registry.contains(stored)) stored = getDefaultSkill().configKey();
        twPlayer.setSkillType(SkillType.fromString(stored));
        return stored;
    }
    public SkillType getActiveSkill(TWPlayer twPlayer) {
        if (twPlayer == null) return getDefaultSkill();
        SkillType selected = twPlayer.getSkillType();
        if (selected != null) return selected;
        SkillType mapped = SkillType.fromString(getActiveSkillId(twPlayer));
        return mapped != null ? mapped : getDefaultSkill();
    }
    public int remainingCooldownSeconds(TWPlayer twPlayer) {
        if (twPlayer == null || !twPlayer.isInGame() || twPlayer.getGame() == null) return 0;
        return SkillRules.remainingSeconds(twPlayer.getSkillReadyTick(), twPlayer.getGame().getTickCounter());
    }
    public boolean selectSkill(TWPlayer twPlayer, SkillType skill) {
        return skill != null && selectSkillById(twPlayer, skill.configKey());
    }
    /** Selects any registered skill id and persists it through {@link SkillSelectionStore}. */
    public boolean selectSkillById(TWPlayer twPlayer, String skillId) {
        SkillDefinition def = registry.get(skillId);
        if (twPlayer == null || def == null) return false;
        if (!SkillSelectionPolicy.canSelect(twPlayer, getActiveSkill(twPlayer).nameKey())) return false;
        Player player = twPlayer.getPlayer();
        if (!config.isEnabled(def.id())) {
            player.sendMessage(Lang.c(player, "skill.disabled", Lang.c(player, def.nameKey())));
            return false;
        }
        // Cancellable API event: fired after every guard passed and before the
        // selection is stored or applied to the player.
        SessionScope scope = twPlayer.scope();
        if (!GameEvents.fireCancellable(new TowerWarsSkillSelectEvent(
                player.getUniqueId(), scope.matchId(), scope.arenaName(),
                ApiSnapshots.uuidOrNull(scope.laneId()),
                getActiveSkillId(twPlayer), def.id()))) {
            return false;
        }
        store.put(player.getUniqueId(), def.id());
        twPlayer.setSkillType(SkillType.fromString(def.id()));
        player.sendMessage(Lang.c(player, "skill.selected", Lang.c(player, def.nameKey())));
        return true;
    }
    public void openMenu(TWPlayer twPlayer) {
        if (twPlayer == null || plugin == null) return;
        if (!SkillSelectionPolicy.canSelect(twPlayer, getActiveSkill(twPlayer).nameKey())) return;
        twPlayer.getPlayer().openInventory(new SkillMenuInventory(plugin, twPlayer).getInventory());
    }

    public void onGameStart(TWPlayer twPlayer) {
        if (twPlayer == null) return;
        clearPerPlayerState(twPlayer);
        giveSkillItem(twPlayer, getActiveSkillId(twPlayer));
    }
    public void onGameEnd(TWPlayer twPlayer, Track track) {
        if (twPlayer != null) clearPerPlayerState(twPlayer);
        // In team mode a member may leave while the lane keeps running.
        boolean laneContinuesWithoutThisPlayer = track != null
                && track.isAlive() && !track.getMembers().contains(twPlayer);
        if (track != null && !laneContinuesWithoutThisPlayer) {
            if (fireballs != null) fireballs.removeForTrack(track);
            if (portals != null) portals.removeForTrack(track);
            if (overcharges != null) overcharges.clearForTrack(track);
        }
        if (contexts != null) behaviors.cleanupAll(registry, contexts, "game_end");
    }
    /**
     * Clears round-scoped skill effects for one lane between rounds of a
     * multi-round match. Towers and monsters are reset separately by the lane;
     * here only the track-keyed skill entities (portals, fireballs, overcharge
     * buffs) are removed and the lane's members get their skill cooldown back
     * for the new round. The selected skill and player session are preserved.
     */
    public void onRoundReset(Track track) {
        if (track == null) return;
        if (fireballs != null) fireballs.removeForTrack(track);
        if (portals != null) portals.removeForTrack(track);
        if (overcharges != null) overcharges.clearForTrack(track);
        for (TWPlayer member : track.getMembers()) {
            if (member != null) member.resetSkillCooldown();
        }
    }

    public void onPlayerLeave(TWPlayer twPlayer) {
        if (twPlayer == null) return;
        clearPerPlayerState(twPlayer);
        if (items != null) items.removeSkillItems(twPlayer.getPlayer());
        if (contexts != null) behaviors.cleanupAll(registry, contexts, "player_leave");
    }
    private void clearPerPlayerState(TWPlayer twPlayer) {
        UUID uuid = twPlayer.getPlayer().getUniqueId();
        twPlayer.resetSkillCooldown();
        lastSuccessfulCastMillis.remove(uuid);
        feedback.clear(uuid);
        if (items != null) items.clearCache(uuid);
    }
    private void giveSkillItem(TWPlayer twPlayer, String skillId) {
        if (items != null) items.giveSkillItem(twPlayer, skillId);
    }

    public void tick() {
        try {
            taskRuns++;
            if (fireballs != null) fireballs.tick();
            if (portals != null) portals.tick(config);
            if (overcharges != null) overcharges.tick(SkillLaneSupport.activeTracks());
            if (contexts != null) behaviors.tickExtensions(contexts);
            if (taskRuns % 4 == 0) refreshAllLore();
        } catch (RuntimeException ex) {
            if (plugin != null) plugin.getLogger().warning("Skill tick failed: " + ex);
        }
    }
    public void refreshAllLore() {
        if (items != null) items.refreshAllLore(TWPlayer.getTWPlayerCollection());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        handleSkillItemUse(event);
    }
    public void handleSkillItemUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        // Main hand only: prevents offhand false positives and double handling.
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (plugin == null || !ItemIdentity.is(item, plugin, ItemIdentity.SKILL_ITEM)) return;
        event.setCancelled(true);
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        handleSkillItemUse(player, null, event.getClickedBlock());
    }
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        handleSkillEntityUse(event);
    }
    /**
     * Paper 26.x dispatches entity right-clicks as PlayerInteractAtEntityEvent, which has
     * its own HandlerList and never reaches PlayerInteractEntityEvent handlers. Handle it
     * here as well; handleSkillItemUse's 100ms dedupe and cooldown prevent double casts
     * when PlayerInteractEvent is emitted for the same right-click.
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerInteractAtEntity(org.bukkit.event.player.PlayerInteractAtEntityEvent event) {
        handleSkillEntityUse(event);
    }
    private void handleSkillEntityUse(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        if (plugin == null || !ItemIdentity.is(item, plugin, ItemIdentity.SKILL_ITEM)) return;
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame()) return;
        if (getActiveSkill(twPlayer) != SkillType.OVERCHARGE) return;
        Track track = twPlayer.getTrack();
        if (track == null || OverChargeBuffService.findTowerByEntity(track, event.getRightClicked()) == null) return;
        event.setCancelled(true);
        handleSkillItemUse(player, event.getRightClicked(), null);
    }
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onExplosionPrime(ExplosionPrimeEvent event) {
        if (fireballs != null) fireballs.onExplosionPrime(event);
    }
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (fireballs != null) fireballs.onEntityExplode(event);
    }
    /** Resolves guards/cooldown and dispatches the cast to the registered behaviour. */
    public void handleSkillItemUse(Player player, Entity clickedEntity, Block clickedBlock) {
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame() || twPlayer.getTrack() == null || twPlayer.getGame() == null) {
            feedback.sendThrottled(player, "skill.not_in_game");
            return;
        }
        if (!twPlayer.getTrack().isAlive()) {
            // Eliminated for the current round in a multi-round match: the
            // player stays in the arena but cannot cast until the round resets.
            feedback.sendThrottled(player, "track.dead");
            return;
        }
        if (!player.hasPermission("towerwars.skill")) {
            feedback.sendThrottled(player, "skill.no_permission");
            return;
        }
        if (player.isDead()) {
            feedback.sendThrottled(player, "skill.dead");
            return;
        }
        long now = System.currentTimeMillis();
        Long lastSuccess = lastSuccessfulCastMillis.get(player.getUniqueId());
        if (lastSuccess != null && now - lastSuccess < CAST_DEDUPE_MILLIS) return;

        String skillId = getActiveSkillId(twPlayer);
        SkillDefinition def = registry.get(skillId);
        if (def == null || !config.isEnabled(def.id())) {
            feedback.sendThrottled(player, "skill.disabled",
                    def == null ? skillId : Lang.c(player, def.nameKey()));
            return;
        }
        int currentTick = twPlayer.getGame().getTickCounter();
        int remaining = SkillRules.remainingSeconds(twPlayer.getSkillReadyTick(), currentTick);
        if (remaining > 0) {
            feedback.sendThrottled(player, "skill.cooldown", Lang.c(player, def.nameKey()), remaining);
            return;
        }
        int cooldownSeconds = config.cooldownSeconds(def);
        // Cancellable API event: fired after every guard passed and before the
        // skill behaviour runs or its cooldown is applied.
        SessionScope scope = twPlayer.scope();
        if (!GameEvents.fireCancellable(new TowerWarsSkillCastEvent(
                player.getUniqueId(), scope.matchId(), scope.arenaName(),
                ApiSnapshots.uuidOrNull(scope.laneId()), def.id(), cooldownSeconds))) {
            return;
        }
        contexts.resetForCast(twPlayer, player, twPlayer.getTrack(), twPlayer.getGame(),
                def.id(), clickedEntity, clickedBlock);
        if (!behaviors.get(def.behaviorId()).cast(contexts.cast())) return;

        twPlayer.setSkillReadyTick(SkillRules.readyTick(currentTick, cooldownSeconds));
        lastSuccessfulCastMillis.put(player.getUniqueId(), now);
        if (items != null) {
            items.clearCache(player.getUniqueId());
            items.refreshSkillItem(twPlayer, def);
        }
    }
}
