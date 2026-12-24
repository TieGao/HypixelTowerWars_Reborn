package io.github.pako25.towerWars.GameManagment;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.Rotatable;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Small, self-contained preparation lobby built high above each arena world.
 *
 * <p>Reproduction-only addition: no archived source describes how the original
 * server selected teams, so the replica uses the requested wool interaction.
 * Six colour-coded wool pillars are placed on a protected platform; a queued
 * player right-clicks one during the preparation phase to join that lane.</p>
 *
 * <p>The platform is placed at a deterministic position per arena, so it can
 * be rebuilt idempotently after a restart. Building checks that the whole
 * volume is air first, so valid arena structures are never overwritten.</p>
 */
public final class GamePreparationLobby {

    private static final int HALF_WIDTH = 12;
    private static final int BACK_Z = -3;
    private static final int FRONT_Z = 6;
    private static final int MARKER_Z = 4;
    private static final int CEILING_HEIGHT = 4;
    private static final int[] MARKER_X_OFFSETS = {-10, -6, -2, 2, 6, 10};
    private static final String[] SIGN_NAMES = {
            "§cRED / 红队",
            "§9BLUE / 蓝队",
            "§aGREEN / 绿队",
            "§eYELLOW / 黄队",
            "§6GOLD / 金队",
            "§bAQUA / 青队"
    };

    private final JavaPlugin plugin;
    private final World world;
    private final String arenaName;
    private final int centerX;
    private final int centerZ;
    private final int baseY;
    /** Exact blocks placed by this lobby, so teardown never erases map structures. */
    private final java.util.List<Block> placedBlocks = new java.util.ArrayList<>();

    public GamePreparationLobby(JavaPlugin plugin, World world, String arenaName, int arenaIndex) {
        this.plugin = plugin;
        this.world = world;
        this.arenaName = arenaName;
        // Each arena gets its own spot, so two arenas sharing a world cannot
        // teleport their players into the same lobby.
        this.centerX = world.getSpawnLocation().getBlockX() + Math.max(0, arenaIndex) * 64;
        this.centerZ = world.getSpawnLocation().getBlockZ();
        this.baseY = findBaseY(world, centerX, centerZ,
                Math.min(240, world.getMaxHeight() - 24));
    }

    private static int findBaseY(World world, int centerX, int centerZ, int preferredY) {
        int lowest = world.getMinHeight() + 12;
        for (int y = preferredY; y >= lowest; y--) {
            if (hasOurMarkers(world, centerX, centerZ, y) || isClearVolume(world, centerX, centerZ, y)) {
                return y;
            }
        }
        throw new IllegalStateException("No clear air volume for a preparation lobby in world '"
                + world.getName() + "'");
    }

    private static boolean isClearVolume(World world, int centerX, int centerZ, int y) {
        return isClearSlice(world, centerX, centerZ, y)
                && isClearSlice(world, centerX, centerZ, y + 1)
                && isClearSlice(world, centerX, centerZ, y + 2)
                && isClearSlice(world, centerX, centerZ, y + 3)
                && isClearSlice(world, centerX, centerZ, y + CEILING_HEIGHT);
    }

    private static boolean isClearSlice(World world, int centerX, int centerZ, int y) {
        for (int x = -HALF_WIDTH - 1; x <= HALF_WIDTH + 1; x++) {
            for (int z = BACK_Z - 1; z <= FRONT_Z + 1; z++) {
                if (!world.getBlockAt(centerX + x, y, centerZ + z).getType().isAir()) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean hasOurMarkers(World world, int centerX, int centerZ, int y) {
        for (int lane = 0; lane < MARKER_X_OFFSETS.length; lane++) {
            int x = centerX + MARKER_X_OFFSETS[lane];
            Material expected = woolForLane(lane);
            if (world.getBlockAt(x, y + 1, centerZ + MARKER_Z).getType() != expected
                    || world.getBlockAt(x, y + 2, centerZ + MARKER_Z).getType() != expected) {
                return false;
            }
        }
        return true;
    }

    public void ensureBuilt() {
        for (int x = centerX - HALF_WIDTH; x <= centerX + HALF_WIDTH; x++) {
            for (int z = centerZ + BACK_Z; z <= centerZ + FRONT_Z; z++) {
                place(world.getBlockAt(x, baseY, z), Material.SMOOTH_QUARTZ);
            }
        }
        // Seal the platform with invisible walls and a ceiling so an adventure
        // player cannot accidentally walk or fly out while waiting.
        for (int x = centerX - HALF_WIDTH - 1; x <= centerX + HALF_WIDTH + 1; x++) {
            for (int dz : new int[]{BACK_Z - 1, FRONT_Z + 1}) {
                sealColumn(x, centerZ + dz);
            }
        }
        for (int z = centerZ + BACK_Z; z <= centerZ + FRONT_Z; z++) {
            sealColumn(centerX - HALF_WIDTH - 1, z);
            sealColumn(centerX + HALF_WIDTH + 1, z);
        }
        for (int x = centerX - HALF_WIDTH - 1; x <= centerX + HALF_WIDTH + 1; x++) {
            for (int z = centerZ + BACK_Z - 1; z <= centerZ + FRONT_Z + 1; z++) {
                place(world.getBlockAt(x, baseY + CEILING_HEIGHT, z), Material.BARRIER);
            }
        }

        for (int lane = 0; lane < Math.min(MARKER_X_OFFSETS.length, 6); lane++) {
            int x = centerX + MARKER_X_OFFSETS[lane];
            Material wool = woolForLane(lane);
            place(world.getBlockAt(x, baseY + 1, centerZ + MARKER_Z), wool);
            place(world.getBlockAt(x, baseY + 2, centerZ + MARKER_Z), wool);

            Block signBlock = world.getBlockAt(x, baseY + 3, centerZ + MARKER_Z);
            place(signBlock, Material.OAK_SIGN);
            // Players spawn at z=0 facing south (+Z); the sign stands at z=4,
            // so its front must face north (-Z) to be readable from the spawn.
            if (signBlock.getBlockData() instanceof Rotatable rotatable) {
                rotatable.setRotation(BlockFace.NORTH);
                signBlock.setBlockData(rotatable, false);
            }
            if (signBlock.getState() instanceof Sign sign) {
                sign.setLine(0, SIGN_NAMES[lane]);
                sign.setLine(1, "RIGHT CLICK");
                sign.setLine(2, "右键羊毛选择队伍");
                sign.setLine(3, "J O I N");
                sign.update(true, false);
            }
        }
        plugin.getLogger().info("Preparation lobby for '" + arenaName + "' is ready at "
                + centerX + "," + (baseY + 1) + "," + centerZ + " in " + world.getName() + ".");
    }

    private void sealColumn(int x, int z) {
        for (int dy = 1; dy <= CEILING_HEIGHT; dy++) {
            place(world.getBlockAt(x, baseY + dy, z), Material.BARRIER);
        }
    }

    private void place(Block block, Material material) {
        block.setType(material, false);
        placedBlocks.add(block);
    }

    /** Removes exactly the blocks this lobby built, restoring the arena world. */
    public void teardown() {
        for (Block block : placedBlocks) {
            try {
                if (block.getType() != Material.AIR) block.setType(Material.AIR, false);
            } catch (RuntimeException ignored) {
                // Best-effort cleanup of a single block.
            }
        }
        placedBlocks.clear();
    }

    public Location getSpawnLocation() {
        return new Location(world, centerX + 0.5, baseY + 1.0, centerZ + 0.5, 0.0F, 0.0F);
    }

    /** @return zero-based team/lane index, or -1 when the block is not a selector */
    public int teamAt(Block block) {
        if (block == null || !world.equals(block.getWorld())) return -1;
        if (block.getZ() != centerZ + MARKER_Z) return -1;
        if (block.getY() != baseY + 1 && block.getY() != baseY + 2) return -1;
        for (int lane = 0; lane < MARKER_X_OFFSETS.length; lane++) {
            if (block.getX() == centerX + MARKER_X_OFFSETS[lane]) return lane;
        }
        return -1;
    }

    public static Material woolForLane(int lane) {
        return switch (lane) {
            case 0 -> Material.RED_WOOL;
            case 1 -> Material.BLUE_WOOL;
            case 2 -> Material.LIME_WOOL;
            case 3 -> Material.YELLOW_WOOL;
            case 4 -> Material.ORANGE_WOOL;
            case 5 -> Material.LIGHT_BLUE_WOOL;
            default -> Material.WHITE_WOOL;
        };
    }
}
