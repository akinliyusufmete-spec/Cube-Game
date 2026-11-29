package voxelgame.world;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import voxelgame.engine.GameConfig;
import voxelgame.physics.AABB;

/** Chunked voxel world. All coordinates are world block coordinates. */
public final class World {
    private final Map<Long, Chunk> chunks = new HashMap<>();
    private final List<WorldListener> listeners = new ArrayList<>();
    private final int maxLight = Math.max(1, Blocks.maxLightRadius());

    public static long key(int cx, int cy, int cz) {
        return ((long) (cx & 0x1FFFFF) << 42) | ((long) (cy & 0x1FFFFF) << 21) | (cz & 0x1FFFFF);
    }

    public void addListener(WorldListener l) { listeners.add(l); }

    public Chunk getChunk(int cx, int cy, int cz) { return chunks.get(key(cx, cy, cz)); }
    public Collection<Chunk> chunks() { return chunks.values(); }

    private Chunk getOrCreate(int cx, int cy, int cz) {
        return chunks.computeIfAbsent(key(cx, cy, cz), k -> new Chunk(cx, cy, cz));
    }

    public int getBlockId(int x, int y, int z) {
        Chunk c = getChunk(x >> Chunk.SHIFT, y >> Chunk.SHIFT, z >> Chunk.SHIFT);
        return c == null ? Blocks.AIR_ID : c.getId(x & Chunk.MASK, y & Chunk.MASK, z & Chunk.MASK);
    }

    public int getMeta(int x, int y, int z) {
        Chunk c = getChunk(x >> Chunk.SHIFT, y >> Chunk.SHIFT, z >> Chunk.SHIFT);
        return c == null ? 0 : c.getMeta(x & Chunk.MASK, y & Chunk.MASK, z & Chunk.MASK);
    }

    public Block getBlock(int x, int y, int z) { return Blocks.get(getBlockId(x, y, z)); }

    /** Returns false if out of the vertical world range or nothing changed. */
    public boolean setBlock(int x, int y, int z, int id, int meta) {
        if (y < GameConfig.WORLD_MIN_Y || y > GameConfig.WORLD_MAX_Y) return false;
        int cx = x >> Chunk.SHIFT, cy = y >> Chunk.SHIFT, cz = z >> Chunk.SHIFT;
        Chunk c = id == Blocks.AIR_ID ? getChunk(cx, cy, cz) : getOrCreate(cx, cy, cz);
        if (c == null) return false;
        int lx = x & Chunk.MASK, ly = y & Chunk.MASK, lz = z & Chunk.MASK;
        int oldId = c.getId(lx, ly, lz);
        if (oldId == id && c.getMeta(lx, ly, lz) == meta) return false;
        c.set(lx, ly, lz, id, meta);
        Block oldB = Blocks.get(oldId), newB = Blocks.get(id);
        for (WorldListener l : listeners) l.onBlockChanged(x, y, z, oldB, newB);
        return true;
    }

    /**
     * Brightness in [AMBIENT, 1] at a block position. Only chunks within the largest light radius
     * are visited, and each chunk keeps its own light list (old code looped over every block).
     */
    public float getLight(float x, float y, float z) {
        float best = 0;
        int r = maxLight;
        int minCx = ((int) Math.floor(x) - r) >> Chunk.SHIFT, maxCx = ((int) Math.floor(x) + r) >> Chunk.SHIFT;
        int minCy = ((int) Math.floor(y) - r) >> Chunk.SHIFT, maxCy = ((int) Math.floor(y) + r) >> Chunk.SHIFT;
        int minCz = ((int) Math.floor(z) - r) >> Chunk.SHIFT, maxCz = ((int) Math.floor(z) + r) >> Chunk.SHIFT;
        for (int cx = minCx; cx <= maxCx; cx++)
            for (int cy = minCy; cy <= maxCy; cy++)
                for (int cz = minCz; cz <= maxCz; cz++) {
                    Chunk c = getChunk(cx, cy, cz);
                    if (c == null) continue;
                    for (int k = 0; k < c.lightCount(); k++) {
                        int i = c.lightIndex(k);
                        float R = Blocks.get(c.lightBlockId(k)).lightRadius;
                        float dx = (cx << Chunk.SHIFT) + Chunk.lx(i) + 0.5f - x;
                        float dy = (cy << Chunk.SHIFT) + Chunk.ly(i) + 0.5f - y;
                        float dz = (cz << Chunk.SHIFT) + Chunk.lz(i) + 0.5f - z;
                        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                        float v = (R - d) / (R * 0.5f);
                        if (v > best) best = Math.min(v, 1f);
                    }
                }
        float a = GameConfig.AMBIENT_LIGHT;
        return a + (1 - a) * best;
    }

    /**
     * Fills {@code out} with world-space collision boxes intersecting {@code region},
     * using boxes from {@code pool}. Returns the number written.
     */
    public int collectCollisionBoxes(AABB region, List<AABB> pool, int start) {
        int n = start;
        int x0 = (int) Math.floor(region.minX), x1 = (int) Math.floor(region.maxX);
        int y0 = (int) Math.floor(region.minY) - 1, y1 = (int) Math.floor(region.maxY); // -1: tall blocks below
        int z0 = (int) Math.floor(region.minZ), z1 = (int) Math.floor(region.maxZ);
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) {
                    int id = getBlockId(x, y, z);
                    if (id == Blocks.AIR_ID) continue;
                    AABB local = Blocks.get(id).getCollisionBounds(getMeta(x, y, z));
                    if (local == null) continue;
                    if (n == pool.size()) pool.add(new AABB());
                    AABB b = pool.get(n).setOffset(local, x, y, z);
                    if (b.intersects(region)) n++;
                }
        return n;
    }
}
