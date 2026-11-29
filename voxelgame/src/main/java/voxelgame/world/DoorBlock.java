package voxelgame.world;

import voxelgame.engine.GameConfig;
import voxelgame.physics.AABB;

/**
 * Two-block-tall door.
 * Meta bits: bit0 = open, bit1 = upper half, bits2-3 = facing (0=N, 1=E, 2=S, 3=W).
 * Both halves are kept in sync on use and removal.
 */
public final class DoorBlock extends Block {
    public static final int OPEN = 1, UPPER = 2;
    private static final float T = 3 / 16f;
    /** Slab against each side, indexed by facing (N, E, S, W). */
    private static final AABB[] SLABS = {
        new AABB(0, 0, 0, 1, 1, T),         // N  (-z side)
        new AABB(1 - T, 0, 0, 1, 1, 1),     // E  (+x side)
        new AABB(0, 0, 1 - T, 1, 1, 1),     // S  (+z side)
        new AABB(0, 0, 0, T, 1, 1),         // W  (-x side)
    };

    public DoorBlock(int id, String name) {
        super(id, name, Props.of("door").partial());
    }

    public static int facing(int meta) { return (meta >> 2) & 3; }
    public static boolean isOpen(int meta) { return (meta & OPEN) != 0; }
    public static boolean isUpper(int meta) { return (meta & UPPER) != 0; }

    @Override
    public AABB getBounds(int meta) {
        int closedSide = (facing(meta) + 2) & 3; // the side nearest the player who placed it
        return SLABS[isOpen(meta) ? (closedSide + 1) & 3 : closedSide];
    }

    @Override
    public int getPlacementMeta(Direction face, float yaw) {
        double rad = Math.toRadians(yaw);
        double fx = Math.cos(rad), fz = Math.sin(rad);
        int facing = Math.abs(fx) > Math.abs(fz) ? (fx > 0 ? 1 : 3) : (fz > 0 ? 2 : 0);
        return facing << 2;
    }

    @Override
    public boolean canPlace(World world, int x, int y, int z, int meta, AABB blocker) {
        if (y + 1 > GameConfig.WORLD_MAX_Y) return false;
        if (!world.getBlock(x, y + 1, z).isAir()) return false; // needs room for the top half
        AABB shape = getCollisionBounds(meta);
        return !overlaps(shape, x, y, z, blocker) && !overlaps(shape, x, y + 1, z, blocker);
    }

    @Override
    public void onPlaced(World world, int x, int y, int z, int meta) {
        world.setBlock(x, y + 1, z, id, (meta & ~OPEN) | UPPER);
    }

    @Override
    public boolean onUse(World world, int x, int y, int z, int meta) {
        int newMeta = meta ^ OPEN;
        world.setBlock(x, y, z, id, newMeta);
        int oy = isUpper(meta) ? y - 1 : y + 1;
        if (world.getBlockId(x, oy, z) == id) {
            int otherMeta = world.getMeta(x, oy, z);
            world.setBlock(x, oy, z, id, (otherMeta & ~OPEN) | (newMeta & OPEN));
        }
        return true;
    }

    @Override
    public void onBroken(World world, int x, int y, int z, int meta) {
        int oy = isUpper(meta) ? y - 1 : y + 1;
        if (world.getBlockId(x, oy, z) == id) world.setBlock(x, oy, z, Blocks.AIR_ID, 0);
    }
}
