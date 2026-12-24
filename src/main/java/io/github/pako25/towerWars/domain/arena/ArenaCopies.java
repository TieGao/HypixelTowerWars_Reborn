package io.github.pako25.towerWars.domain.arena;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/** Package-private deep-copy helpers for arena geometry lists. */
final class ArenaCopies {

    private ArenaCopies() {
    }

    static <T> List<T> immutableCopy(List<T> source, Function<T, T> elementCopy) {
        if (source == null) return null;
        List<T> copy = new ArrayList<>(source.size());
        for (T item : source) {
            copy.add(item == null ? null : elementCopy.apply(item));
        }
        return Collections.unmodifiableList(copy);
    }

    static <T> List<T> mutableCopy(List<T> source, Function<T, T> elementCopy) {
        if (source == null) return null;
        List<T> copy = new ArrayList<>(source.size());
        for (T item : source) {
            copy.add(item == null ? null : elementCopy.apply(item));
        }
        return copy;
    }

    /** List of points (e.g. trackSpawns or one 4-corner rectangle). */
    static List<Vec3i> points(List<Vec3i> source) {
        return immutableCopy(source, v -> v); // Vec3i is an immutable record
    }

    /** List of rectangles (e.g. trackBoundsPerLane). */
    static List<List<Vec3i>> rects(List<List<Vec3i>> source) {
        return immutableCopy(source, ArenaCopies::points);
    }

    /** List of paths (shared {@code paths}, or one lane's entry in {@code pathsPerLane}). */
    static List<List<Vec3i>> pathLists(List<List<Vec3i>> source) {
        return immutableCopy(source, ArenaCopies::points);
    }

    /** List of lane path lists ({@code pathsPerLane}). */
    static List<List<List<Vec3i>>> lanePathLists(List<List<List<Vec3i>>> source) {
        return immutableCopy(source, ArenaCopies::pathLists);
    }

    static List<Vec3i> mutablePoints(List<Vec3i> source) {
        return mutableCopy(source, v -> v);
    }

    static List<List<Vec3i>> mutableRects(List<List<Vec3i>> source) {
        return mutableCopy(source, ArenaCopies::mutablePoints);
    }

    static List<List<Vec3i>> mutablePathLists(List<List<Vec3i>> source) {
        return mutableCopy(source, ArenaCopies::mutablePoints);
    }

    static List<List<List<Vec3i>>> mutableLanePathLists(List<List<List<Vec3i>>> source) {
        return mutableCopy(source, ArenaCopies::mutablePathLists);
    }
}
