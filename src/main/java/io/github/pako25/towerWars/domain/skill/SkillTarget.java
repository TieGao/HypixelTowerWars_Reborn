package io.github.pako25.towerWars.domain.skill;

/**
 * Pure snapshot of one potential skill target (normally a lane monster or tower).
 *
 * @param id         stable target id used by {@code DamageDealer} / {@code StatusEffectApplier}
 * @param kind       target kind, e.g. {@code mob} or {@code tower}
 * @param x          world X
 * @param y          world Y
 * @param z          world Z
 * @param maxHealth  maximum health (0 for non-living targets)
 * @param boss       whether the target has boss immunity where applicable
 * @param subtype    optional subtype (e.g. {@code GHAST}, {@code DEATH_RIDER})
 */
public record SkillTarget(String id, String kind, double x, double y, double z,
                          int maxHealth, boolean boss, String subtype) {

    public SkillTarget(String id, String kind, double x, double y, double z,
                       int maxHealth, boolean boss) {
        this(id, kind, x, y, z, maxHealth, boss, "");
    }

    public double distanceTo(double ox, double oy, double oz) {
        double dx = x - ox;
        double dy = y - oy;
        double dz = z - oz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
