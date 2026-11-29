package voxelgame.world;

import voxelgame.physics.AABB;

/**
 * Amanatides-Woo voxel traversal + slab test against each block's real shape.
 * Replaces the old fixed-step ray march, which skipped block corners and picked
 * the wrong face, and couldn't select torches or doors by their actual shape.
 */
public final class Raycast {
    private Raycast() {}

    public static RaycastResult cast(World w, float ox, float oy, float oz, float dx, float dy, float dz, float maxDist) {
        return cast(w, ox, oy, oz, dx, dy, dz, maxDist, false);
    }

    /** @param solidOnly test collision shapes instead of selection shapes (camera clipping). */
    public static RaycastResult cast(World w, float ox, float oy, float oz, float dx, float dy, float dz,
                                     float maxDist, boolean solidOnly) {
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) return null;
        dx /= len; dy /= len; dz /= len;

        int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz);
        int sx = dx > 0 ? 1 : dx < 0 ? -1 : 0;
        int sy = dy > 0 ? 1 : dy < 0 ? -1 : 0;
        int sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        float tdx = sx == 0 ? Float.POSITIVE_INFINITY : Math.abs(1f / dx);
        float tdy = sy == 0 ? Float.POSITIVE_INFINITY : Math.abs(1f / dy);
        float tdz = sz == 0 ? Float.POSITIVE_INFINITY : Math.abs(1f / dz);
        float tmx = sx == 0 ? Float.POSITIVE_INFINITY : (sx > 0 ? (x + 1 - ox) : (ox - x)) * tdx;
        float tmy = sy == 0 ? Float.POSITIVE_INFINITY : (sy > 0 ? (y + 1 - oy) : (oy - y)) * tdy;
        float tmz = sz == 0 ? Float.POSITIVE_INFINITY : (sz > 0 ? (z + 1 - oz) : (oz - z)) * tdz;

        float t = 0;
        while (t <= maxDist) {
            int id = w.getBlockId(x, y, z);
            if (id != Blocks.AIR_ID) {
                Block b = Blocks.get(id);
                int meta = w.getMeta(x, y, z);
                AABB box = solidOnly ? b.getCollisionBounds(meta) : b.getSelectionBounds(meta);
                if (box != null) {
                    RaycastResult r = slab(box, x, y, z, ox, oy, oz, dx, dy, dz, maxDist);
                    if (r != null) return r;
                }
            }
            if (tmx < tmy && tmx < tmz) { x += sx; t = tmx; tmx += tdx; }
            else if (tmy < tmz) { y += sy; t = tmy; tmy += tdy; }
            else { z += sz; t = tmz; tmz += tdz; }
        }
        return null;
    }

    private static RaycastResult slab(AABB b, int bx, int by, int bz, float ox, float oy, float oz,
                                      float dx, float dy, float dz, float maxDist) {
        float tmin = Float.NEGATIVE_INFINITY, tmax = Float.POSITIVE_INFINITY;
        Direction face = null;
        float[] o = {ox, oy, oz}, d = {dx, dy, dz};
        float[] mn = {b.minX + bx, b.minY + by, b.minZ + bz}, mx = {b.maxX + bx, b.maxY + by, b.maxZ + bz};
        Direction[][] faces = {{Direction.WEST, Direction.EAST}, {Direction.DOWN, Direction.UP}, {Direction.NORTH, Direction.SOUTH}};
        for (int a = 0; a < 3; a++) {
            if (Math.abs(d[a]) < 1e-9f) {
                if (o[a] < mn[a] || o[a] > mx[a]) return null;
                continue;
            }
            float t1 = (mn[a] - o[a]) / d[a], t2 = (mx[a] - o[a]) / d[a];
            Direction f = d[a] > 0 ? faces[a][0] : faces[a][1]; // entering face
            if (t1 > t2) { float tmp = t1; t1 = t2; t2 = tmp; }
            if (t1 > tmin) { tmin = t1; face = f; }
            if (t2 < tmax) tmax = t2;
            if (tmin > tmax) return null;
        }
        if (tmax < 0 || tmin > maxDist) return null;
        if (tmin < 0) return new RaycastResult(bx, by, bz, null, 0); // origin inside
        return new RaycastResult(bx, by, bz, face, tmin);
    }
}
