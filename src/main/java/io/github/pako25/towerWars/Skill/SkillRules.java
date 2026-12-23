package io.github.pako25.towerWars.Skill;

/**
 * Pure-Java skill rules. No Bukkit types are referenced here so the rules can
 * be unit-tested with nothing but JUnit on the classpath.
 *
 * <p>The game advances {@code Game.tickCounter} once every 5 server ticks and
 * treats 4 counter increments as one second ({@code % 4 == 0}). Cooldowns and
 * buff durations are therefore stored in game ticks.</p>
 */
public final class SkillRules {

    /** Game ticks per second (see {@code Game.tickGame}). */
    public static final int TICKS_PER_SECOND = 4;

    /** How far above/below the portal's ground level a monster may be. */
    public static final double PORTAL_VERTICAL_TOLERANCE = 3.0;

    private SkillRules() {
    }

    // ------------------------------------------------------------------
    // Cooldowns
    // ------------------------------------------------------------------

    public static int secondsToTicks(int seconds) {
        return Math.max(0, seconds) * TICKS_PER_SECOND;
    }

    /** True when the cooldown has expired. The ready tick itself is ready. */
    public static boolean isReady(int readyAtTick, int currentTick) {
        return currentTick >= readyAtTick;
    }

    /**
     * Whole seconds still shown to the player, rounded up. Returns 0 when the
     * skill is ready.
     */
    public static int remainingSeconds(int readyAtTick, int currentTick) {
        int remainingTicks = readyAtTick - currentTick;
        if (remainingTicks <= 0) return 0;
        return (remainingTicks + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND;
    }

    /** Tick at which a skill used at {@code currentTick} becomes ready again. */
    public static int readyTick(int currentTick, int cooldownSeconds) {
        return currentTick + secondsToTicks(cooldownSeconds);
    }

    // ------------------------------------------------------------------
    // Nuke
    // ------------------------------------------------------------------

    /** Clamps a fraction into [0, 1]; NaN becomes 0. */
    public static double clampFraction(double fraction) {
        if (Double.isNaN(fraction)) return 0.0;
        return Math.max(0.0, Math.min(1.0, fraction));
    }

    /**
     * Nuke damage against a normal monster: a fraction of its maximum health.
     * The result is rounded to the nearest integer, is at least 1 when the
     * fraction is positive, and never exceeds max health.
     */
    public static int nukeDamage(int maxHealth, double maxHealthPercent) {
        if (maxHealth <= 0) return 0;
        double fraction = clampFraction(maxHealthPercent);
        if (fraction <= 0.0) return 0;
        long rounded = Math.round(maxHealth * fraction);
        return (int) Math.max(1L, Math.min(maxHealth, rounded));
    }

    /**
     * Nuke damage for a specific monster type.
     *
     * <p>Death Rider uses {@code deathRiderMaxHealthFraction} as a direct
     * fraction of max health (archive: 0.5 = 50% max health). Ghast uses the
     * normal {@code maxHealthPercent} unless {@code ghastImmune} is true.</p>
     *
     * @return damage to apply, or 0 when the monster is immune
     */
    public static int nukeDamageForMob(int maxHealth,
                                       double maxHealthPercent,
                                       boolean deathRider,
                                       double deathRiderMaxHealthFraction,
                                       boolean ghast,
                                       boolean ghastImmune) {
        if (ghast && ghastImmune) return 0;
        double fraction = deathRider ? deathRiderMaxHealthFraction : maxHealthPercent;
        return nukeDamage(maxHealth, fraction);
    }

    // ------------------------------------------------------------------
    // OverCharge
    // ------------------------------------------------------------------

    /** Multipliers below 1.0 (or non-finite values) are clamped to 1.0. */
    public static double clampOverchargeMultiplier(double multiplier) {
        if (!Double.isFinite(multiplier) || multiplier < 1.0) return 1.0;
        return multiplier;
    }

    /** Damage after OverCharge. Rounded to the nearest integer. */
    public static int overchargeDamage(int baseDamage, double multiplier) {
        double safe = clampOverchargeMultiplier(multiplier);
        if (safe <= 1.0) return baseDamage;
        return (int) Math.round(baseDamage * safe);
    }

    /**
     * Reload (seconds between shots) after OverCharge. Doubling attack speed
     * halves the reload; the Villager reload boost is applied later by
     * {@code Tower.resetCooldown} and therefore stacks multiplicatively.
     */
    public static double overchargeReload(double baseReload, double multiplier) {
        double safe = clampOverchargeMultiplier(multiplier);
        if (safe <= 1.0) return baseReload;
        return baseReload / safe;
    }

    public static int overchargeDurationTicks(int durationSeconds) {
        return secondsToTicks(durationSeconds);
    }

    // ------------------------------------------------------------------
    // Fireball
    // ------------------------------------------------------------------

    /** True when the offset is inside (or exactly on) the sphere of {@code radius}. */
    public static boolean isInRadius(double dx, double dy, double dz, double radius) {
        if (radius < 0.0) return false;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    // ------------------------------------------------------------------
    // Cosmic Anomaly
    // ------------------------------------------------------------------

    /**
     * Half-width of the square portal footprint in blocks. The configured
     * {@code size} is rounded down to an odd block count:
     * {@code 2 * floor(size / 2) + 1} (size 3 -> 3x3 blocks, half-extent 1.5).
     */
    public static double portalHalfExtent(int size) {
        int blocksPerSide = 2 * (Math.max(0, size) / 2) + 1;
        return blocksPerSide / 2.0;
    }

    /**
     * Whether a monster at the given offset from the portal centre is standing
     * inside the portal footprint. The portal is a square on the ground; the
     * vertical tolerance allows for lanes/tower pads at slightly different Y.
     */
    public static boolean isInsidePortal(double dx, double dy, double dz, int size) {
        double half = portalHalfExtent(size);
        return Math.abs(dx) <= half
                && Math.abs(dz) <= half
                && Math.abs(dy) <= PORTAL_VERTICAL_TOLERANCE;
    }

    /** Whether a portal that has already swallowed {@code swallowed} may take another. */
    public static boolean canSwallowMore(int swallowed, int maxSwallow) {
        return swallowed < Math.max(0, maxSwallow);
    }

    /** The swallowed counter after one more monster, capped at {@code maxSwallow}. */
    public static int swallowedAfterOne(int swallowed, int maxSwallow) {
        if (!canSwallowMore(swallowed, maxSwallow)) return swallowed;
        return swallowed + 1;
    }

    public static int portalDurationTicks(int durationSeconds) {
        return secondsToTicks(durationSeconds);
    }

    /** True when the portal's lifetime has elapsed. */
    public static boolean isPortalExpired(int expiresAtTick, int currentTick) {
        return currentTick >= expiresAtTick;
    }
}
