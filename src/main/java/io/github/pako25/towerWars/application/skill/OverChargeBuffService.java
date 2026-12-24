package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Audio.SoundCue;
import io.github.pako25.towerWars.content.skill.SkillCastContext;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.Player.DisplayNames;
import io.github.pako25.towerWars.Skill.SkillRules;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.Tower.TowerType;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Creates and expires temporary OverCharge tower buffs through
 * {@link Tower#applyOvercharge} and {@link Tower#clearOvercharge}.
 */
public final class OverChargeBuffService {

    private static final double OVERCHARGE_SIGHT_MIN_DOT = 0.95;
    private static final double OVERCHARGE_MAX_DISTANCE = 30.0;

    private final MessageSink messages;

    @FunctionalInterface
    public interface MessageSink {
        void sendThrottled(Player player, String key, Object... args);
    }

    public OverChargeBuffService(MessageSink messages) {
        this.messages = messages;
    }

    /** Behaviour-facing entry point: resolves Bukkit objects from the context. */
    public boolean cast(SkillCastContext context) {
        if (context == null) return false;
        return cast(context.unwrap(Player.class),
                context.unwrap(Track.class),
                context.unwrap(Game.class),
                context.unwrap(Entity.class),
                context.unwrap(Block.class),
                context.unwrap(SkillConfigAccess.class));
    }

    public boolean cast(Player player, Track track, Game game,
                        Entity clickedEntity, Block clickedBlock, SkillConfigAccess config) {
        if (player == null || track == null || game == null || config == null) return false;

        Tower target = resolveTower(player, track, clickedEntity, clickedBlock);
        if (target == null) {
            messages.sendThrottled(player, "skill.no_target");
            return false;
        }
        if (target.getTowerType() == TowerType.VILLAGER) {
            messages.sendThrottled(player, "skill.overcharge.invalid_target");
            return false;
        }

        double multiplier = SkillRules.clampOverchargeMultiplier(
                config.doubleValue("overcharge.multiplier", 2.0));
        int durationSeconds = Math.max(1, config.intValue("overcharge.duration_seconds", 15));
        int endTick = game.getTickCounter() + SkillRules.overchargeDurationTicks(durationSeconds);
        boolean newlyApplied = target.applyOvercharge(multiplier, endTick, player.getUniqueId());
        if (newlyApplied) {
            player.sendMessage(Lang.c(player, "skill.overcharge.applied",
                    DisplayNames.tower(player, target.getTowerType(), target.getTowerType().name()),
                    SkillLaneSupport.formatMultiplier(multiplier), durationSeconds));
            track.playSound(SoundCue.SKILL_OVERCHARGE);
            renderOvercharge(target);
        } else {
            player.sendMessage(Lang.c(player, "skill.overcharge.refreshed",
                    DisplayNames.tower(player, target.getTowerType(), target.getTowerType().name()),
                    durationSeconds));
        }
        return true;
    }

    /** Safety net for buff expiry in addition to {@code Tower#tickOvercharge}. */
    public void tick(Collection<Track> tracks) {
        if (tracks == null || tracks.isEmpty()) return;
        Set<Track> seen = new HashSet<>();
        for (Track track : tracks) {
            if (track == null || !seen.add(track) || track.getTowers() == null) continue;
            for (Tower tower : track.getTowers().values()) {
                if (tower == null || !tower.isOvercharged()) continue;
                Game game = track.getGame();
                if (game == null || game.getTickCounter() >= tower.getOverchargeEndTick()) {
                    tower.clearOvercharge(true);
                }
            }
        }
    }

    public void clearForTrack(Track track) {
        if (track == null || track.getTowers() == null) return;
        for (Tower tower : track.getTowers().values()) {
            if (tower != null) tower.clearOvercharge(false);
        }
    }

    public void clearAll(Collection<Track> tracks) {
        if (tracks == null) return;
        for (Track track : tracks) clearForTrack(track);
    }

    private static Tower resolveTower(Player player, Track track, Entity clickedEntity, Block clickedBlock) {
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

    public static Tower findTowerByEntity(Track track, Entity clickedEntity) {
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

    private static void renderOvercharge(Tower tower) {
        Location location = tower.getLocation();
        World world = location.getWorld();
        if (world == null) return;
        Location center = location.clone().add(0.5, 1.5, 0.5);
        world.spawnParticle(Particle.ELECTRIC_SPARK, center, 24, 0.5, 0.7, 0.5, 0.05);
    }
}
