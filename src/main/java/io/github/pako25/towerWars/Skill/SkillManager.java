package io.github.pako25.towerWars.Skill;

import io.github.pako25.towerWars.Arena.MobType;
import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Audio.GameSounds;
import io.github.pako25.towerWars.Audio.SoundCue;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.Tower.TowerType;
import io.github.pako25.towerWars.Player.DisplayNames;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owns player-skill selection, cooldowns, casting and the short-lived skill
 * entities (Fireball projectiles and Cosmic Anomaly portals).
 *
 * <p>All mutable state is touched on the server main thread. Cooldowns use
 * {@code Game.tickCounter} (4 increments per second), so they pause with the
 * game and reset when a new game starts.</p>
 */
public final class SkillManager implements Listener {

    private static SkillManager INSTANCE;

    private static final String DATA_FILE_NAME = "skills-data.yml";
    private static final long CAST_DEDUPE_MILLIS = 100L;
    private static final long FAILURE_FEEDBACK_THROTTLE_MILLIS = 750L;
    private static final long FIREBALL_MAX_LIFETIME_MILLIS = 15000L;
    private static final double OVERCHARGE_SIGHT_MIN_DOT = 0.95;
    private static final double OVERCHARGE_MAX_DISTANCE = 30.0;

    private final Map<UUID, SkillType> selections = new HashMap<>();
    private final Map<UUID, FireballData> fireballs = new HashMap<>();
    private final List<Portal> portals = new ArrayList<>();
    private final Map<UUID, Long> lastSuccessfulCastMillis = new HashMap<>();
    private final Map<UUID, Long> lastFailureFeedbackMillis = new HashMap<>();
    private final Map<UUID, Integer> lastLoreSeconds = new HashMap<>();

    private JavaPlugin plugin;
    private File dataFile;
    private BukkitTask tickTask;
    private SkillMenuListener menuListener;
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

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /**
     * Loads saved selections, registers the interaction and menu listeners and
     * starts the repeating portal/lore task. Safe to call again: the old task
     * is cancelled first and listeners are only registered once.
     */
    public void start(JavaPlugin plugin) {
        if (plugin == null) return;
        this.plugin = plugin;
        loadData();
        fireballs.clear();
        clearPortalVisuals();
        lastSuccessfulCastMillis.clear();
        lastFailureFeedbackMillis.clear();
        lastLoreSeconds.clear();
        taskRuns = 0;

        if (!listenersRegistered) {
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
            menuListener = new SkillMenuListener();
            plugin.getServer().getPluginManager().registerEvents(menuListener, plugin);
            listenersRegistered = true;
        }
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        // Five server ticks matches Game.tickGame's cadence (4 game ticks/sec).
        tickTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
    }

    /** Saves selections, cancels the task and unregisters listeners. */
    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        saveData();
        if (listenersRegistered && plugin != null) {
            HandlerList.unregisterAll(this);
            if (menuListener != null) HandlerList.unregisterAll(menuListener);
            listenersRegistered = false;
        }
        fireballs.clear();
        clearPortalVisuals();
        lastSuccessfulCastMillis.clear();
        lastFailureFeedbackMillis.clear();
        lastLoreSeconds.clear();
    }

    private void loadData() {
        selections.clear();
        if (plugin == null) return;
        dataFile = new File(plugin.getDataFolder(), DATA_FILE_NAME);
        if (!dataFile.exists()) return;
        try {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
            ConfigurationSection players = yml.getConfigurationSection("players");
            if (players == null) return;
            for (String rawUuid : players.getKeys(false)) {
                SkillType skill = SkillType.fromString(players.getString(rawUuid));
                if (skill == null) continue;
                try {
                    selections.put(UUID.fromString(rawUuid), skill);
                } catch (IllegalArgumentException ignored) {
                    // Ignore a malformed UUID rather than failing startup.
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not read " + DATA_FILE_NAME + ": " + ex.getMessage());
        }
    }

    private void saveData() {
        if (plugin == null) return;
        try {
            if (dataFile == null) dataFile = new File(plugin.getDataFolder(), DATA_FILE_NAME);
            File parent = dataFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                plugin.getLogger().warning("Could not create the plugin data folder for " + DATA_FILE_NAME);
                return;
            }
            YamlConfiguration yml = new YamlConfiguration();
            for (Map.Entry<UUID, SkillType> entry : selections.entrySet()) {
                yml.set("players." + entry.getKey(), entry.getValue().configKey());
            }
            yml.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save " + DATA_FILE_NAME + ": " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Configuration helpers (read live so /towerwars config reload works)
    // ------------------------------------------------------------------

    private FileConfiguration skillsConfig() {
        try {
            return CustomConfig.getFileConfiguration("skills");
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private int intValue(String path, int def) {
        FileConfiguration cfg = skillsConfig();
        return cfg == null ? def : cfg.getInt(path, def);
    }

    private double doubleValue(String path, double def) {
        FileConfiguration cfg = skillsConfig();
        return cfg == null ? def : cfg.getDouble(path, def);
    }

    private boolean booleanValue(String path, boolean def) {
        FileConfiguration cfg = skillsConfig();
        return cfg == null ? def : cfg.getBoolean(path, def);
    }

    public boolean isEnabled(SkillType skill) {
        if (skill == null) return false;
        FileConfiguration cfg = skillsConfig();
        return cfg == null || cfg.getBoolean(skill.configKey() + ".enabled", true);
    }

    public int getCooldownSeconds(SkillType skill) {
        if (skill == null) return 0;
        return Math.max(0, intValue(skill.configKey() + ".cooldown_seconds", skill.defaultCooldownSeconds()));
    }

    /**
     * The configured default skill, or the first enabled skill when the
     * configured default is disabled/invalid. Falls back to Fireball when
     * every skill is disabled so the enum never returns null.
     */
    public SkillType getDefaultSkill() {
        FileConfiguration cfg = skillsConfig();
        String configuredRaw = cfg == null ? "fireball" : cfg.getString("default_skill", "fireball");
        SkillType configured = SkillType.fromString(configuredRaw);
        if (configured != null && isEnabled(configured)) return configured;
        for (SkillType skill : SkillType.values()) {
            if (isEnabled(skill)) return skill;
        }
        return configured != null ? configured : SkillType.FIREBALL;
    }

    /**
     * The skill the player will use: their saved/selected skill, otherwise the
     * configured default. Resolving it also writes it to the TWPlayer field so
     * the rest of the player code has one source of truth for this session.
     */
    public SkillType getActiveSkill(TWPlayer twPlayer) {
        if (twPlayer == null) return getDefaultSkill();
        SkillType selected = twPlayer.getSkillType();
        if (selected != null) return selected;
        UUID uuid = twPlayer.getPlayer().getUniqueId();
        selected = selections.get(uuid);
        if (selected == null) selected = getDefaultSkill();
        twPlayer.setSkillType(selected);
        return selected;
    }

    // ------------------------------------------------------------------
    // Selection / menu
    // ------------------------------------------------------------------

    /**
     * Selects a skill for a player who is not currently in a game. Selections
     * are saved immediately to skills-data.yml and survive restarts.
     *
     * @return true when the selection changed
     */
    public boolean selectSkill(TWPlayer twPlayer, SkillType skill) {
        if (twPlayer == null || skill == null) return false;
        Player player = twPlayer.getPlayer();
        if (!player.hasPermission("towerwars.skill")) {
            player.sendMessage(Lang.c(player, "skill.no_permission"));
            return false;
        }
        if (twPlayer.isInGame() || twPlayer.isSpectating()) {
            player.sendMessage(Lang.c(player, "skill.locked_in_game"));
            player.sendMessage(Lang.c(player, "skill.current", Lang.c(player, getActiveSkill(twPlayer).nameKey())));
            return false;
        }
        if (twPlayer.isInEditor()) {
            player.sendMessage(Lang.c(player, "command.in_editor"));
            return false;
        }
        if (!isEnabled(skill)) {
            player.sendMessage(Lang.c(player, "skill.disabled", Lang.c(player, skill.nameKey())));
            return false;
        }
        selections.put(player.getUniqueId(), skill);
        twPlayer.setSkillType(skill);
        saveData();
        player.sendMessage(Lang.c(player, "skill.selected", Lang.c(player, skill.nameKey())));
        return true;
    }

    /** Opens the selection menu, or reports the locked skill while in a game. */
    public void openMenu(TWPlayer twPlayer) {
        if (twPlayer == null) return;
        Player player = twPlayer.getPlayer();
        if (!player.hasPermission("towerwars.skill")) {
            player.sendMessage(Lang.c(player, "skill.no_permission"));
            return;
        }
        if (twPlayer.isInGame() || twPlayer.isSpectating()) {
            player.sendMessage(Lang.c(player, "skill.locked_in_game"));
            player.sendMessage(Lang.c(player, "skill.current", Lang.c(player, getActiveSkill(twPlayer).nameKey())));
            return;
        }
        if (twPlayer.isInEditor()) {
            player.sendMessage(Lang.c(player, "command.in_editor"));
            return;
        }
        if (plugin == null) return;
        player.openInventory(new SkillMenuInventory(plugin, twPlayer).getInventory());
    }

    // ------------------------------------------------------------------
    // Game lifecycle hooks (called by TWPlayer)
    // ------------------------------------------------------------------

    /** Resets the cooldown, resolves the active skill and gives the skill item. */
    public void onGameStart(TWPlayer twPlayer) {
        if (twPlayer == null) return;
        twPlayer.resetSkillCooldown();
        lastSuccessfulCastMillis.remove(twPlayer.getPlayer().getUniqueId());
        lastFailureFeedbackMillis.remove(twPlayer.getPlayer().getUniqueId());
        lastLoreSeconds.remove(twPlayer.getPlayer().getUniqueId());
        SkillType skill = getActiveSkill(twPlayer);
        giveSkillItem(twPlayer, skill);
    }

    /**
     * Clears per-player skill state when a lane ends. Portals owned by the
     * lane and fireballs cast from it are removed so nothing leaks into the
     * next game.
     */
    public void onGameEnd(TWPlayer twPlayer, Track track) {
        if (twPlayer != null) {
            UUID uuid = twPlayer.getPlayer().getUniqueId();
            twPlayer.resetSkillCooldown();
            lastSuccessfulCastMillis.remove(uuid);
            lastFailureFeedbackMillis.remove(uuid);
            lastLoreSeconds.remove(uuid);
        }
        // In team mode a single member may leave while the lane keeps running.
        // GameManager removes that member from Track before calling gameEnd, so
        // "track is alive and no longer lists this player" means the lane-owned
        // portals/fireballs must stay for the teammate.
        boolean laneContinuesWithoutThisPlayer = track != null
                && track.isAlive()
                && !track.getMembers().contains(twPlayer);
        if (track != null && !laneContinuesWithoutThisPlayer) {
            UUID trackUuid = track.getUUID();
            Iterator<Portal> portalIterator = portals.iterator();
            while (portalIterator.hasNext()) {
                Portal portal = portalIterator.next();
                if (portal.track == track || portal.track.getUUID().equals(trackUuid)) {
                    removePortalVisuals(portal);
                    portalIterator.remove();
                }
            }
            Iterator<Map.Entry<UUID, FireballData>> iterator = fireballs.entrySet().iterator();
            while (iterator.hasNext()) {
                FireballData data = iterator.next().getValue();
                if (data.track == track || data.track.getUUID().equals(trackUuid)) {
                    removeProjectile(data.projectile);
                    iterator.remove();
                }
            }
        }
    }

    /** Clears transient per-player state and removes any leftover skill items. */
    public void onPlayerLeave(TWPlayer twPlayer) {
        if (twPlayer == null) return;
        UUID uuid = twPlayer.getPlayer().getUniqueId();
        twPlayer.resetSkillCooldown();
        lastSuccessfulCastMillis.remove(uuid);
        lastFailureFeedbackMillis.remove(uuid);
        lastLoreSeconds.remove(uuid);
        removeSkillItems(twPlayer.getPlayer());
    }

    private void removeSkillItems(Player player) {
        if (plugin == null || player == null) return;
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (ItemIdentity.is(contents[slot], plugin, ItemIdentity.SKILL_ITEM)) {
                player.getInventory().setItem(slot, null);
            }
        }
        if (ItemIdentity.is(player.getInventory().getItemInOffHand(), plugin, ItemIdentity.SKILL_ITEM)) {
            player.getInventory().setItemInOffHand(null);
        }
    }

    // ------------------------------------------------------------------
    // Skill item
    // ------------------------------------------------------------------

    private void giveSkillItem(TWPlayer twPlayer, SkillType skill) {
        if (plugin == null || twPlayer == null) return;
        Player player = twPlayer.getPlayer();
        player.getInventory().addItem(buildSkillItem(player, twPlayer, skill));
    }

    private ItemStack buildSkillItem(Player player, TWPlayer twPlayer, SkillType skill) {
        ItemStack item = new ItemStack(Material.BLAZE_ROD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Lang.c(player, "skill.item.name", Lang.c(player, skill.nameKey())));
            List<Component> lore = new ArrayList<>(Lang.list(player, "skill.item.lore",
                    Lang.c(player, skill.descriptionKey()),
                    getCooldownSeconds(skill)));
            int remaining = remainingCooldownSeconds(twPlayer);
            if (remaining > 0) {
                lore.add(Lang.c(player, "skill.item.lore_cooldown", remaining));
            } else {
                lore.add(Lang.c(player, "skill.item.lore_ready"));
            }
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        ItemIdentity.mark(item, plugin, ItemIdentity.SKILL_ITEM);
        return item;
    }

    /** Rebuilds the skill item in place, keeping its current inventory slot. */
    private void refreshSkillItem(Player player, TWPlayer twPlayer, SkillType skill) {
        if (plugin == null || player == null || twPlayer == null) return;
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (ItemIdentity.is(contents[slot], plugin, ItemIdentity.SKILL_ITEM)) {
                player.getInventory().setItem(slot, buildSkillItem(player, twPlayer, skill));
                return;
            }
        }
    }

    private int remainingCooldownSeconds(TWPlayer twPlayer) {
        if (twPlayer == null || !twPlayer.isInGame() || twPlayer.getGame() == null) return 0;
        return SkillRules.remainingSeconds(twPlayer.getSkillReadyTick(), twPlayer.getGame().getTickCounter());
    }

    // ------------------------------------------------------------------
    // Repeating task
    // ------------------------------------------------------------------

    private void tick() {
        try {
            taskRuns++;
            cleanupStaleFireballs();
            tickPortals();
            if (taskRuns % 4 == 0) {
                refreshAllLore();
            }
        } catch (RuntimeException ex) {
            if (plugin != null) plugin.getLogger().warning("Skill tick failed: " + ex);
        }
    }

    private void cleanupStaleFireballs() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, FireballData>> iterator = fireballs.entrySet().iterator();
        while (iterator.hasNext()) {
            FireballData data = iterator.next().getValue();
            if (now - data.createdAtMillis > FIREBALL_MAX_LIFETIME_MILLIS
                    || data.track == null || !data.track.isAlive()) {
                removeProjectile(data.projectile);
                iterator.remove();
            }
        }
    }

    private void removeProjectile(Fireball fireball) {
        if (fireball != null && fireball.isValid()) {
            fireball.remove();
        }
    }

    private void refreshAllLore() {
        for (TWPlayer twPlayer : new ArrayList<>(TWPlayer.getTWPlayerCollection())) {
            try {
                Player player = twPlayer.getPlayer();
                if (player == null || !player.isOnline() || !twPlayer.isInGame() || twPlayer.getGame() == null) continue;
                UUID uuid = player.getUniqueId();
                int remaining = remainingCooldownSeconds(twPlayer);
                Integer previous = lastLoreSeconds.get(uuid);
                if (previous != null && previous == remaining) continue;
                SkillType skill = getActiveSkill(twPlayer);
                refreshSkillItem(player, twPlayer, skill);
                lastLoreSeconds.put(uuid, remaining);
            } catch (RuntimeException ignored) {
                // One broken player must not stop lore updates for everyone else.
            }
        }
    }

    // ------------------------------------------------------------------
    // Interaction
    // ------------------------------------------------------------------

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!ItemIdentity.is(item, plugin, ItemIdentity.SKILL_ITEM)) return;
        event.setCancelled(true);
        handleSkillItemUse(player, null, event.getClickedBlock());
    }

    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!ItemIdentity.is(item, plugin, ItemIdentity.SKILL_ITEM)) return;
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame()) return;
        if (getActiveSkill(twPlayer) != SkillType.OVERCHARGE) return;
        Track track = twPlayer.getTrack();
        if (track == null) return;
        // Only intercept clicks on a tower entity. Clicking a monster with a
        // skill item keeps the existing right-click auto-summon behaviour.
        if (findTowerByEntity(track, event.getRightClicked()) == null) return;
        event.setCancelled(true);
        handleSkillItemUse(player, event.getRightClicked(), null);
    }

    private void handleSkillItemUse(Player player, Entity clickedEntity, Block clickedBlock) {
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame() || twPlayer.getTrack() == null || twPlayer.getGame() == null) {
            sendThrottled(player, "skill.not_in_game");
            return;
        }
        if (!player.hasPermission("towerwars.skill")) {
            sendThrottled(player, "skill.no_permission");
            return;
        }
        if (player.isDead()) {
            sendThrottled(player, "skill.dead");
            return;
        }

        long now = System.currentTimeMillis();
        Long lastSuccess = lastSuccessfulCastMillis.get(player.getUniqueId());
        if (lastSuccess != null && now - lastSuccess < CAST_DEDUPE_MILLIS) return;

        SkillType skill = getActiveSkill(twPlayer);
        if (!isEnabled(skill)) {
            sendThrottled(player, "skill.disabled", Lang.c(player, skill.nameKey()));
            return;
        }

        Game game = twPlayer.getGame();
        int currentTick = game.getTickCounter();
        int remaining = SkillRules.remainingSeconds(twPlayer.getSkillReadyTick(), currentTick);
        if (remaining > 0) {
            sendThrottled(player, "skill.cooldown", Lang.c(player, skill.nameKey()), remaining);
            return;
        }

        boolean cast;
        switch (skill) {
            case FIREBALL -> cast = castFireball(twPlayer, player);
            case FREEZE -> cast = castFreeze(twPlayer, player);
            case NUKE -> cast = castNuke(twPlayer, player);
            case COSMIC_ANOMALY -> cast = castCosmicAnomaly(twPlayer, player, clickedBlock);
            case OVERCHARGE -> cast = castOvercharge(twPlayer, player, clickedEntity, clickedBlock);
            default -> cast = false;
        }
        if (!cast) return;

        twPlayer.setSkillReadyTick(SkillRules.readyTick(currentTick, getCooldownSeconds(skill)));
        lastSuccessfulCastMillis.put(player.getUniqueId(), now);
        lastLoreSeconds.remove(player.getUniqueId());
        refreshSkillItem(player, twPlayer, skill);
    }

    // ------------------------------------------------------------------
    // Fireball
    // ------------------------------------------------------------------

    private boolean castFireball(TWPlayer twPlayer, Player player) {
        Track track = twPlayer.getTrack();
        Game game = twPlayer.getGame();
        if (track == null || game == null) return false;

        int damage = Math.max(1, intValue("fireball.damage", 100000));
        double radius = Math.max(0.5, doubleValue("fireball.radius", 4.0));
        double speed = Math.max(0.1, doubleValue("fireball.speed", 1.2));

        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection().clone().normalize();
        Location spawn = eye.clone().add(direction.clone().multiply(1.0));
        World world = spawn.getWorld();
        if (world == null) return false;

        Entity spawned = world.spawnEntity(spawn, EntityType.FIREBALL);
        if (!(spawned instanceof Fireball fireball)) {
            spawned.remove();
            return false;
        }
        fireball.setShooter(player);
        fireball.setDirection(direction);
        fireball.setIsIncendiary(false);
        fireball.setYield(1.0F);
        fireball.setVelocity(direction.clone().multiply(speed));
        fireballs.put(fireball.getUniqueId(), new FireballData(
                fireball, player.getUniqueId(), track, game, damage, radius, System.currentTimeMillis()));
        GameSounds.play(player, SoundCue.SKILL_FIREBALL_CAST);
        return true;
    }

    @EventHandler
    public void onExplosionPrime(ExplosionPrimeEvent event) {
        Entity entity = event.getEntity();
        FireballData data = fireballs.remove(entity.getUniqueId());
        if (data == null) return;

        // LargeFireball only calls EntityExplodeEvent when mobGriefing allows
        // the explosion to interact with blocks. The arena worlds set
        // mobGriefing=false, so relying on EntityExplodeEvent alone made skill
        // fireballs deal no damage there. ExplosionPrimeEvent is fired before
        // that gamerule check; cancelling it also prevents vanilla explosion
        // damage/knockback from bypassing the custom TWMob health system.
        event.setCancelled(true);
        Location center = entity.getLocation().clone();
        if (entity.isValid()) entity.remove();
        resolveFireball(data, center);
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        FireballData data = fireballs.remove(entity.getUniqueId());
        if (data == null) return;

        // Never damage the arena or spread fire. The explosion's visual and
        // gameplay effect are handled below, limited to the caster's own lane.
        event.setCancelled(true);
        if (entity.isValid()) entity.remove();
        resolveFireball(data, event.getLocation());
    }

    private void resolveFireball(FireballData data, Location center) {
        Track track = data.track;
        if (track == null || !track.isAlive()) return;

        int hits = 0;
        for (TWMob mob : snapshotActiveMobs(track)) {
            if (mob == null || !mob.isAlive()) continue;
            Location location = mob.getLocation();
            if (location.getWorld() == null || center.getWorld() == null
                    || !location.getWorld().equals(center.getWorld())) {
                continue;
            }
            if (!SkillRules.isInRadius(
                    location.getX() - center.getX(),
                    location.getY() - center.getY(),
                    location.getZ() - center.getZ(),
                    data.radius)) {
                continue;
            }
            // Fireball is flat skill damage. It still lets a nearby Ghast absorb
            // part of the damage, but it never counts as a tower hit/kill.
            if (mob.takeSkillDamage(data.damage, false)) hits++;
        }

        renderExplosion(center);
        track.playSound(SoundCue.SKILL_FIREBALL_IMPACT);
        Player caster = Bukkit.getPlayer(data.casterId);
        if (caster != null && caster.isOnline()) {
            if (hits > 0) {
                caster.sendMessage(Lang.c(caster, "skill.fireball.hit", hits));
            } else {
                caster.sendMessage(Lang.c(caster, "skill.fireball.miss"));
            }
        }
    }

    private void renderExplosion(Location center) {
        World world = center.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.EXPLOSION_EMITTER, center, 1, 0.0, 0.0, 0.0, 0.0);
        world.spawnParticle(Particle.FLAME, center, 20, 1.0, 0.5, 1.0, 0.02);
        world.spawnParticle(Particle.SMOKE, center, 20, 1.2, 0.6, 1.2, 0.02);
    }

    // ------------------------------------------------------------------
    // Freeze
    // ------------------------------------------------------------------

    private boolean castFreeze(TWPlayer twPlayer, Player player) {
        Track track = twPlayer.getTrack();
        if (track == null) return false;
        List<TWMob> targets = aliveMobs(track);
        if (targets.isEmpty()) {
            sendThrottled(player, "skill.no_targets");
            return false;
        }
        int seconds = Math.max(1, intValue("freeze.duration_seconds", 5));
        int count = 0;
        for (TWMob mob : targets) {
            if (mob == null || !mob.isAlive()) continue;
            // Bypass the Ghast debuff-absorb shield: Freeze must freeze every
            // monster in the lane, including monsters standing next to a Ghast
            // and the Ghast itself. Towers can still attack stunned monsters.
            mob.applySkillStun(seconds);
            count++;
        }
        if (count == 0) {
            sendThrottled(player, "skill.no_targets");
            return false;
        }
        player.sendMessage(Lang.c(player, "skill.freeze.cast", count, seconds));
        track.playSound(SoundCue.SKILL_FREEZE);
        return true;
    }

    // ------------------------------------------------------------------
    // Nuke
    // ------------------------------------------------------------------

    private boolean castNuke(TWPlayer twPlayer, Player player) {
        Track track = twPlayer.getTrack();
        if (track == null) return false;
        List<TWMob> targets = aliveMobs(track);
        if (targets.isEmpty()) {
            sendThrottled(player, "skill.no_targets");
            return false;
        }
        double maxHealthPercent = SkillRules.clampFraction(doubleValue("nuke.max_health_percent", 0.5));
        double deathRiderFraction = SkillRules.clampFraction(doubleValue("nuke.death_rider_multiplier", 0.0));
        boolean ghastImmune = booleanValue("nuke.ghast_immune", true);

        int affected = 0;
        for (TWMob mob : targets) {
            if (mob == null || !mob.isAlive()) continue;
            int damage = SkillRules.nukeDamageForMob(
                    mob.getMaxHealth(),
                    maxHealthPercent,
                    mob.getMobType() == MobType.DEATH_RIDER,
                    deathRiderFraction,
                    mob.getMobType() == MobType.GHAST,
                    ghastImmune);
            if (damage <= 0) continue;
            // Nuke bypasses absorbers; boss immunity is decided above by config.
            if (mob.takeSkillDamage(damage, true)) affected++;
        }
        if (affected == 0) {
            sendThrottled(player, "skill.no_targets");
            return false;
        }
        player.sendMessage(Lang.c(player, "skill.nuke.cast", affected));
        track.playSound(SoundCue.SKILL_NUKE);
        return true;
    }

    // ------------------------------------------------------------------
    // Cosmic Anomaly
    // ------------------------------------------------------------------

    private boolean castCosmicAnomaly(TWPlayer twPlayer, Player player, Block clickedBlock) {
        Track track = twPlayer.getTrack();
        Game game = twPlayer.getGame();
        if (track == null || game == null) return false;
        Block targetBlock = clickedBlock != null ? clickedBlock : player.getTargetBlockExact(30);
        if (targetBlock == null
                || targetBlock.isLiquid()
                || targetBlock.getWorld() == null
                || track.getTrackSpawn().getWorld() == null
                || !targetBlock.getWorld().equals(track.getTrackSpawn().getWorld())
                || !track.isLocationInsideTrackBounds(targetBlock.getLocation())) {
            sendThrottled(player, "skill.cosmic_anomaly.invalid_location");
            return false;
        }

        int size = Math.max(1, intValue("cosmic_anomaly.size", 3));
        int maxSwallow = Math.max(0, intValue("cosmic_anomaly.max_swallow", 5));
        int durationSeconds = Math.max(0, intValue("cosmic_anomaly.portal_duration_seconds", 10));
        Location center = targetBlock.getLocation().add(0.5, 1.0, 0.5);
        int expiresAtTick = game.getTickCounter() + SkillRules.portalDurationTicks(durationSeconds);
        Portal portal = new Portal(track, game, player.getUniqueId(), center, size, maxSwallow, expiresAtTick);
        portals.add(portal);
        spawnPortalVisuals(portal);
        renderPortal(portal);
        track.playSound(SoundCue.SKILL_PORTAL_OPEN);
        player.sendMessage(Lang.c(player, "skill.cosmic_anomaly.portal_created", durationSeconds));
        return true;
    }

    private void tickPortals() {
        if (portals.isEmpty()) return;
        Iterator<Portal> iterator = portals.iterator();
        while (iterator.hasNext()) {
            Portal portal = iterator.next();
            if (portal.track == null || !portal.track.isAlive()
                    || portal.track.getGame() == null || portal.track.getGame() != portal.game) {
                removePortalVisuals(portal);
                iterator.remove();
                continue;
            }
            int now = portal.game.getTickCounter();
            if (SkillRules.isPortalExpired(portal.expiresAtTick, now)) {
                finishPortal(portal);
                removePortalVisuals(portal);
                iterator.remove();
                continue;
            }
            if (SkillRules.canSwallowMore(portal.swallowed, portal.maxSwallow)) {
                swallowMobs(portal);
                if (!SkillRules.canSwallowMore(portal.swallowed, portal.maxSwallow)) {
                    // The original portal vanishes after its fifth monster
                    // (or the configured max). Remove it immediately instead
                    // of leaving a dead visual that swallows nothing.
                    finishPortal(portal);
                    removePortalVisuals(portal);
                    iterator.remove();
                    continue;
                }
            }
            renderPortal(portal);
        }
    }

    private void swallowMobs(Portal portal) {
        boolean rewardOnSwallow = booleanValue("cosmic_anomaly.reward_on_swallow", true);
        boolean bossImmune = booleanValue("cosmic_anomaly.boss_immune", true);
        int swallowedNow = 0;
        for (TWMob mob : snapshotActiveMobs(portal.track)) {
            if (!SkillRules.canSwallowMore(portal.swallowed, portal.maxSwallow)) break;
            if (mob == null || !mob.isAlive()) continue;
            if (mob.getTrack() != portal.track) continue;
            // A monster already at the lane exit must not be swallowed.
            if (mob.isNearPathEnd()) continue;
            Location location = mob.getLocation();
            if (location.getWorld() == null || portal.center.getWorld() == null
                    || !location.getWorld().equals(portal.center.getWorld())) {
                continue;
            }
            double dx = location.getX() - portal.center.getX();
            double dy = location.getY() - portal.center.getY();
            double dz = location.getZ() - portal.center.getZ();
            if (!SkillRules.isInsidePortal(dx, dy, dz, portal.size)) continue;

            MobType mobType = mob.getMobType();
            // Latest source (NamuWiki): Cosmic Anomaly kills monsters except
            // bosses. Ghast and Death Rider simply walk over the portal.
            if (bossImmune && (mobType == MobType.GHAST || mobType == MobType.DEATH_RIDER)) continue;
            TWPlayer originalSummoner = mob.getSummonerTWPlayer();
            if (originalSummoner == null) {
                originalSummoner = TWPlayer.getTWPlayer(portal.casterId);
            }
            if (!mob.swallowBySkill(rewardOnSwallow)) continue;

            portal.swallowed = SkillRules.swallowedAfterOne(portal.swallowed, portal.maxSwallow);
            swallowedNow++;
            int copies = 0;
            if (originalSummoner != null) {
                for (Track other : portal.game.getTrackList()) {
                    if (other != portal.track && other.isAlive()) copies++;
                }
                portal.game.sendMonstersFrom(portal.track.getUUID(), mobType, originalSummoner);
            }
            portal.copies += copies;
            renderSwallow(portal, location);
        }
        if (swallowedNow > 0) {
            portal.track.playSound(SoundCue.SKILL_PORTAL_SWALLOW);
        }
    }

    private void finishPortal(Portal portal) {
        if (portal.summarySent) return;
        portal.summarySent = true;
        Player caster = Bukkit.getPlayer(portal.casterId);
        if (caster == null || !caster.isOnline()) return;
        if (portal.swallowed <= 0) {
            caster.sendMessage(Lang.c(caster, "skill.cosmic_anomaly.expired_empty"));
            return;
        }
        caster.sendMessage(Lang.c(caster, "skill.cosmic_anomaly.swallowed", portal.swallowed));
        if (portal.copies > 0) {
            caster.sendMessage(Lang.c(caster, "skill.cosmic_anomaly.copied", portal.copies));
        }
    }

    private void renderPortal(Portal portal) {
        World world = portal.center.getWorld();
        if (world == null) return;
        double half = SkillRules.portalHalfExtent(portal.size);
        int radius = SkillRules.portalHalfExtent(portal.size) >= 1.5 ? portal.size / 2 : 0;
        double centerX = Math.floor(portal.center.getX());
        double centerZ = Math.floor(portal.center.getZ());
        // A dense purple wash inside the actual odd-sized footprint makes it
        // obvious which blocks are covered (the old outline was easy to miss).
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                world.spawnParticle(Particle.REVERSE_PORTAL,
                        centerX + dx + 0.5, portal.center.getY() + 0.18, centerZ + dz + 0.5,
                        2, 0.25, 0.05, 0.25, 0.01);
            }
        }
        int points = 16;
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2.0 * i) / points;
            double x = portal.center.getX() + Math.cos(angle) * half;
            double z = portal.center.getZ() + Math.sin(angle) * half;
            world.spawnParticle(Particle.PORTAL, x, portal.center.getY() + 0.1, z, 1, 0.0, 0.0, 0.0, 0.05);
        }
        world.spawnParticle(Particle.REVERSE_PORTAL, portal.center, 4,
                half * 0.5, 0.2, half * 0.5, 0.01);
    }

    /**
     * Renders the configured odd-sized portal footprint with non-colliding
     * BlockDisplay tiles (flat purple portal texture). This is a temporary
     * visual only: no real nether portal blocks are placed, so nothing can
     * teleport players or overwrite the arena.
     */
    private void spawnPortalVisuals(Portal portal) {
        World world = portal.center.getWorld();
        if (world == null) return;
        int radius = portal.size / 2;
        int baseX = (int) Math.floor(portal.center.getX());
        int baseZ = (int) Math.floor(portal.center.getZ());
        double surfaceY = portal.center.getY() + 0.03;
        Transformation flat = new Transformation(
                new Vector3f(0.0F, 0.0F, 0.0F),
                new AxisAngle4f(0.0F, 0.0F, 0.0F, 1.0F),
                new Vector3f(1.0F, 0.045F, 1.0F),
                new AxisAngle4f(0.0F, 0.0F, 0.0F, 1.0F));
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                Location location = new Location(world,
                        baseX + dx + 0.5, surfaceY, baseZ + dz + 0.5);
                Entity spawned = world.spawnEntity(location, EntityType.BLOCK_DISPLAY);
                if (!(spawned instanceof BlockDisplay display)) {
                    spawned.remove();
                    continue;
                }
                display.setBlock(Material.NETHER_PORTAL.createBlockData());
                display.setTransformation(flat);
                display.setBillboard(Display.Billboard.FIXED);
                display.setBrightness(new Display.Brightness(15, 15));
                display.setPersistent(false);
                portal.visuals.add(display);
            }
        }
    }

    private void removePortalVisuals(Portal portal) {
        if (portal == null) return;
        for (BlockDisplay display : portal.visuals) {
            if (display.isValid()) display.remove();
        }
        portal.visuals.clear();
    }

    private void clearPortalVisuals() {
        for (Portal portal : portals) removePortalVisuals(portal);
        portals.clear();
    }

    private void renderSwallow(Portal portal, Location mobLocation) {
        World world = mobLocation.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.PORTAL, mobLocation.clone().add(0, 1.0, 0), 20, 0.4, 0.6, 0.4, 0.1);
        world.spawnParticle(Particle.REVERSE_PORTAL, mobLocation.clone().add(0, 1.0, 0), 8, 0.3, 0.4, 0.3, 0.02);
    }

    // ------------------------------------------------------------------
    // OverCharge
    // ------------------------------------------------------------------

    private boolean castOvercharge(TWPlayer twPlayer, Player player, Entity clickedEntity, Block clickedBlock) {
        Track track = twPlayer.getTrack();
        Game game = twPlayer.getGame();
        if (track == null || game == null) return false;

        Tower target = resolveTower(player, track, clickedEntity, clickedBlock);
        if (target == null) {
            sendThrottled(player, "skill.no_target");
            return false;
        }
        if (target.getTowerType() == TowerType.VILLAGER) {
            sendThrottled(player, "skill.overcharge.invalid_target");
            return false;
        }

        double multiplier = SkillRules.clampOverchargeMultiplier(doubleValue("overcharge.multiplier", 2.0));
        int durationSeconds = Math.max(1, intValue("overcharge.duration_seconds", 15));
        int endTick = game.getTickCounter() + SkillRules.overchargeDurationTicks(durationSeconds);
        boolean newlyApplied = target.applyOvercharge(multiplier, endTick, player.getUniqueId());
        if (newlyApplied) {
            player.sendMessage(Lang.c(player, "skill.overcharge.applied",
                    DisplayNames.tower(player, target.getTowerType(), target.getTowerType().name()),
                    formatMultiplier(multiplier), durationSeconds));
            track.playSound(SoundCue.SKILL_OVERCHARGE);
            renderOvercharge(target);
        } else {
            player.sendMessage(Lang.c(player, "skill.overcharge.refreshed",
                    DisplayNames.tower(player, target.getTowerType(), target.getTowerType().name()),
                    durationSeconds));
        }
        return true;
    }

    private Tower resolveTower(Player player, Track track, Entity clickedEntity, Block clickedBlock) {
        if (clickedBlock != null) {
            Tower atBlock = track.getTowers().get(clickedBlock.getLocation());
            if (atBlock != null) return atBlock;
        }
        if (clickedEntity != null) {
            Tower byEntity = findTowerByEntity(track, clickedEntity);
            if (byEntity != null) return byEntity;
        }
        return findNearestTowerInSight(player, track);
    }

    private static Tower findTowerByEntity(Track track, Entity clickedEntity) {
        if (track == null || clickedEntity == null) return null;
        if (!(clickedEntity instanceof Mob mob)) return null;
        for (Tower tower : track.getTowers().values()) {
            if (tower.isEntityInTower(mob)) return tower;
        }
        return null;
    }

    /**
     * Fallback target selection for OverCharge: the nearest tower within 30
     * blocks whose centre lies inside a 0.95-dot cone around the player's look
     * direction (about 18 degrees).
     */
    private static Tower findNearestTowerInSight(Player player, Track track) {
        Location eye = player.getEyeLocation();
        if (eye.getWorld() == null) return null;
        Vector look = eye.getDirection().clone().normalize();
        Tower best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Tower tower : track.getTowers().values()) {
            Location center = tower.getLocation().clone().add(0.5, 1.0, 0.5);
            if (center.getWorld() == null || !center.getWorld().equals(eye.getWorld())) continue;
            Vector to = center.toVector().subtract(eye.toVector());
            double distance = to.length();
            if (distance < 0.1 || distance > OVERCHARGE_MAX_DISTANCE) continue;
            double dot = to.clone().normalize().dot(look);
            if (dot < OVERCHARGE_SIGHT_MIN_DOT) continue;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = tower;
            }
        }
        return best;
    }

    private void renderOvercharge(Tower tower) {
        Location location = tower.getLocation();
        World world = location.getWorld();
        if (world == null) return;
        Location center = location.clone().add(0.5, 1.5, 0.5);
        world.spawnParticle(Particle.ELECTRIC_SPARK, center, 24, 0.5, 0.7, 0.5, 0.05);
    }

    private static String formatMultiplier(double multiplier) {
        if (multiplier == Math.rint(multiplier)) return String.valueOf((long) multiplier);
        return String.format(Locale.ROOT, "%.2f", multiplier);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static List<TWMob> aliveMobs(Track track) {
        List<TWMob> result = new ArrayList<>();
        for (TWMob mob : snapshotActiveMobs(track)) {
            if (mob != null && mob.isAlive()) result.add(mob);
        }
        return result;
    }

    private static List<TWMob> snapshotActiveMobs(Track track) {
        if (track == null) return List.of();
        Set<TWMob> activeMobs = track.getActiveMobs();
        if (activeMobs == null) return List.of();
        synchronized (activeMobs) {
            return new ArrayList<>(activeMobs);
        }
    }

    private void sendThrottled(Player player, String key, Object... args) {
        long now = System.currentTimeMillis();
        Long last = lastFailureFeedbackMillis.get(player.getUniqueId());
        if (last != null && now - last < FAILURE_FEEDBACK_THROTTLE_MILLIS) return;
        lastFailureFeedbackMillis.put(player.getUniqueId(), now);
        player.sendMessage(Lang.c(player, key, args));
    }

    // ------------------------------------------------------------------
    // Data holders
    // ------------------------------------------------------------------

    private static final class FireballData {
        private final Fireball projectile;
        private final UUID casterId;
        private final Track track;
        private final Game game;
        private final int damage;
        private final double radius;
        private final long createdAtMillis;

        private FireballData(Fireball projectile, UUID casterId, Track track, Game game,
                             int damage, double radius, long createdAtMillis) {
            this.projectile = projectile;
            this.casterId = casterId;
            this.track = track;
            this.game = game;
            this.damage = damage;
            this.radius = radius;
            this.createdAtMillis = createdAtMillis;
        }
    }

    private static final class Portal {
        private final Track track;
        private final Game game;
        private final UUID casterId;
        private final Location center;
        private final int size;
        private final int maxSwallow;
        private final int expiresAtTick;
        private int swallowed;
        private int copies;
        private boolean summarySent;
        private final List<BlockDisplay> visuals = new ArrayList<>();

        private Portal(Track track, Game game, UUID casterId, Location center,
                       int size, int maxSwallow, int expiresAtTick) {
            this.track = track;
            this.game = game;
            this.casterId = casterId;
            this.center = center;
            this.size = size;
            this.maxSwallow = maxSwallow;
            this.expiresAtTick = expiresAtTick;
        }
    }
}
