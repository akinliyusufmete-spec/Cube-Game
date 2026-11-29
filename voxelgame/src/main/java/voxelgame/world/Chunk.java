package voxelgame.world;

import java.util.Arrays;

/**
 * 16x16x16 block storage. Replaces the old flat {@code List<Vector4f>} of every block in the
 * world, which made every lookup, collision test and light query O(world size).
 */
public final class Chunk {
    public static final int SIZE = 16, SHIFT = 4, MASK = 15, VOLUME = SIZE * SIZE * SIZE;

    public final int cx, cy, cz;
    private final byte[] ids = new byte[VOLUME];
    private final byte[] meta = new byte[VOLUME];
    private int nonAir;
    /** Local indices of light-emitting blocks, so lighting never scans the whole chunk. */
    private int[] lights = new int[4];
    private int lightCount;
    /** Mesh needs rebuilding. */
    public boolean dirty = true;

    public Chunk(int cx, int cy, int cz) { this.cx = cx; this.cy = cy; this.cz = cz; }

    public static int index(int lx, int ly, int lz) { return (ly * SIZE + lz) * SIZE + lx; }

    public int getId(int lx, int ly, int lz) { return ids[index(lx, ly, lz)] & 0xFF; }
    public int getMeta(int lx, int ly, int lz) { return meta[index(lx, ly, lz)] & 0xFF; }

    /** Returns the previous id. */
    public int set(int lx, int ly, int lz, int id, int m) {
        int i = index(lx, ly, lz);
        int old = ids[i] & 0xFF;
        if (old == Blocks.AIR_ID && id != Blocks.AIR_ID) nonAir++;
        else if (old != Blocks.AIR_ID && id == Blocks.AIR_ID) nonAir--;
        if (Blocks.get(old).lightRadius > 0) removeLight(i);
        ids[i] = (byte) id;
        meta[i] = (byte) m;
        if (Blocks.get(id).lightRadius > 0) addLight(i);
        dirty = true;
        return old;
    }

    private void addLight(int i) {
        if (lightCount == lights.length) lights = Arrays.copyOf(lights, lightCount * 2);
        lights[lightCount++] = i;
    }

    private void removeLight(int i) {
        for (int k = 0; k < lightCount; k++) {
            if (lights[k] == i) { lights[k] = lights[--lightCount]; return; }
        }
    }

    public boolean isEmpty() { return nonAir == 0; }
    public int lightCount() { return lightCount; }
    /** Local index of the k-th light source. Decode with {@link #lx}, {@link #ly}, {@link #lz}. */
    public int lightIndex(int k) { return lights[k]; }
    public int lightBlockId(int k) { return ids[lights[k]] & 0xFF; }

    public static int lx(int index) { return index & MASK; }
    public static int lz(int index) { return (index >> SHIFT) & MASK; }
    public static int ly(int index) { return index >> (2 * SHIFT); }
}
