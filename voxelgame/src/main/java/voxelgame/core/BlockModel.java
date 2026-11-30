package voxelgame.core;

import java.util.List;
import voxelgame.physics.AABB;

/** A block's shape as a list of boxes in sixteenths. */
public record BlockModel(List<BlockBox> boxes) {
    public BlockModel {
        boxes = List.copyOf(boxes);
    }

    /** Writes the world-space extent of box {@code b} in cell (cx, cy, cz) into {@code out}. */
    public static AABB worldBox(BlockBox b, int cx, int cy, int cz, AABB out) {
        float minX = Cells.minOf(cx) + b.ox() / 16f;
        float minY = Cells.minOf(cy) + b.oy() / 16f;
        float minZ = Cells.minOf(cz) + b.oz() / 16f;
        return out.set(minX, minY, minZ, minX + b.w() / 16f, minY + b.h() / 16f, minZ + b.d() / 16f);
    }
}
