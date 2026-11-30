package voxelgame.core;

import java.util.List;
import voxelgame.physics.AABB;

/** Gathers the world-space collision boxes of the blocks near a region. */
public final class Collision {
    private Collision() {}

    /**
     * Writes into {@code pool}, from index {@code start}, the world-space collision boxes of every
     * block whose boxes overlap {@code region}, and returns the new count. Boxes already in the
     * pool are reused; new ones are appended only when the pool runs out. Only the cells the
     * region covers are visited, plus one extra layer below so a two-tall block (a door) whose
     * base cell sits under the region is still caught. Air and non-colliding boxes are skipped.
     */
    public static int collect(BlockStore store, AABB region, List<AABB> pool, int start) {
        int count = start;
        int x0 = Cells.cellOf(region.minX), x1 = Cells.cellOf(region.maxX);
        int y0 = Cells.cellOf(region.minY) - 1, y1 = Cells.cellOf(region.maxY);
        int z0 = Cells.cellOf(region.minZ), z1 = Cells.cellOf(region.maxZ);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    int id = store.id(x, y, z);
                    if (id == BlockStore.AIR) continue;
                    List<BlockBox> boxes = Models.collision(id, store.meta(x, y, z));
                    for (int i = 0; i < boxes.size(); i++) {
                        if (count == pool.size()) pool.add(new AABB());
                        AABB box = BlockModel.worldBox(boxes.get(i), x, y, z, pool.get(count));
                        if (box.intersects(region)) count++;
                    }
                }
            }
        }
        return count;
    }
}
