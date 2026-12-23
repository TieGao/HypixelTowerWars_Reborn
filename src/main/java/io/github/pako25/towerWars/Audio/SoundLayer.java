package io.github.pako25.towerWars.Audio;

import java.util.Locale;

/**
 * One vanilla Minecraft sound layer of a cue, in a Bukkit-free form so the
 * parsing/clamping rules can be unit tested without a server.
 *
 * @param sound  either a lower-case namespaced sound key without the
 *               {@code minecraft:} prefix (e.g. {@code block.stone.place}) or,
 *               for legacy Bukkit constant spelling, the upper-case constant
 *               name (e.g. {@code BLOCK_NOTE_BLOCK_HAT}); empty means silent
 * @param volume relative volume, clamped to {@code 0..MAX_VOLUME}
 * @param pitch  playback pitch, clamped to {@code MIN_PITCH..MAX_PITCH}
 */
public record SoundLayer(String sound, float volume, float pitch) {

    /** Upper bound for a single layer; louder values are clamped to protect ears. */
    public static final float MAX_VOLUME = 2.0F;
    /** Minecraft's own useful pitch range; values outside it are clamped. */
    public static final float MIN_PITCH = 0.5F;
    public static final float MAX_PITCH = 2.0F;

    public SoundLayer {
        sound = normalizeKey(sound);
        volume = clampVolume(volume);
        pitch = clampPitch(pitch);
    }

    /** Convenience factory used by {@link SoundCue} and tests (double literals are nicer there). */
    public static SoundLayer of(String sound, double volume, double pitch) {
        return new SoundLayer(sound, (float) volume, (float) pitch);
    }

    public boolean isSilent() {
        return sound.isEmpty() || volume <= 0.0F;
    }

    /**
     * Accepts both modern resource-location keys ({@code block.stone.place},
     * optionally prefixed with {@code minecraft:}) and Bukkit-style constant
     * names ({@code BLOCK_NOTE_BLOCK_HAT}). Dotted keys are normalised to
     * lower case; dot-less names are normalised to the upper-case enum spelling
     * (they cannot naively become dotted keys because e.g. {@code NOTE_BLOCK}
     * is a single path segment). Returns an empty string for
     * {@code none}/{@code off}/blank values, which mean "muted".
     */
    public static String normalizeKey(String raw) {
        if (raw == null) return "";
        String key = raw.trim();
        if (key.isEmpty() || key.equalsIgnoreCase("none") || key.equalsIgnoreCase("off") || key.equals("-")) {
            return "";
        }
        if (key.regionMatches(true, 0, "minecraft:", 0, "minecraft:".length())) {
            key = key.substring("minecraft:".length()).trim();
            if (key.isEmpty()) return "";
        }
        return key.contains(".") ? key.toLowerCase(Locale.ROOT) : key.toUpperCase(Locale.ROOT);
    }

    public static float clampVolume(double volume) {
        if (Double.isNaN(volume) || volume <= 0.0D) return 0.0F;
        if (volume >= MAX_VOLUME) return MAX_VOLUME;
        return (float) volume;
    }

    public static float clampPitch(double pitch) {
        if (Double.isNaN(pitch)) return 1.0F;
        if (pitch <= MIN_PITCH) return MIN_PITCH;
        if (pitch >= MAX_PITCH) return MAX_PITCH;
        return (float) pitch;
    }
}
