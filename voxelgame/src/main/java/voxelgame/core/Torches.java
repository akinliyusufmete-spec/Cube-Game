package voxelgame.core;

import java.util.List;

/**
 * Torch placement and support rules. A torch hangs on exactly one block: a floor torch on the
 * block below it, a wall torch on the block behind it (opposite the direction its meta names).
 * Only opaque full blocks can hold a torch, and breaking a block takes its torches with it.
 */
public final class Torches {
    private Torches() {}

    /**
     * The torch meta for a click on {@code clickedFace} of the support block: {@code TORCH_FLOOR}
     * for the top face, the matching wall meta for a side face, and -1 for the bottom face
     * (there are no ceiling torches).
     */
    public static int metaFor(Face clickedFace) {
        if (clickedFace == null) return -1;
        switch (clickedFace) {
            case UP:    return Models.TORCH_FLOOR;
            case EAST:  return Models.TORCH_WALL_EAST;
            case WEST:  return Models.TORCH_WALL_WEST;
            case SOUTH: return Models.TORCH_WALL_SOUTH;
            case NORTH: return Models.TORCH_WALL_NORTH;
            default:    return -1;
        }
    }

    /**
     * True only when the cell holds an opaque full block (solid and not transparent): ids 0-5
     * today. Air is tested first because {@link BlockData#get} falls back to Grass for it.
     */
    public static boolean canAttach(BlockStore store, int sx, int sy, int sz) {
        int id = store.id(sx, sy, sz);
        if (id == BlockStore.AIR) return false;
        BlockData.Block b = BlockData.get(id);
        return b.isSolid && !b.isTransparent;
    }

    /** Writes into {@code out3} the cell that a torch of {@code meta} at (cx, cy, cz) hangs on. */
    public static void supportCell(int cx, int cy, int cz, int meta, int[] out3) {
        int x = cx, y = cy, z = cz;
        switch (meta) {
            case Models.TORCH_WALL_EAST:  x -= 1; break;
            case Models.TORCH_WALL_WEST:  x += 1; break;
            case Models.TORCH_WALL_SOUTH: z -= 1; break;
            case Models.TORCH_WALL_NORTH: z += 1; break;
            default:                      y -= 1; break; // floor torch
        }
        out3[0] = x;
        out3[1] = y;
        out3[2] = z;
    }

    /**
     * Appends to {@code out} every torch cell supported by the block at (cx, cy, cz). Only the
     * five neighbours that could hang on it (above and the four sides) are inspected, and a torch
     * is reported only when its own support cell is exactly (cx, cy, cz). Does not modify the store.
     */
    public static void collectDependents(BlockStore store, int cx, int cy, int cz, List<Cell> out) {
        int[] sup = new int[3];
        for (Face f : Face.VALUES) {
            if (f == Face.DOWN) continue; // a torch below would need a ceiling mount
            int tx = cx + f.dx, ty = cy + f.dy, tz = cz + f.dz;
            if (store.id(tx, ty, tz) != Models.TORCH_ID) continue;
            supportCell(tx, ty, tz, store.meta(tx, ty, tz), sup);
            if (sup[0] == cx && sup[1] == cy && sup[2] == cz) out.add(new Cell(tx, ty, tz));
        }
    }
}
