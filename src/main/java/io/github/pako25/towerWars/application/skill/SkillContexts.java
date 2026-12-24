package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.Arena.MobType;
import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Audio.SoundCue;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.content.skill.DamageDealer;
import io.github.pako25.towerWars.content.skill.MessageSender;
import io.github.pako25.towerWars.content.skill.ParticleSpawner;
import io.github.pako25.towerWars.content.skill.SkillCastContext;
import io.github.pako25.towerWars.content.skill.SkillCleanupContext;
import io.github.pako25.towerWars.content.skill.SkillTickContext;
import io.github.pako25.towerWars.content.skill.SoundPlayer;
import io.github.pako25.towerWars.content.skill.StatusEffectApplier;
import io.github.pako25.towerWars.content.skill.TargetFinder;
import io.github.pako25.towerWars.domain.skill.SkillTarget;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Bukkit adapter that translates the Bukkit-free {@code Skill*Context} ports
 * into live plugin state and collaborator handlers.
 */
public final class SkillContexts {

    private final BukkitContext context;

    public SkillContexts(JavaPlugin plugin, SkillConfigAccess config,
                         MessageSink throttledFeedback,
                         FireballSkillHandler fireballs,
                         PortalSkillHandler portals,
                         OverChargeBuffService overcharges) {
        this.context = new BukkitContext(plugin, config, throttledFeedback,
                fireballs, portals, overcharges);
    }

    @FunctionalInterface
    public interface MessageSink {
        void sendThrottled(Player player, String key, Object... args);
    }

    public SkillCastContext cast() {
        return context;
    }

    public SkillTickContext tick() {
        return context;
    }

    public SkillCleanupContext cleanup(String reason) {
        context.reason = reason;
        return context;
    }

    /** Resets transient per-cast state before another cast uses the same adapter. */
    public void resetForCast(TWPlayer twPlayer, Player player, Track track, Game game,
                             String skillId, Entity clickedEntity, Block clickedBlock) {
        context.twPlayer = twPlayer;
        context.player = player;
        context.track = track;
        context.game = game;
        context.skillId = skillId;
        context.clickedEntity = clickedEntity;
        context.clickedBlock = clickedBlock;
        context.mobIndex.clear();
    }

    private static final class BukkitContext
            implements SkillCastContext, SkillTickContext, SkillCleanupContext {

        private final JavaPlugin plugin;
        private final SkillConfigAccess config;
        private TWPlayer twPlayer;
        private Player player;
        private Track track;
        private Game game;
        private final MessageSink throttledFeedback;
        private final FireballSkillHandler fireballs;
        private final PortalSkillHandler portals;
        private final OverChargeBuffService overcharges;
        private final Map<String, TWMob> mobIndex = new HashMap<>();
        private final ParticleSpawner particles = this::spawnParticle;
        private final TargetFinder targets = this::findTargets;
        private final DamageDealer damage = this::dealDamage;
        private final MessageSender messages = this::sendMessage;
        private final StatusEffectApplier status = new StatusEffectApplier() {
            @Override
            public void stun(String targetId, int seconds) {
                TWMob mob = mobIndex.get(targetId);
                if (mob != null && mob.isAlive()) mob.applySkillStun(seconds);
            }

            @Override
            public void swallow(String targetId, boolean rewardOnSwallow) {
                TWMob mob = mobIndex.get(targetId);
                if (mob != null && mob.isAlive()) mob.swallowBySkill(rewardOnSwallow);
            }
        };
        private final SoundPlayer sounds = (laneId, cueId) -> {
            SoundCue cue = SoundCue.fromId(cueId);
            if (cue != null && track != null) track.playSound(cue);
        };
        private String skillId;
        private String reason = "tick";
        private Entity clickedEntity;
        private Block clickedBlock;

        private BukkitContext(JavaPlugin plugin, SkillConfigAccess config,
                              MessageSink throttledFeedback,
                              FireballSkillHandler fireballs,
                              PortalSkillHandler portals,
                              OverChargeBuffService overcharges) {
            this.plugin = plugin;
            this.config = config;
            this.throttledFeedback = throttledFeedback;
            this.fireballs = fireballs;
            this.portals = portals;
            this.overcharges = overcharges;
        }

        @Override
        public String skillId() {
            return skillId;
        }

        @Override
        public String casterId() {
            return player == null ? "" : player.getUniqueId().toString();
        }

        @Override
        public String laneId() {
            return track == null ? "" : track.getUUID().toString();
        }

        @Override
        public int currentTick() {
            return game == null ? 0 : game.getTickCounter();
        }

        @Override
        public String reason() {
            return reason;
        }

        @Override
        public int configInt(String path, int fallback) {
            return config == null ? fallback : config.intValue(path, fallback);
        }

        @Override
        public double configDouble(String path, double fallback) {
            return config == null ? fallback : config.doubleValue(path, fallback);
        }

        @Override
        public boolean configBoolean(String path, boolean fallback) {
            return config == null ? fallback : config.booleanValue(path, fallback);
        }

        @Override
        public ParticleSpawner particles() {
            return particles;
        }

        @Override
        public TargetFinder targets() {
            return targets;
        }

        @Override
        public DamageDealer damage() {
            return damage;
        }

        @Override
        public MessageSender messages() {
            return messages;
        }

        @Override
        public StatusEffectApplier status() {
            return status;
        }

        @Override
        public SoundPlayer sounds() {
            return sounds;
        }

        @Override
        public <T> T unwrap(Class<T> type) {
            if (type == null) return null;
            if (type == FireballSkillHandler.class) return type.cast(fireballs);
            if (type == PortalSkillHandler.class) return type.cast(portals);
            if (type == OverChargeBuffService.class) return type.cast(overcharges);
            if (type == SkillConfigAccess.class) return type.cast(config);
            if (type == TWPlayer.class) return type.cast(twPlayer);
            if (type == Player.class) return type.cast(player);
            if (type == Track.class) return type.cast(track);
            if (type == Game.class) return type.cast(game);
            if (type == Block.class) return type.cast(clickedBlock);
            if (type == Entity.class) return type.cast(clickedEntity);
            if (type == JavaPlugin.class) return type.cast(plugin);
            return null;
        }

        private List<SkillTarget> findTargets(String selector, double x, double y, double z, double radius) {
            mobIndex.clear();
            List<SkillTarget> result = new ArrayList<>();
            if (track == null || !"lane_alive".equals(selector)) return result;
            for (TWMob mob : SkillLaneSupport.aliveMobs(track)) {
                String id = "mob-" + Integer.toHexString(System.identityHashCode(mob));
                mobIndex.put(id, mob);
                Location location = mob.getLocation();
                SkillTarget target = new SkillTarget(id, "mob",
                        location.getX(), location.getY(), location.getZ(),
                        mob.getMaxHealth(), isBoss(mob.getMobType()), mob.getMobType().name());
                if (radius > 0.0 && target.distanceTo(x, y, z) > radius) continue;
                result.add(target);
            }
            return result;
        }

        private boolean dealDamage(String targetId, int amount, boolean bypassAbsorber) {
            TWMob mob = mobIndex.get(targetId);
            return mob != null && mob.isAlive() && mob.takeSkillDamage(amount, bypassAbsorber);
        }

        private void sendMessage(String recipientId, String key, Object... args) {
            if (player == null || key == null) return;
            if (isFeedbackKey(key)) {
                throttledFeedback.sendThrottled(player, key, args);
            } else if (recipientId.isEmpty() || recipientId.equals(casterId())) {
                player.sendMessage(Lang.c(player, key, args));
            } else {
                Player recipient = org.bukkit.Bukkit.getPlayer(UUID.fromString(recipientId));
                if (recipient != null && recipient.isOnline()) {
                    recipient.sendMessage(Lang.c(recipient, key, args));
                }
            }
        }

        private void spawnParticle(String effectId, double x, double y, double z, int count) {
            if (track == null || track.getTrackSpawn() == null) return;
            World world = track.getTrackSpawn().getWorld();
            if (world == null) return;
            try {
                Particle particle = Particle.valueOf(effectId.toUpperCase(Locale.ROOT));
                world.spawnParticle(particle, x, y, z, Math.max(1, count), 0.0, 0.0, 0.0, 0.02);
            } catch (IllegalArgumentException ignored) {
                // Unknown effect id from an extension behaviour: skip silently.
            }
        }

        private static boolean isBoss(MobType type) {
            return type == MobType.GHAST || type == MobType.DEATH_RIDER;
        }

        private static boolean isFeedbackKey(String key) {
            return key.contains("no_target")
                    || key.contains("no_permission")
                    || key.contains("not_in_game")
                    || key.contains("invalid_")
                    || key.contains("disabled")
                    || key.contains("cooldown")
                    || key.contains("locked_in_game")
                    || key.equals("skill.dead")
                    || key.equals("skill.unknown");
        }
    }
}
