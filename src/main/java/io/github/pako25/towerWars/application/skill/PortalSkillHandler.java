package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.arena.TWMob;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.audio.SoundCue;
import io.github.pako25.towerWars.content.skill.SkillCastContext;
import io.github.pako25.towerWars.content.skill.SkillTickContext;
import io.github.pako25.towerWars.game.Game;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.skill.SkillRules;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Owns Cosmic Anomaly portals: target validation, BlockDisplay visuals,
 * monster swallowing and lifetime/summary reporting.
 */
public final class PortalSkillHandler {

    private final List<Portal> portals = new ArrayList<>();
    private final MessageSink messages;

    /** Delegates throttled failure feedback back to the orchestrator. */
    @FunctionalInterface
    public interface MessageSink {
        void sendThrottled(Player player, String key, Object... args);
    }

    public PortalSkillHandler(MessageSink messages) {
        this.messages = messages;
    }

    /** Behaviour-facing entry point: resolves Bukkit objects from the context. */
    public boolean cast(SkillCastContext context) {
        if (context == null) return false;
        return cast(context.unwrap(Player.class),
                context.unwrap(Track.class),
                context.unwrap(Game.class),
                context.unwrap(Block.class),
                context.unwrap(SkillConfigAccess.class));
    }

    public boolean cast(Player player, Track track, Game game, Block clickedBlock, SkillConfigAccess config) {
        if (player == null || track == null || game == null || config == null) return false;
        Block targetBlock = clickedBlock != null ? clickedBlock : player.getTargetBlockExact(30);
        if (targetBlock == null
                || targetBlock.isLiquid()
                || targetBlock.getWorld() == null
                || track.getTrackSpawn().getWorld() == null
                || !targetBlock.getWorld().equals(track.getTrackSpawn().getWorld())
                || !track.isLocationInsideTrackBounds(targetBlock.getLocation())) {
            messages.sendThrottled(player, "skill.cosmic_anomaly.invalid_location");
            return false;
        }

        int size = Math.max(1, config.intValue("cosmic_anomaly.size", 3));
        int maxSwallow = Math.max(0, config.intValue("cosmic_anomaly.max_swallow", 5));
        int durationSeconds = Math.max(0, config.intValue("cosmic_anomaly.portal_duration_seconds", 10));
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

    /** Advances every active portal once per skill tick. */
    public void tick(SkillConfigAccess config) {
        if (portals.isEmpty() || config == null) return;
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
                swallowMobs(portal, config);
                if (!SkillRules.canSwallowMore(portal.swallowed, portal.maxSwallow)) {
                    // The original portal vanishes after its fifth monster (or
                    // the configured max) instead of leaving a dead visual.
                    finishPortal(portal);
                    removePortalVisuals(portal);
                    iterator.remove();
                    continue;
                }
            }
            renderPortal(portal);
        }
    }

    public void tick(SkillTickContext context) {
        tick(context == null ? null : context.unwrap(SkillConfigAccess.class));
    }

    private void swallowMobs(Portal portal, SkillConfigAccess config) {
        boolean rewardOnSwallow = config.booleanValue("cosmic_anomaly.reward_on_swallow", true);
        boolean bossImmune = config.booleanValue("cosmic_anomaly.boss_immune", true);
        int swallowedNow = 0;
        for (TWMob mob : SkillLaneSupport.snapshotActiveMobs(portal.track)) {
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
            // The monster can belong to a headless companion lane, so keep the
            // generic summoner; fall back to the caster only when it is unknown.
            io.github.pako25.towerWars.arena.MobSummoner originalSummoner = mob.getSummoner();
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

    private static void finishPortal(Portal portal) {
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

    private static void renderPortal(Portal portal) {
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
     * BlockDisplay tiles (flat purple portal texture). No real nether portal
     * blocks are placed, so nothing can teleport players or overwrite the arena.
     */
    private static void spawnPortalVisuals(Portal portal) {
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

    private static void removePortalVisuals(Portal portal) {
        if (portal == null) return;
        for (BlockDisplay display : portal.visuals) {
            if (display.isValid()) display.remove();
        }
        portal.visuals.clear();
    }

    private static void renderSwallow(Portal portal, Location mobLocation) {
        World world = mobLocation.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.PORTAL, mobLocation.clone().add(0, 1.0, 0), 20, 0.4, 0.6, 0.4, 0.1);
        world.spawnParticle(Particle.REVERSE_PORTAL, mobLocation.clone().add(0, 1.0, 0), 8, 0.3, 0.4, 0.3, 0.02);
    }

    public void removeForTrack(Track track) {
        if (track == null) return;
        Iterator<Portal> iterator = portals.iterator();
        while (iterator.hasNext()) {
            Portal portal = iterator.next();
            if (portal.track == track || portal.track.getUUID().equals(track.getUUID())) {
                removePortalVisuals(portal);
                iterator.remove();
            }
        }
    }

    public void clear() {
        for (Portal portal : portals) removePortalVisuals(portal);
        portals.clear();
    }

    public int activePortalCount() {
        return portals.size();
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
