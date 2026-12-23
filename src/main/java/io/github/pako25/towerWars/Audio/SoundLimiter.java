package io.github.pako25.towerWars.Audio;

/**
 * A tiny per-tick token limiter for cues that can fire dozens of times per
 * second (tower shots, kill rewards). Pure Java; unit tested without Bukkit.
 *
 * <p>A new {@code window} value (the game tick counter) resets the count, so a
 * restarted game whose counter goes backwards starts fresh as well.</p>
 */
public final class SoundLimiter {

    private long window = Long.MIN_VALUE;
    private int used;

    /**
     * Consumes one token in {@code window} when fewer than {@code limit} tokens
     * have been used there.
     *
     * @return true when the caller may play the sound
     */
    public boolean tryAcquire(long window, int limit) {
        if (limit <= 0) return false;
        if (window != this.window) {
            this.window = window;
            used = 0;
        }
        if (used >= limit) return false;
        used++;
        return true;
    }

    /** Tokens consumed in the current window (diagnostics/tests). */
    public int usedInCurrentWindow() {
        return used;
    }

    /** Forgets the current window; the next call starts from zero. */
    public void reset() {
        window = Long.MIN_VALUE;
        used = 0;
    }
}
