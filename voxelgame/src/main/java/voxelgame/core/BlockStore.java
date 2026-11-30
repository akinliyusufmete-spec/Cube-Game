package voxelgame.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Sparse store of placed blocks keyed by integer cell. Absence from the store means air;
 * {@link #AIR} is -1 because block id 0 (Grass) is a real block.
 *
 * <p>Each value packs the block state as {@code (meta << 8) | id}, so ids are 0..255 and
 * meta is a non-negative value that fits in the remaining bits.
 *
 * <p>The bounds track every cell ever {@link #set} and deliberately never shrink, even
 * after {@link #remove}: a slightly oversized light grid is harmless, and recomputing the
 * extent on every removal would be wasted work. While nothing has ever been set, all
 * bounds read 0 (check {@link #isEmpty()} first if that matters).
 */
public final class BlockStore {
    /** Id reported for a cell that holds no block. */
    public static final int AIR = -1;

    private static final int ID_MASK = 0xFF;
    private static final int META_SHIFT = 8;
    private static final int MAX_META = Integer.MAX_VALUE >> META_SHIFT;

    private final Map<Cell, Integer> blocks = new HashMap<>();
    private boolean boundsSet;
    private int minX, maxX, minY, maxY, minZ, maxZ;
    private long version;

    /** Places block {@code id} with {@code meta} at the cell, replacing whatever was there. */
    public void set(int x, int y, int z, int id, int meta) {
        if (id < 0 || id > ID_MASK) {
            throw new IllegalArgumentException("block id out of range 0.." + ID_MASK + ": " + id);
        }
        if (meta < 0 || meta > MAX_META) {
            throw new IllegalArgumentException("block meta out of range 0.." + MAX_META + ": " + meta);
        }
        int packed = (meta << META_SHIFT) | id;
        Integer previous = blocks.put(new Cell(x, y, z), packed);
        if (previous == null || previous != packed) {
            version++;
        }
        growBounds(x, y, z);
    }

    /** Clears the cell back to air. Bounds are left as they are. */
    public void remove(int x, int y, int z) {
        if (blocks.remove(new Cell(x, y, z)) != null) {
            version++;
        }
    }

    /** The block id at the cell, or {@link #AIR} if there is none. */
    public int id(int x, int y, int z) {
        Integer packed = blocks.get(new Cell(x, y, z));
        return packed == null ? AIR : packed & ID_MASK;
    }

    /** The block meta at the cell, or 0 if there is no block. */
    public int meta(int x, int y, int z) {
        Integer packed = blocks.get(new Cell(x, y, z));
        return packed == null ? 0 : packed >>> META_SHIFT;
    }

    public boolean isAir(int x, int y, int z) {
        return !blocks.containsKey(new Cell(x, y, z));
    }

    /** Read-only view of every occupied cell. */
    public Iterable<Cell> cells() {
        return Collections.unmodifiableSet(blocks.keySet());
    }

    /**
     * A counter that rises by one on every {@link #set} or {@link #remove} that actually
     * changes a cell (its presence, id or meta), and never otherwise. Starts at 0. Compare it
     * with a remembered value to tell whether anything changed since then.
     */
    public long version() {
        return version;
    }

    public int size() {
        return blocks.size();
    }

    public boolean isEmpty() {
        return blocks.isEmpty();
    }

    public int minX() { return minX; }
    public int maxX() { return maxX; }
    public int minY() { return minY; }
    public int maxY() { return maxY; }
    public int minZ() { return minZ; }
    public int maxZ() { return maxZ; }

    private void growBounds(int x, int y, int z) {
        if (!boundsSet) {
            minX = maxX = x;
            minY = maxY = y;
            minZ = maxZ = z;
            boundsSet = true;
            return;
        }
        minX = Math.min(minX, x); maxX = Math.max(maxX, x);
        minY = Math.min(minY, y); maxY = Math.max(maxY, y);
        minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
    }
}
