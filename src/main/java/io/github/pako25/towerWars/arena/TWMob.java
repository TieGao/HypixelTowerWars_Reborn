package io.github.pako25.towerWars.arena;

import io.github.pako25.towerWars.arena.MobData.MobAbilities.*;
import io.github.pako25.towerWars.arena.MobData.MobBuilder;
import io.github.pako25.towerWars.application.navigation.NavigationPort;
import io.github.pako25.towerWars.infrastructure.navigation.NmsPathNavigator;
import io.github.pako25.towerWars.arena.MobData.MobState;
import io.github.pako25.towerWars.arena.MobData.MobStates;
import io.github.pako25.towerWars.audio.GameSounds;
import io.github.pako25.towerWars.audio.SoundCue;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.game.PlayerStats;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.team.TeamState;
import io.github.pako25.towerWars.tower.Tower;
import io.github.pako25.towerWars.tower.TowerSchemas.AttackType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class TWMob {
    /** Optional registry-backed multicast dispatcher; legacy ability instances remain authoritative. */
    private static volatile io.github.pako25.towerWars.content.mob.AbilityDispatcher abilityDispatcher;

    public static void bindAbilityDispatcher(
            io.github.pako25.towerWars.content.mob.AbilityDispatcher dispatcher) {
        abilityDispatcher = dispatcher;
    }

    public static io.github.pako25.towerWars.content.mob.AbilityDispatcher abilityDispatcher() {
        return abilityDispatcher;
    }
    private final Mob creature;
    private final Track track;
    private final Location trackSpawn;
    private ArrayList<Vector> path = new ArrayList<>();
    private final MobSummoner summoner;
    /**
     * Cached summoner facts. The summoner can leave (or lose) mid-game, after
     * which TWPlayer.getTrack() is null; reading the name/colour from the live
     * track then NPEs in the health display, lose-live messages and split
     * abilities. These are fixed when the mob is built.
     */
    private final String summonerName;
    private final NamedTextColor summonerColor;
    private final UUID summonerTrackUUID;
    private final MobStates summonerMobStates;
    private final NavigationPort mobNavigation;
    private final List<MobAbility> abilities = new ArrayList<>();
    private Mob navigatableMob;
    private final MobType mobType;

    private double speed;
    private int income;
    private int health;
    private int maxHealth;
    private int cost;
    private int burnTimer = 0;
    private int weaknessTimer = 0;
    private float weaknessAmplifier = 1;
    private float slownessAmplifier = 0F;
    private int stunTimer = 0;
    private boolean alive = true;
    private int noSpecialAbilityTimer = 0;
    private int slownessTimer = 0;
    /** One diagnostic warning per mob for the "done but not at the end" state. */
    private boolean resumeWarningLogged = false;
    private int resumeAttempts = 0;
    private long lastResumeAttemptMillis = 0L;

    private static final long RESUME_COOLDOWN_MILLIS = 2000L;
    private static final int MAX_RESUME_ATTEMPTS = 8;
    /** After the 8 logged attempts, keep retrying slowly so no mob stays stuck. */
    private static final long RESUME_SLOW_COOLDOWN_MILLIS = 30000L;

    private static FileConfiguration effects() {
        try {
            return CustomConfig.getFileConfiguration("effects");
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static double effectDouble(String key, double def) {
        FileConfiguration effects = effects();
        return effects == null ? def : effects.getDouble(key, def);
    }

    private static int effectInt(String key, int def) {
        FileConfiguration effects = effects();
        return effects == null ? def : effects.getInt(key, def);
    }

    public TWMob(Track track, ArrayList<Vector> path, Location trackSpawn, MobType mobType, MobSummoner summoner, Mob creature) {
        this.track = track;
        this.path = path;
        this.trackSpawn = trackSpawn;
        this.summoner = summoner;
        this.summonerName = resolveSummonerName(summoner);
        NamedTextColor resolvedColor = summoner.summonerTrack() != null
                ? summoner.summonerTrack().getColor() : track.getColor();
        this.summonerColor = resolvedColor == null ? NamedTextColor.WHITE : resolvedColor;
        this.summonerTrackUUID = summoner.summonerTrack() != null
                ? summoner.summonerTrack().getUUID() : null;
        this.summonerMobStates = summoner.summonerMobStates() != null
                ? summoner.summonerMobStates() : track.getMobStates();
        this.creature = creature;
        this.navigatableMob = creature;
        io.github.pako25.towerWars.domain.ownership.EntityOwnership ownership =
                new io.github.pako25.towerWars.domain.ownership.EntityOwnership(
                        track.getGame() != null ? track.getGame().getMatchId().toString()
                                : "track:" + track.getUUID(), "mob");
        io.github.pako25.towerWars.infrastructure.ownership.EntityOwnershipPdc.tag(
                creature, track.getPlugin(), ownership);
        if (navigatableMob != creature) {
            io.github.pako25.towerWars.infrastructure.ownership.EntityOwnershipPdc.tag(
                    navigatableMob, track.getPlugin(), ownership);
        }
        this.mobNavigation = new NmsPathNavigator(path, track.getTrackSpawn(), this);
        this.mobType = mobType;
        applyAttributes(mobType);
        updateHealthDisplay();
        Bukkit.getScheduler().runTaskLater(track.getPlugin(), mobNavigation::startNavigation, 3L);
    }

    private void applyAttributes(MobType mobType) {
        //applya atribute od tistega kaj je summonal moba
        MobState mobState = summonerMobStates.getMobState(mobType);
        this.cost = mobState.getCost(summoner.summonerIncome());
        this.health = mobState.getHealth();
        maxHealth = this.health;
        this.income = mobState.getIncome(summoner.summonerIncome());
        this.speed = mobState.getSpeed();
    }

    private static String resolveSummonerName(MobSummoner p) {
        try {
            String name = p == null ? null : p.summonerName();
            return name == null || name.isEmpty() ? "?" : name;
        } catch (RuntimeException ex) {
            return "?";
        }
    }

    public synchronized boolean takeDamage(int damage, Tower tower, AttackType attackType) {
        if (!alive) return false;
        if (attackType == AttackType.AOE) {
            AOEDodge aoeDodge = (AOEDodge) getAbilityByType(AbilityTypes.AOEDODGE);
            if (aoeDodge != null && aoeDodge.dodge()) return false;
        }
        for (MobAbility ability : getAbilitiesByType(AbilityTypes.HIT)) {
            if (ability instanceof OnHitAbility onHitAbility) onHitAbility.onHit();
        }

        creature.playHurtAnimation(1);
        int remainingDamage = getAbsorbedDamageFromAbsorbers(damage);
        int dealt = (int) (remainingDamage * weaknessAmplifier);
        int healthBefore = health;
        health = healthBefore - dealt;
        if (health <= 0) {
            tower.increaseKillCount();
            despawn(true);
            // The caller adds `damage` after takeDamage returns. Correct that
            // down to what the tower actually contributed (absorbed damage plus
            // the target's remaining health), which stays right under Witch
            // weakness amplification where `dealt` can exceed `damage`.
            tower.correctDamageDealt(remainingDamage - healthBefore);
            if (!alive) return true;
        }
        updateHealthDisplay();
        return true;
    }

    /**
     * Skill damage entry point (Fireball / Nuke). It deliberately does not
     * touch any tower's kill or damage-dealt counters: skill kills only pay
     * the normal monster kill bonus and keep the usual death abilities.
     *
     * @param damage          raw damage before absorption
     * @param bypassAbsorbers true for Nuke (Ghasts no longer immune since 0.4);
     *                        false for Fireball, which a nearby Ghast may absorb
     * @return true when the monster was alive and the hit was processed
     */
    public synchronized boolean takeSkillDamage(int damage, boolean bypassAbsorbers) {
        if (!alive || damage <= 0) return false;
        creature.playHurtAnimation(1);
        int remainingDamage = bypassAbsorbers ? damage : getAbsorbedDamageFromAbsorbers(damage);
        if (remainingDamage <= 0) {
            // Fully absorbed by a Ghast shield: the hit landed, but no health
            // was lost. Do not trigger death abilities or kill bonuses.
            updateHealthDisplay();
            return true;
        }
        health -= remainingDamage;
        if (health <= 0) {
            despawn(true);
            return true;
        }
        updateHealthDisplay();
        return true;
    }

    private int getAbsorbedDamageFromAbsorbers(int damage) {
        //loopa skozi bližnje mobe, za vsakega dobi absorbiran damage in ga odšteje
        //preskoči če ima sam absorber ability.
        DamageAbsorber damageAbsorber = (DamageAbsorber) getAbilityByType(AbilityTypes.ABSORBER);
        // An absorber itself (Ghast / Leather / Gold / Diamond Zombie) does not
        // reduce its own damage. It does, however, still get help from another
        // absorber standing nearby.
        int remaining = damage;

        Set<TWMob> mobSet = track.getMobsInRange(getLocation(), effectInt("absorb.range", 5));
        for (TWMob closeMob : mobSet) {
            if (closeMob == this) continue;
            if (remaining <= 0) break;
            int absorbed = closeMob.absorbDamage(remaining);
            remaining -= absorbed;
        }
        if (remaining < 0) remaining = 0;
        return remaining;
    }

    public void updateHealthDisplay() {
        Component namePart = summonerColor == null
                ? Component.text(summonerName + " ", NamedTextColor.WHITE)
                : Component.text(summonerName + " ", summonerColor);
        creature.customName(namePart.append(Component.text(health, NamedTextColor.WHITE))
                .append(Component.text(" ❤", NamedTextColor.RED)));
        creature.setCustomNameVisible(true);
    }

    /** Death Rider immunity: Slime slow. */
    public boolean isImmuneToSlow() {
        return mobType == MobType.DEATH_RIDER;
    }

    /** Ghast and Death Rider are immune to Guardian Fatigue. */
    public boolean isImmuneToFatigue() {
        return mobType == MobType.GHAST || mobType == MobType.DEATH_RIDER;
    }

    /** Death Rider immunity: Enderman teleport and Guardian mind-control. */
    public boolean isImmuneToTeleport() {
        return mobType == MobType.DEATH_RIDER;
    }

    public void applySlowness(float amplifier, int duration) {
        if (isImmuneToSlow()) return;
        TWMob shield = findAbsorbingGhast();
        if (shield != null) {
            shield.applySlownessDirect(amplifier, duration);
            return;
        }
        applySlownessDirect(amplifier, duration);
    }

    private void applySlownessDirect(float amplifier, int duration) {
        // Strongest/longest active slow wins; a 20% web must not overwrite a
        // 90% sticky-slime slow.
        slownessAmplifier = Math.max(slownessAmplifier, amplifier);
        slownessTimer = Math.max(slownessTimer, duration);
        ReduceSlowAbility reduceSlowAbility = (ReduceSlowAbility) getAbilityByType(AbilityTypes.REDUCEDSLOW);
        if (reduceSlowAbility != null) {
            float antiAmplifier = reduceSlowAbility.getAmplifier();
            // "Reduces slow effects by 50%": only half of the slow fraction
            // applies, so speed = Base / (1 + amplifier * (1 - antiAmplifier)).
            // The old Base / ((1+a)/(1+anti)) made a slowed wild horse faster
            // than its base speed.
            navigatableMob.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(
                    MobBuilder.getBaseSpeed() / (1 + slownessAmplifier * (1 - antiAmplifier)));
        } else {
            navigatableMob.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(MobBuilder.getBaseSpeed() / (1 + slownessAmplifier));
        }
    }

    public void applyWeakness(float percent, int seconds) {
        if (isImmuneToWeakness()) return;
        TWMob shield = findAbsorbingGhast();
        if (shield != null) {
            shield.applyWeaknessDirect(percent, seconds);
            return;
        }
        applyWeaknessDirect(percent, seconds);
    }

    /**
     * Weakness (Witch) is NOT covered by the documented Death Rider immunities:
     * patch 0.3 explicitly fixed Death Riders wrongly ignoring Witch weakness,
     * and only "Slow / Teleport / Fatigue" are listed as immunities afterwards.
     */
    private boolean isImmuneToWeakness() {
        return false;
    }

    private void applyWeaknessDirect(float percent, int seconds) {
        if (seconds > weaknessTimer) {
            weaknessTimer = seconds;
        }
        weaknessAmplifier = Math.max(weaknessAmplifier, 1 + percent);
    }

    /**
     * Returns a nearby Ghast that should absorb this mob's debuffs, or null.
     *
     * Ghast "absorbs damage and effects of nearby monsters": damage is handled
     * in getAbsorbedDamageFromAbsorbers, and every debuff entry point funnels
     * through here. A Ghast never absorbs its own effects.
     */
    private TWMob findAbsorbingGhast() {
        if (mobType == MobType.GHAST) return null;
        Set<TWMob> nearby = track.getMobsInRange(getLocation(), effectInt("absorb.range", 5));
        TWMob best = null;
        double bestDistance = Double.MAX_VALUE;
        for (TWMob other : nearby) {
            if (other == this || !other.isAlive() || other.mobType != MobType.GHAST) continue;
            double d = other.getLocation().distanceSquared(getLocation());
            if (d < bestDistance) {
                bestDistance = d;
                best = other;
            }
        }
        return best;
    }

    //teče vsake 0.25 sekunde
    public void tick(boolean fullsecond) {
        if (!alive) return;

        if (health <= 0) {
            despawn(true);
            return;
        }

        if (stunTimer > 0) {
            // Stunned by Volcano: cannot move or act. Navigation was stopped
            // when the stun landed, and tickEffects still counts the stun down
            // (burn/weakness/slow timers keep running, but abilities do not).
            if (fullsecond) tickEffects(false);
            if (stunTimer == 0 && alive) {
                // If the stunned mob was walking backwards, clear the state and
                // walk forward from the nearest waypoint; otherwise just resume.
                if (isWalkingBack()) {
                    mobNavigation.setWalkingBack(false);
                }
                mobNavigation.resumeFromNearestWaypoint();
            }
            return;
        }

        //preveri če je na koncu
        if (mobNavigation.isNavigationDone()
                && !isWalkingBack()) {
            // PathNavigation.isDone() is also true when its path is null (for
            // example after stop()/a failed rebuild). Only an actual arrival at
            // the last configured waypoint may cost the player a life.
            if (isNearPathEnd()) {
                track.loseLive(this);
                // loseLive() can close the lane (last life), and closeTrack()
                // calls gameEnd() on every active mob. Stop here rather than
                // running effects on an already-removed entity.
                if (!alive) return;
                boolean despawnSuccessfull = despawn(false); //nič ga ne ubije, samo do konca je prišo
                if (despawnSuccessfull) {
                    alive = false;
                    // The entity was removed; do not run tickEffects() on it
                    // (burnTick/abilities would touch an invalid creature).
                    return;
                }
            } else {
                // The pathfinder ended away from the real endpoint (wall, stop(),
                // failed rebuild). Recover instead of leaving the mob stuck and
                // instead of charging the player a life.
                maybeResumeNavigation();
            }
        }

        if (fullsecond) tickEffects(true);
    }

    //teče vsako sekundo
    public void tickEffects(boolean allowAbilities) {
        if (burnTimer > 0) {
            burnTick();
            if (!alive) return;
            burnTimer = burnTimer - 1;
        }
        if (weaknessTimer > 0) {
            weaknessTimer--;
        }
        if (weaknessTimer <= 0) {
            weaknessTimer = 0;
            weaknessAmplifier = 1;
        }
        if (stunTimer > 0) {
            stunTimer--;
        }
        if (noSpecialAbilityTimer > 0) {
            noSpecialAbilityTimer = noSpecialAbilityTimer - 1;
        }
        if (slownessTimer > 0) {
            slownessTimer -= 1;
        } else {
            slownessAmplifier = 0F;
            navigatableMob.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(MobBuilder.getBaseSpeed());
        }
        // During Volcano stun (allowAbilities == false) do not start/stop
        // navigation: moveForward() would call startNavigation() and the mob
        // would resume moving while still stunned.
        if (allowAbilities) {
            if (mobNavigation.getWalkingBackTimer() > 0) {
                mobNavigation.decreaseWalkingBackTimer();
            } else {
                if (mobNavigation.isWalkingBack()) {
                    mobNavigation.moveForward();
                    mobNavigation.setWalkingBack(false);
                }
            }
        }
        if (allowAbilities && track.getGame().getTickCounter() % 12 == 0) {
            for (MobAbility ability : getAbilitiesByType(AbilityTypes.TICK)) {
                if (ability instanceof TickAbility tickAbility) tickAbility.onTick();
            }
        }
    }

    /** Kept for callers that only want the timed effects to advance. */
    public void tickEffects() {
        tickEffects(true);
    }

    public void applyBurn(int seconds) {
        // Burn duration is tunable in effects.yml (effects.burn.duration_seconds).
        // The parameter is kept for API compatibility; callers used to pass the
        // old hardcoded 5, which is also the default of the config key.
        int configuredDuration = effectInt("burn.duration_seconds", 5);
        int effectiveSeconds = configuredDuration > 0 ? configuredDuration : seconds;
        TWMob shield = findAbsorbingGhast();
        if (shield != null) {
            shield.applyBurnDirect(effectiveSeconds);
            return;
        }
        applyBurnDirect(effectiveSeconds);
    }

    private void applyBurnDirect(int seconds) {
        if (seconds > burnTimer) {
            burnTimer = seconds;
        }
    }

    /**
     * Magma Infernal burn: effects.burn.percent_per_second of MAX health per
     * second (default 0.5%) for effects.burn.duration_seconds seconds (default
     * 5). The old code multiplied current health by 0.95 (5% per second, and
     * the loss shrank as health dropped).
     */
    public void burnTick() {
        int loss = Math.max(1, (int) (maxHealth * effectDouble("burn.percent_per_second", 0.005)));
        health -= loss;
        if (health <= 0) {
            health = 0;
            despawn(true);
            return;
        }
        updateHealthDisplay();
    }

    public boolean despawn(boolean killed) {
        if (!alive) return false;

        boolean cancelDespawn = false;
        for (MobAbility ability : getAbilitiesByType(AbilityTypes.DEATH)) {
            if (ability instanceof DeathAbility deathAbility) {
                // All death abilities execute; any of them may cancel despawn.
                cancelDespawn |= deathAbility.onDeath(killed);
            }
        }
        if (cancelDespawn) return false;

        if (navigatableMob != creature) navigatableMob.remove();
        creature.remove();
        alive = false;

        if (killed) {
            giveKillBonuses();
            // Only reached for an actual kill (death abilities may cancel the
            // despawn above; portal swallows go through swallowBySkill instead).
            GameSounds.playMobKilled(
                    track.getGame() == null ? 0L : track.getGame().getTickCounter(),
                    track.getOnlinePlayers(), SoundCue.MOB_KILLED);
        }

        return true;
    }

    /**
     * Removes this monster through the Cosmic Anomaly portal without treating
     * it as a lane arrival or triggering death abilities (a swallowed Zombie
     * must not split, a swallowed Ghast must not respawn at the entrance).
     * When {@code reward} is true the normal kill bonus is paid first; the
     * usual NoKillBonuses rule (Ghast / Death Rider) still applies inside
     * {@link #giveKillBonuses()}.
     *
     * @return true when the monster was alive and got swallowed
     */
    public synchronized boolean swallowBySkill(boolean reward) {
        if (!alive) return false;
        if (reward) giveKillBonuses();
        if (navigatableMob != creature) navigatableMob.remove();
        creature.remove();
        alive = false;
        Set<TWMob> activeMobs = track.getActiveMobs();
        if (activeMobs != null) {
            synchronized (activeMobs) {
                activeMobs.remove(this);
            }
        }
        return true;
    }

    private void giveKillBonuses() {
        // Kill credit belongs to the live owner of the lane. A companion lane has
        // no Player, so the statistic is skipped while gold/income still go to
        // the lane's economy pool.
        if (PlayerStats.trackingEnabled && summonerId() != null && summoner.asPlayer() != null) {
            PlayerStats.getStats(summonerId()).increaseMob_kills();
        }

        NoKillBonusesAbility noKillBonusesAbility = (NoKillBonusesAbility) getAbilityByType(AbilityTypes.NOKILLBONUSES);
        if (noKillBonusesAbility != null) return;

        int killGold = (int) Math.round(cost * Settings.getDouble("rewards.kill_gold_percent"));
        int killIncome = (int) Math.round(cost * Settings.getDouble("rewards.kill_income_percent"));
        ArmorStand killDisplay = (ArmorStand) creature.getWorld().spawnEntity(creature.getLocation(), EntityType.ARMOR_STAND);
        Component textComponent;
        Player viewer = track.getFirstOnlinePlayer();
        if (viewer == null) {
            textComponent = Component.text("+" + killGold, NamedTextColor.GOLD);
        } else if (killIncome > 0) {
            textComponent = Lang.c(viewer, "misc.mob.kill_bonus", killGold, killIncome);
        } else {
            textComponent = Lang.c(viewer, "misc.mob.kill_bonus_no_income", killGold);
        }

        killDisplay.customName(textComponent);
        killDisplay.setCustomNameVisible(true);
        killDisplay.setGravity(false);
        killDisplay.setInvisible(true);
        killDisplay.setInvulnerable(true);
        // Kill rewards always go to the lane's shared pool, never to one member:
        // a companion lane has no member at all.
        TeamState teamState = track.getTeamState();
        if (teamState != null) {
            teamState.addCoin(killGold);
            teamState.addIncome(killIncome);
        }
        track.getMobKillDisplays().add(killDisplay);
    }

    private UUID summonerId() {
        return summoner == null ? null : summoner.summonerId();
    }

    private MobAbility getAbilityByType(AbilityTypes abilityType) {
        return getAbilitiesByType(abilityType).stream().findFirst().orElse(null);
    }

    /** Interface-multicast lookup: returns every ability matching a trigger type. */
    private java.util.List<MobAbility> getAbilitiesByType(AbilityTypes abilityType) {
        if (noSpecialAbilityTimer > 0) return java.util.List.of();
        java.util.List<MobAbility> matches = new java.util.ArrayList<>();
        for (MobAbility ability : abilities) {
            if (ability.isAbilityType(abilityType)) {
                matches.add(ability);
            }
        }
        return matches;
    }

    public void heal(float factor) {
        // A healer never self-heals (P2-03 DamageRedirectPolicy.canHeal rule).
        for (MobAbility ability : getAbilitiesByType(AbilityTypes.TICK)) {
            if (ability instanceof HealAbility
                    && !io.github.pako25.towerWars.domain.status.DamageRedirectPolicy.canHeal(
                            String.valueOf(mobType), String.valueOf(mobType))) {
                return;
            }
        }

        health += (int) (maxHealth * factor);
        if (health > maxHealth) health = maxHealth;
        updateHealthDisplay();
    }

    public int absorbDamage(int damage) {
        //preveri če je absorber -> v tem primeru uporabi ability
        DamageAbsorber damageAbsorber = (DamageAbsorber) getAbilityByType(AbilityTypes.ABSORBER);
        if (damageAbsorber != null) {
            int absorbedDamage = damageAbsorber.absorbDamage(damage);
            if (absorbedDamage >= health) {
                int actuallyAbsorbed = Math.max(0, health);
                despawn(true);
                return actuallyAbsorbed;
            }
            health -= absorbedDamage;
            updateHealthDisplay();
            return absorbedDamage;
        }
        return 0;
    }

    public Location getLocation() {
        return creature.getLocation();
    }

    public Location getEyeLocation() {
        return creature.getEyeLocation();
    }

    public int getHealth() {
        return health;
    }

    public int getMaxHealth() {
        return maxHealth;
    }

    public boolean isAlive() {
        return alive;
    }

    public boolean hasWeakness() {
        return weaknessTimer > 0;
    }

    public boolean isStunned() {
        return stunTimer > 0;
    }

    /**
     * Volcano prestige: 5% chance to stun a monster for a short time; stunned
     * monsters cannot move or act.
     *
     * Death Rider is NOT immune to stun: patch 0.3 explicitly fixed Death
     * Riders wrongly ignoring Volcano stun, and the 0.4 in-game tooltip lists
     * only Fatigue / Teleport / Slow as immunities. (The archive table row that
     * says "immune to slow, stun, teleport" reflects the pre-0.3 bug.)
     */
    public void applyStun(int seconds) {
        TWMob shield = findAbsorbingGhast();
        if (shield != null) {
            shield.applyStunDirect(seconds);
            return;
        }
        applyStunDirect(seconds);
    }

    /**
     * Skill Freeze entry point. Unlike {@link #applyStun(int)}, this bypasses
     * the Ghast debuff-absorb shield so every monster in the lane (including
     * monsters standing next to a Ghast and the Ghast itself) is frozen.
     */
    public void applySkillStun(int seconds) {
        if (seconds <= 0) return;
        applyStunDirect(seconds);
    }

    private void applyStunDirect(int seconds) {
        if (seconds > stunTimer) {
            stunTimer = seconds;
        }
        mobNavigation.stopNavigation();
    }

    /**
     * @return true when the Fatigue actually landed on this mob. False when
     *         this mob is immune or the effect was absorbed by a nearby Ghast
     *         (which is itself immune), so GuardianTower can try the next
     *         monster instead of wasting the specialisation.
     */
    public boolean disableSpecialAbility(int duration) {
        if (isImmuneToFatigue()) return false;
        TWMob shield = findAbsorbingGhast();
        if (shield != null) {
            // The Ghast shields nearby monsters from the effect. It is itself
            // immune to Fatigue, so the effect is absorbed and has no effect
            // on the Ghast either.
            if (!shield.isImmuneToFatigue()) {
                shield.disableSpecialAbilityDirect(duration);
                return true;
            }
            return false;
        }
        disableSpecialAbilityDirect(duration);
        return true;
    }

    private void disableSpecialAbilityDirect(int duration) {
        noSpecialAbilityTimer = duration;
    }

    public Mob getCreature() {
        return creature;
    }

    public boolean isWalkingBack() {
        return mobNavigation.isWalkingBack();
    }

    public NavigationPort getMobNavigation() {
        return mobNavigation;
    }

    public double getSpeed() {
        return speed;
    }

    public List<MobAbility> getAbilities() {
        return abilities;
    }

    public Track getTrack() {
        return track;
    }

    public ArrayList<Vector> getPath() {
        return path;
    }

    public MobType getMobType() {
        return mobType;
    }

    public void setNavigatableMob(Mob mob) {
        navigatableMob = mob;
    }

    public Mob getNavigatableCreature() {
        return navigatableMob;
    }

    public TWPlayer getSummonerTWPlayer() {
        return summoner == null ? null : summoner.asPlayer();
    }

    /** Summoner of this monster; a player or a headless companion lane. */
    public MobSummoner getSummoner() {
        return summoner;
    }

    /** Stable identity of the summoner, safe after the summoner left. */
    public UUID getSummonerId() {
        return summoner == null ? null : summoner.summonerId();
    }

    /** Summoner name captured at build time; safe after the summoner left. */
    public String getSummonerName() {
        return summonerName;
    }

    /** Summoner's team colour captured at build time; safe after the summoner left. */
    public NamedTextColor getSummonerColor() {
        return summonerColor;
    }

    /** Summoner track UUID captured at build time, or null if unknown. */
    public UUID getSummonerTrackUUID() {
        return summonerTrackUUID;
    }

    /** MobStates of the summoner's track, captured at build time. */
    public MobStates getSummonerMobStates() {
        return summonerMobStates;
    }

    /**
     * True only when this mob is physically at the last waypoint of its path.
     *
     * The navigation path is relative to the lane's trackSpawn, so the real
     * endpoint is {@code trackSpawn + path[last]}. Requiring horizontal distance
     * <= 3 blocks (and |dy| <= 3) prevents a stale/stopped/null navigation path
     * from being mistaken for a finished lane and stealing a life mid-path.
     */
    public boolean isNearPathEnd() {
        if (path.isEmpty()) return false;
        Location end = trackSpawn.clone().add(path.get(path.size() - 1));
        Location current = getLocation();
        if (current.getWorld() == null || end.getWorld() == null
                || !current.getWorld().equals(end.getWorld())) {
            return false;
        }
        double dx = current.getX() - end.getX();
        double dz = current.getZ() - end.getZ();
        double dy = current.getY() - end.getY();
        return dx * dx + dz * dz <= 9.0 && Math.abs(dy) <= 3.0;
    }

    /**
     * Rebuilds navigation from the waypoint nearest to this mob, at most once
     * per 2 seconds and at most 8 times per mob. The first attempt logs the
     * waypoint index, path size and current position so wall-hugging paths can
     * be diagnosed from the server log.
     */
    private void maybeResumeNavigation() {
        long now = System.currentTimeMillis();
        long cooldown = resumeAttempts >= MAX_RESUME_ATTEMPTS
                ? RESUME_SLOW_COOLDOWN_MILLIS : RESUME_COOLDOWN_MILLIS;
        if (now - lastResumeAttemptMillis < cooldown) return;
        lastResumeAttemptMillis = now;
        if (resumeAttempts >= MAX_RESUME_ATTEMPTS) {
            // Never stay silently stuck for the rest of the game after the
            // 8-attempt diagnostic budget; retry at a slower cadence.
            mobNavigation.resumeFromNearestWaypoint();
            return;
        }

        if (!resumeWarningLogged) {
            resumeWarningLogged = true;
            int pathIndex = mobNavigation.getNearestWaypointIndex();
            track.getPlugin().getLogger().warning("MobNavigation: " + mobType
                    + " reports done away from its path end at " + getLocation()
                    + " (pathIndex=" + pathIndex + ", pathSize=" + path.size()
                    + "); resuming from nearest waypoint, attempt "
                    + (resumeAttempts + 1) + "/" + MAX_RESUME_ATTEMPTS + ".");
        }
        resumeAttempts++;
        mobNavigation.resumeFromNearestWaypoint();
    }

    public void gameEnd() {
        alive = false;
        mobNavigation.stopNavigation();
        if (navigatableMob != creature) navigatableMob.remove();
        creature.remove();
    }
}
