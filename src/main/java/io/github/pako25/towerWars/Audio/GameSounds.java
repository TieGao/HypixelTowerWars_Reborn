package io.github.pako25.towerWars.Audio;

import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.CustomConfig;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Tower.TowerType;
import io.github.pako25.towerWars.TowerWars;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Runtime sound dispatcher for all gameplay cues.
 *
 * <p>Everything is configured in {@code sounds.yml} (loaded through
 * {@link CustomConfig}); no resource pack or bundled audio is required because
 * every cue uses standard Minecraft sound events. Missing/blank layers fall
 * back safely, unknown IDs are skipped with a warning, and the whole system can
 * be muted with {@code enabled: false}.</p>
 *
 * <p>Cues use a mix of personal playback (guaranteed to be heard by the lane
 * owner regardless of distance) and world playback (explosions). High-frequency
 * cues (tower shots, kill rewards) go through a per-tick limiter so a full
 * board of Machine Guns / Teslas cannot flood the client with packets.</p>
 */
public final class GameSounds {

    public static final int DEFAULT_ATTACK_SOUNDS_PER_TICK = 6;
    public static final int DEFAULT_KILL_SOUNDS_PER_TICK = 3;
    private static final int MAX_SOUNDS_PER_TICK = 64;

    private record PlayableLayer(Sound sound, float volume, float pitch) {
    }

    private static final SoundLimiter ATTACK_LIMITER = new SoundLimiter();
    private static final SoundLimiter KILL_LIMITER = new SoundLimiter();
    private static final Map<SoundCue, SoundLimiter> THROTTLED_LIMITERS = new EnumMap<>(SoundCue.class);

    private static volatile boolean enabled = true;
    private static volatile float masterVolume = 1.0F;
    private static volatile int attackSoundsPerTick = DEFAULT_ATTACK_SOUNDS_PER_TICK;
    private static volatile int killSoundsPerTick = DEFAULT_KILL_SOUNDS_PER_TICK;
    private static volatile Map<SoundCue, List<PlayableLayer>> cues = builtInCues();

    private GameSounds() {
    }

    // ------------------------------------------------------------------
    // Configuration
    // ------------------------------------------------------------------

    /**
     * Re-reads {@code sounds.yml}. Called once at plugin enable and again from
     * {@code /towerwars config reload}. Safe to call repeatedly; the live
     * tables are swapped atomically after the new one has been fully built.
     */
    public static synchronized void reload() {
        FileConfiguration config = null;
        try {
            config = CustomConfig.getFileConfiguration("sounds");
        } catch (RuntimeException ex) {
            warn("sounds.yml is not loaded yet; using built-in cue defaults (" + ex.getMessage() + ")");
        }

        boolean newEnabled = config == null || config.getBoolean("enabled", true);
        double rawMaster = config == null ? 1.0D : config.getDouble("volume", 1.0D);
        float newMaster = SoundLayer.clampVolume(rawMaster);
        int newAttackLimit = clampLimit(config == null
                ? DEFAULT_ATTACK_SOUNDS_PER_TICK
                : config.getInt("limits.attack_sounds_per_tick", DEFAULT_ATTACK_SOUNDS_PER_TICK));
        int newKillLimit = clampLimit(config == null
                ? DEFAULT_KILL_SOUNDS_PER_TICK
                : config.getInt("limits.kill_sounds_per_tick", DEFAULT_KILL_SOUNDS_PER_TICK));

        EnumMap<SoundCue, List<PlayableLayer>> built = new EnumMap<>(SoundCue.class);
        int enabledCues = 0;
        int layerCount = 0;
        int skipped = 0;

        for (SoundCue cue : SoundCue.values()) {
            List<SoundLayer> configured;
            if (config == null) {
                configured = cue.defaultLayers();
            } else {
                configured = new ArrayList<>();
                List<Map<?, ?>> rawLayers = config.getMapList("cues." + cue.id());
                for (Map<?, ?> raw : rawLayers) {
                    if (raw == null) continue;
                    Object soundValue = raw.get("sound");
                    if (soundValue == null) {
                        warn("cues." + cue.id() + ": layer has no 'sound' key; skipped");
                        skipped++;
                        continue;
                    }
                    String key = SoundLayer.normalizeKey(String.valueOf(soundValue));
                    if (key.isEmpty()) continue; // explicit blank / none = muted layer
                    double volume = asDouble(raw.get("volume"), 1.0D);
                    double pitch = asDouble(raw.get("pitch"), 1.0D);
                    configured.add(SoundLayer.of(key, volume, pitch));
                }
            }

            List<PlayableLayer> playable = new ArrayList<>();
            for (SoundLayer layer : configured) {
                if (layer.isSilent()) continue;
                Sound sound = resolveSound(layer.sound());
                if (sound == null) {
                    warn("cues." + cue.id() + ": unknown Minecraft sound '" + layer.sound() + "' (layer skipped)");
                    skipped++;
                    continue;
                }
                playable.add(new PlayableLayer(sound, layer.volume(), layer.pitch()));
            }
            built.put(cue, List.copyOf(playable));
            if (!playable.isEmpty()) {
                enabledCues++;
                layerCount += playable.size();
            }
        }

        enabled = newEnabled;
        masterVolume = newMaster;
        attackSoundsPerTick = newAttackLimit;
        killSoundsPerTick = newKillLimit;
        cues = Collections.unmodifiableMap(built);

        Logger logger = logger();
        if (logger != null) {
            logger.info("[sounds] " + enabledCues + "/" + SoundCue.values().length + " cues configured, "
                    + layerCount + " layers"
                    + (skipped > 0 ? ", " + skipped + " skipped" : "")
                    + "; enabled=" + newEnabled
                    + ", volume=" + newMaster
                    + ", attack/tick=" + newAttackLimit
                    + ", kill/tick=" + newKillLimit);
            if (config != null && enabledCues == 0) {
                logger.warning("[sounds] no cues were loaded from sounds.yml — check the 'cues' section");
            }
        }
    }

    public static boolean isEnabled() {
        return enabled;
    }

    /**
     * Number of cues that currently have at least one audible, valid layer.
     * Useful for diagnostics and for a reload smoke check.
     */
    public static int configuredCueCount() {
        int count = 0;
        for (List<PlayableLayer> layers : cues.values()) {
            if (!layers.isEmpty()) count++;
        }
        return count;
    }

    // ------------------------------------------------------------------
    // Playback
    // ------------------------------------------------------------------

    /** Plays a cue for one player, at their own position (always audible to them). */
    public static void play(Player player, SoundCue cue) {
        if (player == null || cue == null || !player.isOnline()) return;
        List<PlayableLayer> layers = audibleLayers(cue);
        if (layers.isEmpty()) return;
        Location at = player.getLocation();
        float master = masterVolume;
        for (PlayableLayer layer : layers) {
            float volume = layer.volume() * master;
            if (volume <= 0.0F) continue;
            player.playSound(at, layer.sound(), volume, layer.pitch());
        }
    }

    /** Plays a cue spatially at a world location (for explosions / map events). */
    public static void playAt(Location location, SoundCue cue) {
        if (location == null || cue == null) return;
        World world = location.getWorld();
        if (world == null) return;
        List<PlayableLayer> layers = audibleLayers(cue);
        if (layers.isEmpty()) return;
        float master = masterVolume;
        for (PlayableLayer layer : layers) {
            float volume = layer.volume() * master;
            if (volume <= 0.0F) continue;
            world.playSound(location, layer.sound(), volume, layer.pitch());
        }
    }

    /** Plays a cue to every member of a lane/team, personally at their location. */
    public static void playToTrack(Track track, SoundCue cue) {
        if (track == null || cue == null) return;
        if (audibleLayers(cue).isEmpty()) return;
        List<TWPlayer> members;
        try {
            members = new ArrayList<>(track.getMembers());
        } catch (RuntimeException ex) {
            return;
        }
        for (TWPlayer member : members) {
            if (member == null) continue;
            play(member.getPlayer(), cue);
        }
    }

    /** Plays a cue to every player in every lane of a running game. */
    public static void playToGame(Game game, SoundCue cue) {
        if (game == null || cue == null) return;
        if (audibleLayers(cue).isEmpty()) return;
        List<Track> tracks;
        try {
            tracks = new ArrayList<>(game.getTrackList());
        } catch (RuntimeException ex) {
            return;
        }
        for (Track track : tracks) {
            playToTrack(track, cue);
        }
    }

    /**
     * Tower-shot cue for the lane, capped by {@code limits.attack_sounds_per_tick}.
     * Called from {@code Tower.resetCooldown()} for every tower that fires.
     */
    public static void playTowerAttack(Track track, TowerType type) {
        if (track == null || type == null) return;
        SoundCue cue = SoundCue.attackCueFor(type);
        if (cue == null) return;
        if (audibleLayers(cue).isEmpty()) return;
        Game game = track.getGame();
        long tick = game == null ? 0L : game.getTickCounter();
        if (!ATTACK_LIMITER.tryAcquire(tick, attackSoundsPerTick)) return;
        playToTrack(track, cue);
    }

    /**
     * Kill-reward cue for the lane, capped by {@code limits.kill_sounds_per_tick}.
     * Called from {@code TWMob.despawn(true)} after a monster actually dies.
     */
    public static void playMobKilled(Track track) {
        if (track == null) return;
        SoundCue cue = SoundCue.MOB_KILLED;
        if (audibleLayers(cue).isEmpty()) return;
        Game game = track.getGame();
        long tick = game == null ? 0L : game.getTickCounter();
        if (!KILL_LIMITER.tryAcquire(tick, killSoundsPerTick)) return;
        playToTrack(track, cue);
    }

    /**
     * Plays a cue to a lane at most {@code maxPerWindow} times per 50 ms
     * window. Used for short feedback that arrives in bursts (for example an
     * AoE stun touching a dozen towers in the same tick).
     */
    public static synchronized void playThrottledToTrack(Track track, SoundCue cue, int maxPerWindow) {
        if (track == null || cue == null || maxPerWindow <= 0) return;
        if (audibleLayers(cue).isEmpty()) return;
        SoundLimiter limiter = THROTTLED_LIMITERS.computeIfAbsent(cue, ignored -> new SoundLimiter());
        long window = System.currentTimeMillis() / 50L;
        if (!limiter.tryAcquire(window, maxPerWindow)) return;
        playToTrack(track, cue);
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private static List<PlayableLayer> audibleLayers(SoundCue cue) {
        if (!enabled || masterVolume <= 0.0F) return List.of();
        List<PlayableLayer> layers = cues.get(cue);
        return layers == null ? List.of() : layers;
    }

    private static Map<SoundCue, List<PlayableLayer>> builtInCues() {
        EnumMap<SoundCue, List<PlayableLayer>> built = new EnumMap<>(SoundCue.class);
        for (SoundCue cue : SoundCue.values()) {
            List<PlayableLayer> playable = new ArrayList<>();
            for (SoundLayer layer : cue.defaultLayers()) {
                if (layer.isSilent()) continue;
                Sound sound = resolveSound(layer.sound());
                if (sound != null) {
                    playable.add(new PlayableLayer(sound, layer.volume(), layer.pitch()));
                }
            }
            built.put(cue, List.copyOf(playable));
        }
        return Collections.unmodifiableMap(built);
    }

    /**
     * Resolves modern namespaced keys ({@code block.stone.place}) and accepts
     * the legacy Bukkit enum spelling ({@code BLOCK_STONE_PLACE}) as a fallback.
     */
    private static Sound resolveSound(String key) {
        if (key == null || key.isEmpty()) return null;
        // Legacy Bukkit enum constant (normalised to upper case by SoundLayer).
        if (!key.contains(".")) {
            try {
                return Sound.valueOf(key);
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        try {
            NamespacedKey namespaced = key.contains(":")
                    ? NamespacedKey.fromString(key)
                    : NamespacedKey.fromString("minecraft:" + key);
            if (namespaced != null) {
                Sound sound = Registry.SOUNDS.get(namespaced);
                if (sound != null) return sound;
            }
        } catch (RuntimeException ignored) {
            // Fall through to the enum lookup below.
        }
        try {
            return Sound.valueOf(key.replace('.', '_').toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static int clampLimit(int value) {
        return Math.max(0, Math.min(MAX_SOUNDS_PER_TICK, value));
    }

    private static double asDouble(Object value, double fallback) {
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static Logger logger() {
        try {
            JavaPlugin plugin = TowerWars.getPlugin();
            return plugin == null ? null : plugin.getLogger();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void warn(String message) {
        Logger logger = logger();
        if (logger != null) logger.warning("[sounds] " + message);
    }
}
