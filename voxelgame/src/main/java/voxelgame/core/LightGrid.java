package voxelgame.core;

import java.util.Arrays;

/**
 * Flood-filled torch light over a dense grid that covers the {@link BlockStore}'s bounds.
 *
 * <p>A light source emits level 9 in its own cell; each 6-neighbour step costs 1, so the
 * level at a cell is {@code max(0, 9 - steps)} for the nearest source and light reaches 8
 * cells and is gone at 9. Light does not enter cells that {@link #blocksLight block it}
 * (opaque full blocks) and overlapping sources take the maximum, never the sum. Air is any
 * cell absent from the store: it never blocks light.
 *
 * <p>The grid origin is the store's minimum bound minus a {@value #MARGIN}-cell margin and
 * its size is the bounds extent plus a margin on each side, so light from any source (at
 * most 8 steps) always stays inside the grid. Everything outside the grid reads level 0.
 * All coordinates passed to and returned from this class are world cell coordinates, except
 * the indices into {@link #data()}, which are grid-local.
 *
 * <p>Not thread-safe. The backing arrays are reused when the grid size does not change
 * between {@link #rebuild rebuilds}.
 */
public final class LightGrid {
    /** Light level at a source cell. */
    public static final int MAX_LEVEL = 9;
    /** Cells of empty space kept around the store's bounds on every side. */
    private static final int MARGIN = MAX_LEVEL;

    /** Marks an opaque cell while filling; bigger than any level a step can produce. */
    private static final byte BLOCKED = (byte) (MAX_LEVEL + 1);

    /** {@code round(level * 255 / 9)}: the byte uploaded for each level. */
    private static final byte[] LEVEL_BYTE = new byte[MAX_LEVEL + 1];

    private static final float BASE = 0.7f;
    private static final float GAIN = 0.45f;
    private static final float[] WARM = {1.0f, 0.82f, 0.55f};
    private static final float[][] BRIGHTNESS = new float[MAX_LEVEL + 1][];

    static {
        for (int level = 0; level <= MAX_LEVEL; level++) {
            LEVEL_BYTE[level] = (byte) Math.round(level * 255.0 / MAX_LEVEL);
            float t = level / (float) MAX_LEVEL;
            float ease = t * t;
            BRIGHTNESS[level] = new float[] {
                BASE + GAIN * ease * WARM[0],
                BASE + GAIN * ease * WARM[1],
                BASE + GAIN * ease * WARM[2],
            };
        }
    }

    private int originX, originY, originZ;
    private int sizeX = 1, sizeY = 1, sizeZ = 1;
    /** Level 0..9 per cell once a rebuild finishes; holds {@link #BLOCKED} only while filling. */
    private byte[] levels = new byte[1];
    private byte[] data = new byte[1];
    /** Breadth-first frontier of grid indices. Each cell is queued at most once per fill. */
    private int[] queue = new int[256];
    private int head, tail;

    /** True if light cannot enter a cell holding this block id. Air ({@link BlockStore#AIR}) never blocks. */
    public static boolean blocksLight(int blockId) {
        return blockId != BlockStore.AIR && blocksLight(BlockData.get(blockId));
    }

    private static boolean blocksLight(BlockData.Block block) {
        return !block.isTransparent;
    }

    /**
     * The tint for geometry that the shader does not light itself:
     * {@code 0.7 + 0.45 * ease(level/9) * warm} with {@code ease(x) = x*x} and
     * {@code warm = (1.0, 0.82, 0.55)}. Out-of-range levels are clamped to 0..9.
     *
     * <p>The returned array is shared; callers must not modify it.
     */
    public float[] brightness(int level) {
        return BRIGHTNESS[Math.max(0, Math.min(MAX_LEVEL, level))];
    }

    /** Recomputes the whole grid from the store; the store is only read. */
    public void rebuild(BlockStore store) {
        int newOriginX, newOriginY, newOriginZ, newSizeX, newSizeY, newSizeZ;
        if (store.isEmpty()) {
            newOriginX = newOriginY = newOriginZ = 0;
            newSizeX = newSizeY = newSizeZ = 1;
        } else {
            newOriginX = store.minX() - MARGIN;
            newOriginY = store.minY() - MARGIN;
            newOriginZ = store.minZ() - MARGIN;
            newSizeX = extent(store.minX(), store.maxX());
            newSizeY = extent(store.minY(), store.maxY());
            newSizeZ = extent(store.minZ(), store.maxZ());
        }
        long cellCount = (long) newSizeX * newSizeY * newSizeZ;
        if (cellCount > Integer.MAX_VALUE) {
            throw new IllegalStateException("light grid too large: "
                    + newSizeX + " x " + newSizeY + " x " + newSizeZ + " cells");
        }
        if (newSizeX == sizeX && newSizeY == sizeY && newSizeZ == sizeZ) {
            Arrays.fill(levels, (byte) 0);
        } else {
            levels = new byte[(int) cellCount];
            data = new byte[(int) cellCount];
        }
        originX = newOriginX; originY = newOriginY; originZ = newOriginZ;
        sizeX = newSizeX; sizeY = newSizeY; sizeZ = newSizeZ;

        head = tail = 0;
        seedAndMarkOpaque(store);
        fill();
        encode();
    }

    /** The light level 0..9 at a world cell, or 0 outside the grid. */
    public int level(int cx, int cy, int cz) {
        int x = cx - originX, y = cy - originY, z = cz - originZ;
        if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) {
            return 0;
        }
        return levels[(y * sizeZ + z) * sizeX + x];
    }

    public int originX() { return originX; }
    public int originY() { return originY; }
    public int originZ() { return originZ; }
    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }

    /**
     * One byte per cell, {@code round(level * 255 / 9)}, indexed {@code (y * sizeZ() + z) *
     * sizeX() + x} in grid-local coordinates (world cell minus the origin). This is the live
     * backing array: the next {@link #rebuild} may overwrite it, so upload it before then.
     */
    public byte[] data() {
        return data;
    }

    /** Cells covered along one axis: the bounds plus a margin on each side. */
    private static int extent(int min, int max) {
        long size = (long) max - min + 1 + 2L * MARGIN;
        if (size > Integer.MAX_VALUE) {
            throw new IllegalStateException("light grid too large along one axis: " + size + " cells");
        }
        return (int) size;
    }

    /** Marks opaque cells as {@link #BLOCKED} and queues every light source at full level. */
    private void seedAndMarkOpaque(BlockStore store) {
        for (Cell cell : store.cells()) {
            BlockData.Block block = BlockData.get(store.id(cell.x(), cell.y(), cell.z()));
            int index = ((cell.y() - originY) * sizeZ + (cell.z() - originZ)) * sizeX + (cell.x() - originX);
            if (block.isLightSource) {
                levels[index] = (byte) MAX_LEVEL;
                push(index);
            } else if (blocksLight(block)) {
                levels[index] = BLOCKED;
            }
        }
    }

    /**
     * Breadth-first spread from the queued sources. Every source starts at the same level
     * and each step costs 1, so the queue is in non-increasing level order and the first
     * time a cell is reached is with its highest possible level.
     */
    private void fill() {
        int layer = sizeX * sizeZ;
        while (head < tail) {
            int index = queue[head++];
            int next = levels[index] - 1;
            if (next < 1) {
                continue;
            }
            int x = index % sizeX;
            int rest = index / sizeX;
            int z = rest % sizeZ;
            int y = rest / sizeZ;
            if (x > 0) spread(index - 1, next);
            if (x < sizeX - 1) spread(index + 1, next);
            if (z > 0) spread(index - sizeX, next);
            if (z < sizeZ - 1) spread(index + sizeX, next);
            if (y > 0) spread(index - layer, next);
            if (y < sizeY - 1) spread(index + layer, next);
        }
    }

    /** Lights the cell at {@code level} if that is brighter than it is now; opaque cells never are. */
    private void spread(int index, int level) {
        if (levels[index] < level) {
            levels[index] = (byte) level;
            push(index);
        }
    }

    private void push(int index) {
        if (tail == queue.length) {
            queue = Arrays.copyOf(queue, queue.length * 2);
        }
        queue[tail++] = index;
    }

    /** Clears the opaque markers to level 0 and fills {@link #data} from the levels. */
    private void encode() {
        for (int i = 0; i < levels.length; i++) {
            if (levels[i] > MAX_LEVEL) {
                levels[i] = 0;
            }
            data[i] = LEVEL_BYTE[levels[i]];
        }
    }
}
