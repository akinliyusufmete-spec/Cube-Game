package voxelgame.core;

import java.util.List;
import voxelgame.physics.AABB;

/**
 * Exact picking ray. Amanatides-Woo walks the cells the ray crosses in order; inside each
 * occupied cell the ray is slab-tested against the block's selection boxes, so thin shapes
 * (torches, door panels) are hit only where they really are. Cells are centred on integers
 * and span +/-0.5, matching {@link Cells}.
 */
public final class Ray {
    private Ray() {}

    /** Mutable result of one slab test, shared by every test in a cast. */
    private static final class Probe {
        float t;
        Face face;
    }

    /**
     * Casts a ray from (ox, oy, oz) along (dx, dy, dz) and returns the nearest selection-box hit
     * within {@code maxDist}, or null if there is none. The direction need not be normalised;
     * distances are in world units. A ray that begins inside a solid block's shape reports face
     * null, distance 0. A ray that begins inside a non-solid shape (a passable torch the eye is
     * pressed into) ignores that shape and goes on to whatever lies beyond it.
     */
    public static RayHit cast(BlockStore store, float ox, float oy, float oz,
                              float dx, float dy, float dz, float maxDist) {
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(len >= 1e-6f)) return null;
        dx /= len; dy /= len; dz /= len;

        int x = Cells.cellOf(ox), y = Cells.cellOf(oy), z = Cells.cellOf(oz);
        int sx = dx > 0 ? 1 : dx < 0 ? -1 : 0;
        int sy = dy > 0 ? 1 : dy < 0 ? -1 : 0;
        int sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        float tdx = sx == 0 ? Float.POSITIVE_INFINITY : Math.abs(1f / dx);
        float tdy = sy == 0 ? Float.POSITIVE_INFINITY : Math.abs(1f / dy);
        float tdz = sz == 0 ? Float.POSITIVE_INFINITY : Math.abs(1f / dz);
        // Distance along the ray to the first cell boundary crossed on each axis.
        float tmx = sx == 0 ? Float.POSITIVE_INFINITY : (sx > 0 ? Cells.minOf(x) + 1f - ox : ox - Cells.minOf(x)) * tdx;
        float tmy = sy == 0 ? Float.POSITIVE_INFINITY : (sy > 0 ? Cells.minOf(y) + 1f - oy : oy - Cells.minOf(y)) * tdy;
        float tmz = sz == 0 ? Float.POSITIVE_INFINITY : (sz > 0 ? Cells.minOf(z) + 1f - oz : oz - Cells.minOf(z)) * tdz;

        AABB box = new AABB();
        Probe probe = new Probe();
        float t = 0;
        while (t <= maxDist) {
            int id = store.id(x, y, z);
            if (id != BlockStore.AIR) {
                List<BlockBox> boxes = Models.selection(id, store.meta(x, y, z));
                boolean skipInside = !BlockData.get(id).isSolid;  // id is not AIR here
                float bestT = Float.POSITIVE_INFINITY;
                Face bestFace = null;
                boolean hit = false;
                for (int i = 0, n = boxes.size(); i < n; i++) {
                    BlockModel.worldBox(boxes.get(i), x, y, z, box);
                    if (slab(box, ox, oy, oz, dx, dy, dz, maxDist, skipInside, probe) && probe.t < bestT) {
                        bestT = probe.t;
                        bestFace = probe.face;
                        hit = true;
                    }
                }
                if (hit) return new RayHit(x, y, z, bestFace, bestT);
            }
            if (tmx < tmy && tmx < tmz) { x += sx; t = tmx; tmx += tdx; }
            else if (tmy < tmz) { y += sy; t = tmy; tmy += tdy; }
            else { z += sz; t = tmz; tmz += tdz; }
        }
        return null;
    }

    /**
     * Slab test of the unit-direction ray against {@code b}. On a hit within {@code maxDist}
     * fills {@code out} with the entry distance and face (face null and distance 0 when the
     * origin is inside the box) and returns true. With {@code skipInside} a box the origin is
     * inside counts as a miss.
     */
    private static boolean slab(AABB b, float ox, float oy, float oz, float dx, float dy, float dz,
                                float maxDist, boolean skipInside, Probe out) {
        float tmin = Float.NEGATIVE_INFINITY, tmax = Float.POSITIVE_INFINITY;
        Face face = null;
        for (int a = 0; a < 3; a++) {
            float o, d, mn, mx;
            Face entering;
            if (a == 0) { o = ox; d = dx; mn = b.minX; mx = b.maxX; entering = Face.WEST; }
            else if (a == 1) { o = oy; d = dy; mn = b.minY; mx = b.maxY; entering = Face.DOWN; }
            else { o = oz; d = dz; mn = b.minZ; mx = b.maxZ; entering = Face.NORTH; }
            if (Math.abs(d) < 1e-9f) {
                if (o < mn || o > mx) return false;
                continue;
            }
            float t1 = (mn - o) / d, t2 = (mx - o) / d;
            // Moving in +axis the ray enters through the min face (outward normal -axis); else the max face.
            if (d < 0) { float tmp = t1; t1 = t2; t2 = tmp; entering = entering.opposite(); }
            if (t1 > tmin) { tmin = t1; face = entering; }
            if (t2 < tmax) tmax = t2;
            if (tmin > tmax) return false;
        }
        if (tmax < 0 || tmin > maxDist) return false;
        if (tmin < 0) {
            if (skipInside) return false;
            out.t = 0;
            out.face = null;
        } else {
            out.t = tmin;
            out.face = face;
        }
        return true;
    }
}
