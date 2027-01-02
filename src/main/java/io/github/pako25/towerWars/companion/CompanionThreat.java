package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.arena.MobType;

import java.util.EnumSet;
import java.util.Set;

/**
 * Battlefield threats a companion can observe on its lane and counter with towers.
 */
public enum CompanionThreat {
    /** Many small/cheap monsters: splash and slow are best. */
    SWARM,
    /** High movement speed / runners and leak threats. */
    FAST,
    /** Monsters with area-attack dodge (Wolf / Rabbit / Wild Cat). */
    DODGER,
    /** Priests / High Priests that heal nearby monsters. */
    HEALER,
    /** Monsters with abilities that disrupt towers or themselves (web, stun, blind, heal, respawn). */
    ABILITY_CASTER,
    /** Damage-absorbing monsters (Leather/Gold/Diamond Zombie, Ghast). */
    ARMORED,
    /** Zombies that split into Mini Zombies on death. */
    SPLITTER,
    /** High-health monsters that take sustained single-target damage. */
    TANK,
    /** Ghast / Death Rider bosses. */
    BOSS;

    /** Threat tags contributed by one attacking monster type. */
    public static Set<CompanionThreat> of(MobType type) {
        if (type == null) return Set.of();
        EnumSet<CompanionThreat> tags = EnumSet.noneOf(CompanionThreat.class);
        switch (type) {
            case SILVERFISH, CHICKEN, SHEEP, CAVE_SPIDER, MINI_ZOMBIE -> tags.add(SWARM);
            case WOLF -> { tags.add(SWARM); tags.add(FAST); tags.add(DODGER); }
            case RABBIT -> { tags.add(FAST); tags.add(DODGER); tags.add(TANK); }
            case WILD_CAT -> { tags.add(FAST); tags.add(DODGER); tags.add(TANK); }
            case BLACK_SPIDER -> { tags.add(FAST); tags.add(ABILITY_CASTER); }
            case SPIDER_JOCKEY -> { tags.add(FAST); tags.add(ABILITY_CASTER); tags.add(TANK); }
            case CREEPER -> { tags.add(ABILITY_CASTER); tags.add(TANK); }
            case CHARGED_CREEPER -> { tags.add(FAST); tags.add(ABILITY_CASTER); tags.add(TANK); }
            case ZOMBIE -> { tags.add(SPLITTER); tags.add(ABILITY_CASTER); }
            case PRIEST -> { tags.add(HEALER); tags.add(ABILITY_CASTER); tags.add(TANK); }
            case HIGH_PRIEST -> { tags.add(HEALER); tags.add(ABILITY_CASTER); tags.add(TANK); }
            case ENDERMITE -> { tags.add(ABILITY_CASTER); tags.add(TANK); }
            case SQUID -> { tags.add(ABILITY_CASTER); tags.add(TANK); }
            case LEATHER_ZOMBIE -> { tags.add(ARMORED); tags.add(TANK); }
            case GOLD_ZOMBIE -> { tags.add(ARMORED); tags.add(TANK); }
            case DIAMOND_ZOMBIE -> { tags.add(ARMORED); tags.add(TANK); }
            case PIGGY_BANK, RAINBOW_SHEEP, MAD_COW, WILD_HORSE, ZOMBIE_PIGMAN, WITHER_SKELETON, RUNNING_IRON_GOLEM -> tags.add(TANK);
            case GHAST -> { tags.add(ARMORED); tags.add(ABILITY_CASTER); tags.add(TANK); tags.add(BOSS); }
            case DEATH_RIDER -> { tags.add(FAST); tags.add(ABILITY_CASTER); tags.add(TANK); tags.add(BOSS); }
            default -> { }
        }
        return tags;
    }
}
