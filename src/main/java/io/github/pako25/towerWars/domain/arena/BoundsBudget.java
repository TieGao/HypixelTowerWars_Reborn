package io.github.pako25.towerWars.domain.arena;

/** Pure frame-budget rules for diagnostic world scans. */
public final class BoundsBudget {

    public static final long MAX_CELLS = 250_000L;
    public static final int MAX_CHUNKS_PER_LOAD = 256;

    private BoundsBudget() {
    }

    public static long cellCount(int minX, int maxX, int minZ, int maxZ) {
        if (maxX < minX || maxZ < minZ) return 0L;
        return (long) (maxX - minX + 1L) * (maxZ - minZ + 1L);
    }

    public static boolean withinAreaBudget(int minX, int maxX, int minZ, int maxZ) {
        return cellCount(minX, maxX, minZ, maxZ) <= MAX_CELLS;
    }

    public static int chunkCount(int minChunkX, int maxChunkX, int minChunkZ, int maxChunkZ) {
        if (maxChunkX < minChunkX || maxChunkZ < minChunkZ) return 0;
        return (maxChunkX - minChunkX + 1) * (maxChunkZ - minChunkZ + 1);
    }

    public static boolean withinChunkBudget(int minChunkX, int maxChunkX, int minChunkZ, int maxChunkZ) {
        return chunkCount(minChunkX, maxChunkX, minChunkZ, maxChunkZ) <= MAX_CHUNKS_PER_LOAD;
    }
}
