package io.github.pako25.towerWars.tower;

import com.destroystokyo.paper.entity.ai.MobGoals;
import io.github.pako25.towerWars.arena.AntiFire;
import io.github.pako25.towerWars.arena.TWMob;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.audio.GameSounds;
import io.github.pako25.towerWars.audio.SoundCue;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.player.DisplayNames;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.api.TowerUpgradeKind;
import io.github.pako25.towerWars.api.event.TowerWarsTowerSellEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerUpgradeEvent;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.content.tower.TowerBehavior;
import io.github.pako25.towerWars.content.tower.TowerFactory;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import io.github.pako25.towerWars.domain.tower.OverChargeRules;
import io.github.pako25.towerWars.domain.tower.TowerDefinition;
import io.github.pako25.towerWars.domain.tower.TowerStatsRules;
import io.github.pako25.towerWars.domain.tower.TowerTier;
import io.github.pako25.towerWars.tower.TowerSchemas.VillagerTower;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public abstract class Tower {
    /** Bound once by the composition root; keeps the legacy static entry point content-driven. */
    private static volatile TowerFactory factory;

    public static void bindFactory(TowerFactory newFactory) {
        factory = newFactory;
    }

    /** Outcome of a player-paid tower action that fires a cancellable API event. */
    public enum TowerActionResult {
        /** Gold was charged and the action was applied. */
        SUCCESS,
        /** The player could not afford the action; nothing was changed. */
        NOT_ENOUGH_GOLD,
        /** A third-party plugin cancelled the event; nothing was changed. */
        CANCELLED,
        /** The action was not applicable or failed and was refunded; nothing was changed. */
        FAILED,
        /** The tower is no longer active on its lane; nothing was changed. */
        NOT_ACTIVE
    }


    protected int level = 1;
    protected int maxLevel = 3;
    protected int prestige = 0;
    protected Location location;
    protected Set<Mob> entities = new HashSet<>();
    protected final Track track;
    protected Set<VillagerTower> villagerProtectors = new HashSet<>();

    protected int damage;
    protected double reload;
    protected int range;
    protected int splash;
    protected int cost;
    protected double cooldown = 0;
    protected boolean immuneToDebuffs = false;
    protected float reloadBoost = 1;
    private TowerType towerType;
    private float slownessTimer = 0;
    private float slownessAmplifier = 1;
    private float stunTimer = 0;
    private float blindnessTimer = 0;
    private float blindnessAmplifier = 1F;
    protected Location slownessIndicatorLocation;
    private boolean isUpgradableTextShown = false;
    private boolean slownessIndicatorShown = false;
    private ArmorStand upgradableText;

    protected int damageDealt = 0;
    protected int shots = 0;
    protected int kills = 0;
    /** Game tick (1 second = 4 ticks) at which this tower was placed. */
    private int placedTick;
    /** Terminal sell state: a tower can only be sold/refunded once. */
    private boolean sold = false;
    /** Temporary OverCharge buff; the original values are restored on expiry/sell/upgrade. */
    private boolean overchargeActive = false;
    private int overchargeOriginalDamage;
    private double overchargeOriginalReload;
    private int overchargeEndTick;
    private UUID overchargeCaster;
    /** Definition and behaviour bound by TowerFactory before initialize(). */
    private TowerDefinition definition;
    private TowerBehavior behavior = TowerBehavior.NONE;

    public Tower(Location location, int level, int prestige, Track track) {
        this.location = location;
        this.level = level;
        this.prestige = prestige;
        this.track = track;
        this.placedTick = track != null && track.getGame() != null ? track.getGame().getTickCounter() : 0;
    }

    /** Phase 2: binds the registered definition/behaviour and spawns entities. */
    public void bindDefinition(TowerDefinition definition, TowerBehavior behavior) {
        this.definition = definition;
        this.behavior = behavior == null ? TowerBehavior.NONE : behavior;
        if (definition != null) {
            this.maxLevel = definition.maxLevel();
        }
    }

    public TowerDefinition definition() {
        return definition;
    }

    public TowerBehavior behavior() {
        return behavior;
    }

    /** Phase 3: two-phase initialization called by TowerFactory after binding. */
    public void initialize() {
        spawn();
        setSlownessIndicatorHeight();
        initiateUpgradableText();
    }

    /** Cleans up partially spawned entities when {@link #initialize()} fails. */
    public void abortInitialization() {
        // Subclass cleanup hooks remove extra armor stands / teleport UUID
        // registrations that are not stored in the entities set.
        try {
            behavior.onCleanup(this);
            cleanup();
        } catch (RuntimeException ignored) {
            // Keep tearing down the remaining entities.
        }
        for (Mob mob : new ArrayList<>(entities)) {
            try {
                if (AntiFire.getListener() != null) AntiFire.getListener().remove(mob);
            } catch (RuntimeException ignored) {
                // AntiFire may not be initialised yet; still remove the entity.
            }
            try {
                if (mob.isValid()) mob.remove();
            } catch (RuntimeException ignored) {
                // Keep cleaning the remaining entities.
            }
        }
        entities.clear();
        if (upgradableText != null) {
            try {
                upgradableText.remove();
            } catch (RuntimeException ignored) {
            }
            upgradableText = null;
        }
        if (slownessIndicatorShown && slownessIndicatorLocation != null) {
            hideSlownessIndicator();
        }
    }

    abstract public void spawn();

    public abstract void attackMobs(Set<TWMob> mobSet);

    public abstract void animateAttack(TWMob mob);

    public abstract void cleanup();

    protected abstract void setSlownessIndicatorHeight();


    public void applyStats(TowerType towerType) {
        this.towerType = towerType;
        String id = definition != null ? definition.id()
                : (towerType == null ? "" : towerType.name());
        TowerTier tier = definition != null ? definition.tier(level, prestige) : null;
        if (tier != null) {
            damage = tier.damage();
            reload = tier.reload();
            range = tier.range();
            splash = tier.splash();
            cost = tier.cost();
        } else {
            FileConfiguration cfg = CustomConfig.getFileConfiguration("towerConfig");
            String path = (prestige == 0 ? id + ".levels." + level : id + ".prestiges." + prestige);
            damage = cfg.getInt(path + ".damage");
            reload = cfg.getDouble(path + ".reload");
            range = cfg.getInt(path + ".range");
            splash = cfg.getInt(path + ".splash");
            cost = cfg.getInt(path + ".cost");
        }
        if (definition != null) maxLevel = definition.maxLevel();
        entities.forEach(mob -> {
            AntiFire.getListener().add(mob);
            io.github.pako25.towerWars.infrastructure.ownership.EntityOwnershipPdc.tag(
                    mob, track.getPlugin(), new io.github.pako25.towerWars.domain.ownership.EntityOwnership(
                            track.getGame() != null ? track.getGame().getMatchId().toString()
                                    : "track:" + track.getUUID(), "tower"));
            mob.setInvulnerable(true);
            mob.setCollidable(false);
            mob.setPersistent(true);
            mob.setRemoveWhenFarAway(false);
            MobGoals mobGoals = Bukkit.getMobGoals();
            mobGoals.removeAllGoals(mob);
        });
    }

    /** @return true when this tower actually upgraded. */
    public boolean upgrade() {
        if (sold || definition == null || !TowerStatsRules.canUpgrade(definition, level, prestige)) return false;
        // OverCharge is a temporary buff: restore the pre-buff fields before
        // spawn()/applyStats() computes the next level's base stats.
        clearOvercharge(true);
        level++;
        entities.forEach(Entity::remove);
        entities.clear();
        spawn();
        setSlownessIndicatorHeight();
        isUpgradableTextShown = false;
        if (upgradableText != null) upgradableText.setCustomNameVisible(false);
        track.playSound(SoundCue.TOWER_UPGRADE);
        return true;
    }

    /**
     * Pays for and applies the next level upgrade on behalf of {@code actor}.
     *
     * <p>Fires the cancellable {@code TowerWarsTowerUpgradeEvent} before gold is
     * deducted. A cancelled event or an unaffordable upgrade leaves the tower
     * and the player's gold untouched; a failed upgrade is refunded in full.</p>
     */
    public TowerActionResult upgradeBy(TWPlayer actor) {
        if (actor == null) actor = track.getTwPlayer();
        if (actor == null) return TowerActionResult.NOT_ACTIVE;
        if (!track.isTowerActive(this) || sold) return TowerActionResult.NOT_ACTIVE;
        if (definition == null || !TowerStatsRules.canUpgrade(definition, level, prestige)) {
            return TowerActionResult.FAILED;
        }
        int upgradeCost = TowerStatsRules.upgradeCost(definition, level);
        if (!GameEvents.fireCancellable(new TowerWarsTowerUpgradeEvent(
                actor.id(), track.getGame().getMatchId(), track.getArenaName(), track.getUUID(),
                towerType.name(), TowerUpgradeKind.LEVEL, level, prestige, level + 1, prestige,
                upgradeCost, worldName(), location.getBlockX(), location.getBlockY(), location.getBlockZ()))) {
            return TowerActionResult.CANCELLED;
        }
        if (!actor.buyForCoin(upgradeCost)) return TowerActionResult.NOT_ENOUGH_GOLD;
        if (!upgrade()) {
            // Conditions changed between validation and application: never keep
            // gold for an upgrade that did not happen.
            actor.increaseCoin(upgradeCost);
            return TowerActionResult.FAILED;
        }
        return TowerActionResult.SUCCESS;
    }

    /**
     * Pays for and applies a prestige specialisation on behalf of {@code actor}.
     *
     * <p>Fires the same cancellable {@code TowerWarsTowerUpgradeEvent} with
     * {@link TowerUpgradeKind#PRESTIGE} before gold is deducted. A cancelled
     * event leaves the tower and the player's gold untouched.</p>
     */
    public TowerActionResult prestigeBy(TWPlayer actor, int targetPrestige) {
        if (actor == null) actor = track.getTwPlayer();
        if (actor == null) return TowerActionResult.NOT_ACTIVE;
        if (!track.isTowerActive(this) || sold) return TowerActionResult.NOT_ACTIVE;
        if (definition == null || !TowerStatsRules.canPrestige(definition, level, prestige)
                || !TowerStatsRules.prestigeBranches(definition).contains(targetPrestige)) {
            return TowerActionResult.FAILED;
        }
        int prestigeCost = TowerStatsRules.prestigeCost(definition, level, targetPrestige);
        if (!GameEvents.fireCancellable(new TowerWarsTowerUpgradeEvent(
                actor.id(), track.getGame().getMatchId(), track.getArenaName(), track.getUUID(),
                towerType.name(), TowerUpgradeKind.PRESTIGE, level, prestige,
                definition.maxLevel() + 1, targetPrestige, prestigeCost,
                worldName(), location.getBlockX(), location.getBlockY(), location.getBlockZ()))) {
            return TowerActionResult.CANCELLED;
        }
        if (!actor.buyForCoin(prestigeCost)) return TowerActionResult.NOT_ENOUGH_GOLD;
        if (!prestige(targetPrestige)) {
            actor.increaseCoin(prestigeCost);
            return TowerActionResult.FAILED;
        }
        return TowerActionResult.SUCCESS;
    }

    /**
     * Deliberate player sale from the tower menu: fires the cancellable
     * {@code TowerWarsTowerSellEvent} before the tower is removed and refunded.
     * Cleanup sales (lane death / match end) call {@link #sell()} directly and
     * never fire the event.
     *
     * @return true when the tower was sold, false when the sale was cancelled
     *         or the tower was no longer active
     */
    public boolean sellBy(TWPlayer actor) {
        if (actor == null) actor = track.getTwPlayer();
        if (actor == null || !track.isTowerActive(this) || sold || !track.isAlive()) return false;
        int refund = track.previewRefund(this);
        if (!GameEvents.fireCancellable(new TowerWarsTowerSellEvent(
                actor.id(), track.getGame().getMatchId(), track.getArenaName(), track.getUUID(),
                towerType.name(), level, prestige, cost, refund,
                worldName(), location.getBlockX(), location.getBlockY(), location.getBlockZ()))) {
            return false;
        }
        sell();
        return true;
    }

    private String worldName() {
        return location.getWorld() == null ? "" : location.getWorld().getName();
    }

    /** @return true when this tower actually entered the requested prestige. */
    public boolean prestige(int PrestigeType) {
        if (sold || definition == null || !TowerStatsRules.canPrestige(definition, level, prestige)) return false;
        clearOvercharge(true);
        level = definition.maxLevel() + 1;
        prestige = PrestigeType;
        entities.forEach(Entity::remove);
        entities.clear();
        spawn();
        setSlownessIndicatorHeight();
        isUpgradableTextShown = false;
        if (upgradableText != null) upgradableText.setCustomNameVisible(false);
        track.playSound(SoundCue.TOWER_SPECIALIZE);
        return true;
    }

    public static int getTowerBuyCost(TowerType towerType, int level, int prestige) {
        TowerDefinition definition = factory == null ? null
                : factory.definition(towerType == null ? null : towerType.name());
        if (definition != null) {
            int cost = TowerStatsRules.buyCost(definition, level, prestige);
            if (cost != Integer.MAX_VALUE) return cost;
        }
        FileConfiguration cfg = CustomConfig.getFileConfiguration("towerConfig");
        if (towerType == null || cfg == null) return Integer.MAX_VALUE;
        String path = prestige == 0
                ? towerType.name() + ".levels." + level
                : towerType.name() + ".prestiges." + prestige;
        return cfg.getInt(path + ".cost");
    }

    /** Content-driven two-phase tower creation; delegates to the registered TowerFactory. */
    public static Tower summonTower(Location location, TowerType towerType, int level, int prestige, Track track) {
        return factory == null ? null : factory.create(towerType, location, level, prestige, track);
    }

    public boolean isOnCooldown() {
        tickOvercharge();
        if (track.getGame().getTickCounter() % 4 == 0) {
            showUpgradableText();
        }
        if (stunTimer > 0) {
            stunTimer -= 0.25F;
            if (stunTimer > 0) {
                showStunEffectParticles();
                return true;
            }
        }
        behavior.onContinuousTick(this);
        if (slownessTimer > 0) {
            slownessTimer -= 0.25F;
            // Full stop (effects.yml web.stop_tower): applySlowness stores
            // (1 + amplifier), so amplifier >= 1.0 is slownessAmplifier >= 2.0.
            // While the web holds, the tower does not fire at all: cooldown
            // does not tick down and the blindness logic below is skipped.
            if (slownessAmplifier >= 2.0F) {
                return true;
            }
        } else {
            slownessAmplifier = 1F;
            hideSlownessIndicator();
        }
        if (cooldown > 0) {
            cooldown = cooldown - (0.25 / slownessAmplifier);
            // Only still on cooldown if time actually remains. Returning true
            // unconditionally when cooldown reached exactly 0 cost every tower
            // one extra 0.25s tick (reload 2.0s became 2.25s etc.).
            return cooldown > 0;
        }
        if (blindnessTimer > 0) {
            blindnessTimer -= 0.25F;
            showBlindnessEffectParticles();
            if (Math.random() < blindnessAmplifier) {
                resetCooldown();
                return true;
            }
        }
        return false;
    }

    protected void resetCooldown() {
        cooldown = reload / reloadBoost;
        // One hook covers every tower subclass that fires: all of them end an
        // attack with resetCooldown(). GameSounds applies the per-tick cap.
        GameSounds.playTowerAttack(
                track.getGame() == null ? 0L : track.getGame().getTickCounter(),
                track.getOnlinePlayers(), definition == null
                        ? TowerSoundCue.attackCueFor(towerType)
                        : SoundCue.fromId(definition.attackCue()));
    }

    private void showSlownessIndicator() {
        slownessIndicatorLocation.getBlock().setType(Material.COBWEB);
        slownessIndicatorShown = true;
    }

    private void hideSlownessIndicator() {
        // Only restore a cobweb we actually placed. Previously this ran every
        // tick for every tower and set the block at y+3..5 to AIR, which could
        // erase map decoration above a tower.
        if (!slownessIndicatorShown) return;
        slownessIndicatorShown = false;
        if (slownessIndicatorLocation.getBlock().getType() == Material.COBWEB) {
            slownessIndicatorLocation.getBlock().setType(Material.AIR);
        }
    }

    protected TWMob getClosestToExit(Set<TWMob> mobSet) {
        double minPathLeft = 0;
        boolean first = true;
        TWMob target = mobSet.iterator().next();
        for (TWMob mob : mobSet) {
            double pathLeft = mob.getMobNavigation().getPathLeft();
            if ((pathLeft < minPathLeft || first) && pathLeft != 0) {
                minPathLeft = pathLeft;
                target = mob;
                first = false;
            }
        }
        return target;
    }

    public Set<TWMob> defaultAttackMobs(Set<TWMob> mobSet) {
        Set<TWMob> inAttackRadius = null;

        //dobi prvega
        TWMob target = getClosestToExit(mobSet);

        //preveri splash
        if (splash > 0) {
            assert target != null;
            inAttackRadius = track.getMobsInRange(target.getLocation(), splash);
        } else {
            inAttackRadius = Collections.singleton(target);
        }

        animateAttack(target);
        return inAttackRadius;
    }

    public void sell() {
        if (sold) return;
        sold = true;
        try {
            clearOvercharge(false);
            isUpgradableTextShown = false;
            if (upgradableText != null) upgradableText.remove();
            hideSlownessIndicator();
            // Subclass cleanup hooks may need to inspect the spawned entities
            // (EndermanTower unregisters their teleport UUIDs). Run the hook
            // before the entities are removed and cleared.
            try {
                behavior.onCleanup(this);
                cleanup();
            } catch (RuntimeException ex) {
                track.getPlugin().getLogger().warning("Tower cleanup failed for "
                        + location + ": " + ex);
            }
        } finally {
            // One broken tower-specific hook must not leave its own entities,
            // Villager protections or the placed-tower entry behind.
            for (Mob mob : new ArrayList<>(entities)) {
                AntiFire.getListener().remove(mob);
                if (mob.isValid()) mob.remove();
            }
            entities.clear();
            for (VillagerTower villagerTower : new ArrayList<>(villagerProtectors)) {
                try {
                    villagerTower.removeFromProtection(this);
                } catch (RuntimeException ignored) {
                    // Keep tearing the remaining links down.
                }
            }
            villagerProtectors.clear();
            track.cleanupSoldTower(this);
        }
    }

    public void applyDebuffProtection(VillagerTower villagerProtector) {
        blindnessTimer = 0;
        slownessTimer = 0;
        stunTimer = 0;
        villagerProtectors.add(villagerProtector);
        immuneToDebuffs = true;
    }

    /**
     * Recomputes buffs from the Villagers currently protecting this tower.
     * Called every tick by VillagerTower.buffTowers(), so upgrades and sold
     * neighbours are reflected without relying on tower count changes.
     */
    public void refreshVillagerBoosts() {
        float boost = 1F;
        float reloadBoostPerVillager = (float) CustomConfig.getFileConfiguration("effects")
                .getDouble("villager.reload_boost", 1.1);
        for (VillagerTower protector : villagerProtectors) {
            if (protector.getLevel() == 2) boost = Math.max(boost, reloadBoostPerVillager);
        }
        this.reloadBoost = boost;
        this.immuneToDebuffs = !villagerProtectors.isEmpty();
    }

    public void applyReloadBoost(float percent) {
        reloadBoost = 1 + percent;
    }

    public void removeVillagerBoosts(VillagerTower villagerTower) {
        villagerProtectors.remove(villagerTower);
        if (villagerProtectors.isEmpty()) {
            reloadBoost = 1;
            immuneToDebuffs = false;
        }
    }

    public void showRange() {
        track.playSound(SoundCue.TOWER_RANGE);
        int count = 100;

        double angleIncrement = (2 * Math.PI) / count;
        for (int i = 0; i < count; i++) {
            double angle = i * angleIncrement;

            double spawnX = location.x() + Math.cos(angle) * range;
            double spawnY = location.y() + 3;
            double spawnZ = location.z() + Math.sin(angle) * range;

            Player viewer = track.getFirstOnlinePlayer();
            if (viewer != null) {
                viewer.spawnParticle(Particle.HAPPY_VILLAGER, spawnX, spawnY, spawnZ, 3, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    private void showStunEffectParticles() {
        float x = slownessIndicatorLocation.getBlockX() + 0.5F;
        float y = slownessIndicatorLocation.getBlockY() + 0.5F;
        float z = slownessIndicatorLocation.getBlockZ() + 0.5F;
        location.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, x, y, z, 3, 0.2, 0.1, 0.2, 0.0);
    }

    private void showBlindnessEffectParticles() {
        float x = slownessIndicatorLocation.getBlockX() + 0.5F;
        float y = slownessIndicatorLocation.getBlockY() + 0.5F;
        float z = slownessIndicatorLocation.getBlockZ() + 0.5F;
        location.getWorld().spawnParticle(Particle.PORTAL, x, y, z, 3, 0.2, 0.1, 0.2, 0.0);
    }

    public void upgradeFromDistance() {
        upgradeFromDistance(track.getTwPlayer());
    }

    /**
     * Distance-upgrade triggered by a specific player. In team mode either
     * member may upgrade the shared tower: gold is taken from the shared team
     * pool and the tower menu opens for the acting player, not the lane's
     * representative.
     */
    public void upgradeFromDistance(TWPlayer actor) {
        if (actor == null) actor = track.getTwPlayer();
        if (!track.isTowerActive(this) || sold) return;
        if (definition != null && TowerStatsRules.canUpgrade(definition, level, prestige)) {
            upgradeBy(actor);
        } else if (definition != null && !TowerStatsRules.prestigeBranches(definition).isEmpty()
                && level == definition.maxLevel()) {
            actor.openTowerMenu(location);
        }
    }

    private void showUpgradableText() {
        if (definition == null || upgradableText == null) return;
        int cost;
        if (TowerStatsRules.canUpgrade(definition, level, prestige)) {
            cost = TowerStatsRules.upgradeCost(definition, level);
        } else if (level == definition.maxLevel()) {
            cost = TowerStatsRules.minPrestigeCost(definition, level);
        } else {
            cost = Integer.MAX_VALUE;
        }

        // The lane's shared pool is authoritative: companion lanes have no
        // TWPlayer, and in team mode the pool is shared anyway.
        int laneGold = track.getTeamState() == null ? 0 : track.getTeamState().getCoin();
        if (cost != Integer.MAX_VALUE && cost <= laneGold) {
            if (!isUpgradableTextShown) {
                isUpgradableTextShown = true;
                upgradableText.setCustomNameVisible(true);
            }
        } else if (isUpgradableTextShown) {
            isUpgradableTextShown = false;
            upgradableText.setCustomNameVisible(false);
        }
    }

    private void initiateUpgradableText() {
        upgradableText = (ArmorStand) location.getWorld().spawnEntity(slownessIndicatorLocation.clone().add(0.5, -2, 0.5), EntityType.ARMOR_STAND);
        upgradableText.setInvulnerable(true);
        upgradableText.setInvisible(true);
        upgradableText.setGravity(false);
        upgradableText.setPersistent(true);
        upgradableText.setCustomNameVisible(false);
        io.github.pako25.towerWars.infrastructure.ownership.EntityOwnershipPdc.tag(
                upgradableText, track.getPlugin(), new io.github.pako25.towerWars.domain.ownership.EntityOwnership(
                        track.getGame() != null ? track.getGame().getMatchId().toString()
                                : "track:" + track.getUUID(), "tower_indicator"));
        Player viewer = track.getFirstOnlinePlayer();
        // A companion lane has no player to translate for; the indicator is
        // never shown there, but the custom name must still be non-null.
        upgradableText.customName(viewer == null
                ? Component.text("Upgrade available", NamedTextColor.GRAY)
                : Lang.c(viewer, "misc.tower.upgrade_available"));
    }

    public TowerType getTowerType() {
        return towerType;
    }

    public int getLevel() {
        return level;
    }

    public int getPrestige() {
        return prestige;
    }

    public int getDamageDealt() {
        return damageDealt;
    }

    public int getKills() {
        return kills;
    }

    public int getShots() {
        return shots;
    }

    public int getDamage() {
        return damage;
    }

    public double getReload() {
        return reload;
    }

    public int getSplash() {
        return splash;
    }

    public int getRange() {
        return range;
    }

    public Location getLocation() {
        return location;
    }

    public void correctDamageDealt(int correction) {
        damageDealt = damageDealt - correction;
    }

    public int getCost() {
        return cost;
    }

    /** True once this tower has been sold/torn down; all further actions are no-ops. */
    public boolean isSold() {
        return sold;
    }

    /** Game tick at which this tower was placed (used for the full-price sell window). */
    public int getPlacedTick() {
        return placedTick;
    }

    public void increaseKillCount() {
        kills++;
    }

    // ------------------------------------------------------------------
    // OverCharge (player skill)
    // ------------------------------------------------------------------

    /**
     * Applies or refreshes OverCharge. The first application saves the tower's
     * current damage/reload and scales them; later applications only move the
     * end tick, so the multiplier never stacks. The Villager reload boost is
     * not touched: {@link #resetCooldown()} keeps dividing {@code reload} by
     * {@code reloadBoost}, so the two boosts multiply (base reload / M / boost).
     *
     * @return true when the buff was newly applied, false when it was refreshed
     */
    public boolean applyOvercharge(double multiplier, int endTick, UUID caster) {
        boolean wasActive = overchargeActive;
        if (!wasActive) {
            double safe = OverChargeRules.clampMultiplier(multiplier);
            overchargeOriginalDamage = damage;
            overchargeOriginalReload = reload;
            damage = OverChargeRules.damage(damage, safe);
            reload = OverChargeRules.reload(reload, safe);
            overchargeActive = true;
        }
        overchargeEndTick = endTick;
        overchargeCaster = caster;
        return !wasActive;
    }

    /**
     * Restores the saved damage/reload fields. Called on natural expiry, sell,
     * upgrade, prestige and lane/game teardown (towers are sold on teardown).
     */
    public void clearOvercharge(boolean notifyCaster) {
        if (!overchargeActive) return;
        damage = overchargeOriginalDamage;
        reload = overchargeOriginalReload;
        overchargeActive = false;
        overchargeEndTick = 0;
        UUID caster = overchargeCaster;
        overchargeCaster = null;
        if (notifyCaster && caster != null) {
            Player player = Bukkit.getPlayer(caster);
            if (player != null && player.isOnline()) {
                player.sendMessage(Lang.c(player, "skill.overcharge.ended",
                        DisplayNames.tower(player, getTowerType(),
                                getTowerType() == null ? "?" : getTowerType().name())));
            }
        }
    }

    private void tickOvercharge() {
        if (!overchargeActive) return;
        if (track == null || track.getGame() == null) {
            clearOvercharge(false);
            return;
        }
        if (track.getGame().getTickCounter() >= overchargeEndTick) {
            clearOvercharge(true);
        }
    }

    public boolean isOvercharged() {
        return overchargeActive;
    }

    public int getOverchargeEndTick() {
        return overchargeEndTick;
    }

    public void applySlowness(int duration, float amplifier) {
        if (immuneToDebuffs) return;
        // Like mob weakness, take the strongest/longest active slow instead of
        // letting a weak web (20%) overwrite Sticky Slime (90%).
        slownessAmplifier = Math.max(slownessAmplifier, 1 + amplifier);
        slownessTimer = Math.max(slownessTimer, duration);
        showSlownessIndicator();
    }

    public void applyStun(int duration) {
        if (immuneToDebuffs) return;
        stunTimer = Math.max(stunTimer, duration);
        // AoE stuns touch many towers at once; cap this to one cue per ~50 ms.
        GameSounds.playThrottled(track.getOnlinePlayers(), SoundCue.TOWER_STUNNED, 1);
    }

    public void applyBlindness(int duration, float amplifier) {
        if (immuneToDebuffs) return;
        blindnessTimer = Math.max(blindnessTimer, duration);
        blindnessAmplifier = Math.max(blindnessAmplifier, amplifier);
    }

    public boolean isEntityInTower(Mob mob) {
        return entities.contains(mob);
    }


    @Override
    public String toString() {
        StringBuilder entitiesStatus = new StringBuilder();
        for (Mob mob : entities) {
            entitiesStatus.append(mob.toString() + "{" +
                    "dead=" + mob.isDead() +
                    ", invisible=" + mob.isInvisible() +
                    ", ticking=" + mob.isTicking() +
                    ", empty(!haspassanger)=" + mob.isEmpty() +
                    ", location=" + mob.getLocation() +
                    ", valid=" + mob.isValid() +
                    ", killer=" + mob.getKiller() +
                    ", ticksLived=" + mob.getTicksLived() +
                    ", UUID=" + mob.getUniqueId() +
                    '}');
        }
        String upgradableTextStatus = upgradableText.toString() + "{" +
                "dead=" + upgradableText.isDead() +
                ", invisible=" + upgradableText.isInvisible() +
                ", ticking=" + upgradableText.isTicking() +
                ", empty(!haspassanger)=" + upgradableText.isEmpty() +
                ", location=" + upgradableText.getLocation() +
                ", valid=" + upgradableText.isValid() +
                '}';
        return "Tower{" +
                "level=" + level +
                ", location=" + location +
                ", entities=" + entities.toString() +
                ", villagerProtectors=" + villagerProtectors +
                ", laneOwner=" + (track.getTwPlayer() == null ? "companion" : track.getTwPlayer().getPlayer().getName()) +
                ", prestige=" + prestige +
                ", cooldown=" + cooldown +
                ", immuneToDebuffs=" + immuneToDebuffs +
                ", reloadBoost=" + reloadBoost +
                ", towerType=" + towerType +
                ", slownessTimer=" + slownessTimer +
                ", slownessAmplifier=" + slownessAmplifier +
                ", stunTimer=" + stunTimer +
                ", blindnessTimer=" + blindnessTimer +
                ", blindnessAmplifier=" + blindnessAmplifier +
                ", isUpgradableTextShown=" + isUpgradableTextShown +
                "\n /!\\ ENTITY STATUSES /!\\ \n" +
                ", entititiesStatus=" + entitiesStatus +
                ", upgradableText=" + upgradableTextStatus +
                '}';
    }
}
