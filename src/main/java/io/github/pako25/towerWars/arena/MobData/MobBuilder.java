package io.github.pako25.towerWars.arena.MobData;

import com.destroystokyo.paper.entity.ai.MobGoals;
import io.github.pako25.towerWars.arena.AntiFire;
import io.github.pako25.towerWars.arena.MobData.MobAbilities.*;
import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.arena.MobSummoner;
import io.github.pako25.towerWars.arena.TWMob;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.player.TWPlayer;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class MobBuilder {

    /** Old hardcoded base movement speed, kept as the fallback default. */
    public static final float DEFAULT_BASE_SPEED = 0.15F;

    /**
     * Base movement speed for every lane monster, read from
     * {@code effects.base_speed}. Reading it on demand (instead of caching it in
     * a static field) makes {@code /towerwars config reload} take effect.
     */
    public static float getBaseSpeed() {
        FileConfiguration effects = effects();
        return effects == null ? DEFAULT_BASE_SPEED
                : (float) effects.getDouble("base_speed", DEFAULT_BASE_SPEED);
    }

    /**
     * Legacy public field, kept so existing code / external callers still
     * compile. New code should call {@link #getBaseSpeed()} so that the
     * configured value is honoured.
     */
    @Deprecated
    public static float BaseSpeed = DEFAULT_BASE_SPEED;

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

    private static boolean effectBoolean(String key, boolean def) {
        FileConfiguration effects = effects();
        return effects == null ? def : effects.getBoolean(key, def);
    }

    public static TWMob buildMob(Track track, ArrayList<Vector> path, MobType mobType, MobSummoner summoner) {
        EntityType entityType = track.getMobStates().getMobState(mobType).getEntityType();
        Mob creature = (Mob) track.getTrackSpawn().getWorld().spawnEntity(track.getTrackSpawn().clone().add(path.getFirst()), entityType);
        applyAttributes(mobType, creature);

        TWMob mob = new TWMob(track, path, track.getTrackSpawn(), mobType, summoner, creature);

        if (mobType.usesCustomNavigator()) {
            applyCustomNavigatableMob(creature, mob, track, path);
        }

        applyAbilities(mobType, mob, mob.getSummonerMobStates().getMobState(mobType));

        return mob;
    }

    private static void applyCustomNavigatableMob(Mob mob, TWMob twMob, Track track, ArrayList<Vector> path) {
        Mob navigatable = (Mob) track.getTrackSpawn().getWorld().spawnEntity(track.getTrackSpawn().clone().add(path.getFirst()), EntityType.SILVERFISH);
        navigatable.addPassenger(mob);
        navigatable.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(getBaseSpeed());
        navigatable.setInvulnerable(true);
        navigatable.setInvisible(true);
        navigatable.setCollidable(false);
        navigatable.setPersistent(true);
        navigatable.setRemoveWhenFarAway(false);
        MobGoals mobGoals = Bukkit.getMobGoals();
        mobGoals.removeAllGoals(navigatable);
        twMob.setNavigatableMob(navigatable);
    }

    public static void applyAttributes(MobType mobType, Mob creature) {
        if (creature instanceof Ageable ageable) {
            ageable.setAdult();
            if (creature instanceof Breedable breedable) {
                breedable.setAgeLock(true);
            }
        }

        switch (mobType) {
            case LEATHER_ZOMBIE:
                creature.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
                creature.getEquipment().setChestplate(new ItemStack(Material.LEATHER_CHESTPLATE));
                creature.getEquipment().setLeggings(new ItemStack(Material.LEATHER_LEGGINGS));
                creature.getEquipment().setBoots(new ItemStack(Material.LEATHER_BOOTS));
                break;

            case GOLD_ZOMBIE:
                creature.getEquipment().setHelmet(new ItemStack(Material.GOLDEN_HELMET));
                creature.getEquipment().setChestplate(new ItemStack(Material.GOLDEN_CHESTPLATE));
                creature.getEquipment().setLeggings(new ItemStack(Material.GOLDEN_LEGGINGS));
                creature.getEquipment().setBoots(new ItemStack(Material.GOLDEN_BOOTS));
                break;

            case DIAMOND_ZOMBIE:
                creature.getEquipment().setHelmet(new ItemStack(Material.DIAMOND_HELMET));
                creature.getEquipment().setChestplate(new ItemStack(Material.DIAMOND_CHESTPLATE));
                creature.getEquipment().setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
                creature.getEquipment().setBoots(new ItemStack(Material.DIAMOND_BOOTS));
                break;

            case CHARGED_CREEPER:
                ((Creeper) creature).setPowered(true);
                break;

            case RAINBOW_SHEEP:
                Sheep sheep = (Sheep) creature;
                DyeColor[] colors = DyeColor.values();
                sheep.setColor(colors[new Random().nextInt(colors.length)]);
                break;

            case MINI_ZOMBIE:
                if (creature instanceof Ageable ageable) {
                    ageable.setBaby();
                }
        }

        creature.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(getBaseSpeed());
        AntiFire.getListener().add(creature);
        creature.setAggressive(false);
        creature.setCollidable(false);
        creature.setInvulnerable(true);
        // Keep lane mobs alive while the player is far away / the chunk would
        // otherwise unload. This is the vanilla despawn half of the problem; the
        // chunk-ticket half is handled by ArenaChunkKeeper.
        creature.setPersistent(true);
        creature.setRemoveWhenFarAway(false);
        MobGoals mobGoals = Bukkit.getMobGoals();
        mobGoals.removeAllGoals(creature);
    }

    public static void applyAbilities(MobType mobType, TWMob twMob, MobState mobState) {
        List<MobAbility> abilities = twMob.getAbilities();
        switch (mobType) {
            case WOLF -> {
                abilities.add(new AOEDodge((float) effectDouble("dodge.wolf", 0.33)));
            }
            case RABBIT -> {
                abilities.add(new AOEDodge((float) effectDouble("dodge.rabbit", 0.5)));
            }
            case WILD_CAT -> {
                abilities.add(new AOEDodge((float) effectDouble("dodge.wild_cat", 1.0)));
            }
            case PRIEST -> {
                abilities.add(new HealAbility(
                        (float) effectDouble("heal.priest", 0.2),
                        effectInt("heal.range", 5), twMob));
            }
            case HIGH_PRIEST -> {
                abilities.add(new HealAbility(
                        (float) (effectDouble("heal.high_priest", 0.4) * (1 + mobState.getSummoningBonusHealingFactor())),
                        effectInt("heal.range", 5), twMob));
            }
            case ENDERMITE -> {
                abilities.add(new TPOnHit(
                        (int) (effectInt("endermite.tp_distance", 5) * (1 + mobState.getSummoningBonusTpDistanceFactor())),
                        twMob));
            }
            case BLACK_SPIDER -> {
                // Web: full tower stop (amplifier 1.0F -> Tower treats
                // slownessAmplifier >= 2.0 as stopped) unless stop_tower is off,
                // in which case the legacy attack-speed reduction applies.
                float amplifier = effectBoolean("web.stop_tower", true)
                        ? 1.0F
                        : (float) effectDouble("web.black_spider_slow", 0.2);
                abilities.add(new SlowAbility(twMob,
                        effectInt("web.range", 5), amplifier, effectInt("web.duration", 2)));
            }
            case SPIDER_JOCKEY -> {
                float amplifier = effectBoolean("web.stop_tower", true)
                        ? 1.0F
                        : (float) (effectDouble("web.spider_jockey_slow", 0.4)
                                * (1 + mobState.getSummoningBonusSlowFactor()));
                abilities.add(new SlowAbility(twMob,
                        effectInt("web.range", 5), amplifier, effectInt("web.duration", 2)));
            }
            case CREEPER -> {
                abilities.add(new StunAbility(
                        effectInt("stun.creeper_range", 5), effectInt("stun.duration", 2), twMob));
            }
            case CHARGED_CREEPER -> {
                abilities.add(new StunAbility(
                        (int) (effectInt("stun.charged_creeper_range", 8)
                                * (1 + mobState.getSummoningBonusStunRange())),
                        effectInt("stun.duration", 2), twMob));
            }
            case SQUID -> {
                abilities.add(new BlindAbility(
                        effectInt("blind.range", 5),
                        (float) (effectDouble("blind.amplifier", 0.33)
                                * (1 + mobState.getSummoningBonusBlindFactor())),
                        effectInt("blind.duration", 5), twMob));
            }
            case LEATHER_ZOMBIE -> {
                abilities.add(new DamageAbsorber((float) effectDouble("absorb.leather_zombie", 0.25), twMob));
            }
            case GOLD_ZOMBIE -> {
                abilities.add(new DamageAbsorber((float) effectDouble("absorb.gold_zombie", 0.6), twMob));
            }
            case DIAMOND_ZOMBIE -> {
                abilities.add(new DamageAbsorber((float) effectDouble("absorb.diamond_zombie", 0.8), twMob));
            }
            case WILD_HORSE -> {
                abilities.add(new ReduceSlowAbility((float) effectDouble("reduce_slow.wild_horse", 0.5)));
            }
            case ZOMBIE -> {
                abilities.add(new SplitAbility(twMob));
            }
            case DEATH_RIDER -> {
                abilities.add(new RespawnAbility(twMob));
                abilities.add(new NoKillBonusesAbility());
            }
            case GHAST -> {
                // Ghast resets to the lane entrance instead of dying when it
                // reaches the end of the path, and it does so repeatedly until
                // it is killed ("Reset when reach the end of the path!").
                abilities.add(new RespawnAbility(twMob));
                abilities.add(new NoKillBonusesAbility());
                abilities.add(new DamageAbsorber((float) effectDouble("absorb.ghast", 1.0), twMob));
            }
        }
    }
}
