package io.github.pako25.towerWars.Audio;

import io.github.pako25.towerWars.Tower.TowerType;

import java.util.List;

/**
 * Every sound event the gameplay can emit, together with the default layers
 * used when {@code sounds.yml} has no override. The values are a
 * <strong>reconstruction</strong>: public evidence confirms that the original
 * had placement/summon/life-loss sounds, but the exact IDs were never
 * published. Defaults follow the closest available indirect sources (old
 * 1.8.9 client behaviour, player reports and other TowerWars remakes); see
 * {@code 10_音效复原/} in the archive for the full evidence trail.
 *
 * <p>No Bukkit types are referenced here, so every cue and its default layers
 * are safe to inspect from plain JUnit tests.</p>
 */
public enum SoundCue {

    // --- lobby / match flow -------------------------------------------------
    COUNTDOWN("countdown", l("block.note_block.hat", 0.8, 1.0)),
    GAME_START("game_start", l("entity.player.levelup", 0.8, 1.2)),
    VICTORY("victory", l("ui.toast.challenge_complete", 1.0, 1.0)),
    DEFEAT("defeat", l("entity.villager.no", 1.0, 0.9)),
    LANE_ELIMINATED("lane_eliminated", l("entity.lightning_bolt.thunder", 0.6, 1.0)),
    POWER_CREEP("power_creep", l("entity.wither.spawn", 0.4, 1.0)),
    INCOME("income", l("entity.item.pickup", 0.35, 1.6)),

    // --- monsters / lives ---------------------------------------------------
    LIFE_LOST("life_lost",
            l("entity.player.hurt", 1.0, 0.8),
            l("block.anvil.land", 0.4, 0.6)),
    LIFE_STOLEN("life_stolen", l("entity.player.levelup", 0.5, 1.8)),
    SUMMON_SENT("summon_sent", l("ui.button.click", 0.6, 1.4)),
    MOB_KILLED("mob_killed", l("entity.experience_orb.pickup", 0.3, 1.2)),
    MOB_SPLIT("mob_split", l("entity.slime.squish", 0.5, 0.7)),
    MOB_BLINK("mob_blink", l("entity.enderman.teleport", 0.5, 1.0)),
    MOB_EXPLODE("mob_explode", l("entity.generic.explode", 0.6, 1.0)),
    TOWER_STUNNED("tower_stunned", l("block.fire.extinguish", 0.5, 1.2)),

    // --- towers -------------------------------------------------------------
    TOWER_PLACE("tower_place", l("block.stone.place", 1.0, 0.9)),
    TOWER_UPGRADE("tower_upgrade",
            l("block.anvil.use", 0.6, 1.3),
            l("entity.player.levelup", 0.5, 1.6)),
    TOWER_SPECIALIZE("tower_specialize",
            l("block.anvil.use", 0.8, 1.1),
            l("entity.player.levelup", 0.7, 1.4)),
    TOWER_SELL("tower_sell", l("entity.item.pickup", 0.8, 0.7)),
    TOWER_RANGE("tower_range", l("ui.button.click", 0.5, 1.3)),
    TOWER_ATTACK_ARCHER("tower_attack_archer", l("entity.arrow.shoot", 0.35, 1.2)),
    TOWER_ATTACK_SLIME("tower_attack_slime", l("entity.slime.squish", 0.35, 0.9)),
    TOWER_ATTACK_MAGMA("tower_attack_magma", l("entity.blaze.shoot", 0.3, 1.4)),
    TOWER_ATTACK_WITCH("tower_attack_witch", l("entity.witch.throw", 0.35, 1.2)),
    TOWER_ATTACK_ENDERMAN("tower_attack_enderman", l("entity.enderman.teleport", 0.35, 1.2)),
    TOWER_ATTACK_GUARDIAN("tower_attack_guardian", l("entity.guardian.attack", 0.35, 1.2)),
    TOWER_ATTACK_TESLA("tower_attack_tesla", l("block.respawn_anchor.charge", 0.35, 1.7)),

    // --- player skills ------------------------------------------------------
    SKILL_FIREBALL_CAST("skill_fireball_cast", l("entity.ghast.shoot", 0.7, 0.9)),
    SKILL_FIREBALL_IMPACT("skill_fireball_impact", l("entity.generic.explode", 1.0, 1.0)),
    SKILL_FREEZE("skill_freeze", l("entity.player.hurt_freeze", 0.8, 1.1)),
    SKILL_NUKE("skill_nuke",
            l("entity.lightning_bolt.thunder", 1.0, 0.8),
            l("entity.generic.explode", 0.8, 0.8)),
    SKILL_PORTAL_OPEN("skill_portal_open", l("block.portal.trigger", 0.6, 1.4)),
    SKILL_PORTAL_SWALLOW("skill_portal_swallow", l("entity.enderman.teleport", 0.6, 0.8)),
    SKILL_OVERCHARGE("skill_overcharge", l("block.beacon.activate", 0.6, 1.6)),

    // --- replica-only map events (extension, not original TowerWars) --------
    MAP_EVENT_WARNING("map_event_warning", l("block.anvil.place", 1.0, 0.7)),
    MAP_EVENT_IMPACT("map_event_impact",
            l("entity.generic.explode", 1.0, 0.8),
            l("block.anvil.land", 1.0, 0.6));

    private final String id;
    private final List<SoundLayer> defaultLayers;

    SoundCue(String id, SoundLayer... defaultLayers) {
        this.id = id;
        this.defaultLayers = List.of(defaultLayers);
    }

    /** Stable key under {@code cues:} in {@code sounds.yml}. */
    public String id() {
        return id;
    }

    /** Immutable default layers; empty only for a deliberately muted cue. */
    public List<SoundLayer> defaultLayers() {
        return defaultLayers;
    }

    /**
     * Attack cue for a tower type, or {@code null} for towers that do not
     * attack (Villager is a support tower).
     */
    public static SoundCue attackCueFor(TowerType type) {
        if (type == null) return null;
        return switch (type) {
            case ARCHER -> TOWER_ATTACK_ARCHER;
            case SLIME -> TOWER_ATTACK_SLIME;
            case MAGMA -> TOWER_ATTACK_MAGMA;
            case WITCH -> TOWER_ATTACK_WITCH;
            case ENDERMAN -> TOWER_ATTACK_ENDERMAN;
            case GUARDIAN -> TOWER_ATTACK_GUARDIAN;
            case TESLA -> TOWER_ATTACK_TESLA;
            case VILLAGER -> null;
        };
    }

    private static SoundLayer l(String sound, double volume, double pitch) {
        return SoundLayer.of(sound, volume, pitch);
    }
}
