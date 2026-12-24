package io.github.pako25.towerWars.domain.arena;

import java.util.List;

/**
 * Immutable integer block coordinate used by arena configurations.
 *
 * <p>Intentionally free of Bukkit types: arena geometry is pure integer work and
 * must stay testable outside paperweight's remapped server runtime.</p>
 *
 * @param x block X
 * @param y block Y
 * @param z block Z
 */
public record Vec3i(int x, int y, int z) {

    /** Returns the {@code [x, y, z]} form used in arena YAML files. */
    public List<Integer> toYamlList() {
        return List.of(x, y, z);
    }

    /** Returns a new coordinate offset by {@code other}. */
    public Vec3i add(Vec3i other) {
        if (other == null) throw new IllegalArgumentException("other must not be null");
        return new Vec3i(x + other.x, y + other.y, z + other.z);
    }

    /** Returns a new coordinate offset by {@code dx, dy, dz}. */
    public Vec3i add(int dx, int dy, int dz) {
        return new Vec3i(x + dx, y + dy, z + dz);
    }
}
