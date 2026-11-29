package voxelgame.world;

import voxelgame.physics.AABB;

/**
 * A block type. Behaviour that used to be hard-coded with {@code if (type == 9)} checks in the
 * engine now lives in overridable hooks, so new blocks are added by registering a subclass.
 * All bounds are in block-local space [0,1] and must not be mutated by callers.
 */
public class Block {
    public static final AABB FULL_CUBE = new AABB(0, 0, 0, 1, 1, 1);

    public final int id;
    public final String name;
    /** Hides neighbouring faces (fully covers its cell and has no see-through pixels). */
    public final boolean opaque;
    /** Occupies the full cell (glass, leaves are full but not opaque). */
    public final boolean fullCube;
    public final boolean solid;
    public final int lightRadius;
    public final String textureSide, textureTop, textureBottom;

    protected Block(int id, String name, Props p) {
        this.id = id;
        this.name = name;
        this.opaque = p.opaque;
        this.fullCube = p.fullCube;
        this.solid = p.solid;
        this.lightRadius = p.lightRadius;
        this.textureSide = p.side;
        this.textureTop = p.top != null ? p.top : p.side;
        this.textureBottom = p.bottom != null ? p.bottom : this.textureTop;
    }

    public final boolean isAir() { return id == Blocks.AIR_ID; }

    /** Visual shape. */
    public AABB getBounds(int meta) { return FULL_CUBE; }

    /** Physical shape, or null if entities pass through. */
    public AABB getCollisionBounds(int meta) { return solid ? getBounds(meta) : null; }

    /** Shape used for ray picking and the selection outline. */
    public AABB getSelectionBounds(int meta) { return isAir() ? null : getBounds(meta); }

    /** Right-click interaction. Return true if the click was consumed (prevents placing). */
    public boolean onUse(World world, int x, int y, int z, int meta) { return false; }

    /** Meta value for a newly placed block. {@code yaw} is the player's yaw in degrees. */
    public int getPlacementMeta(Direction clickedFace, float yaw) { return 0; }

    /** Whether this block may be placed at (x,y,z) without overlapping {@code blocker} (the player). */
    public boolean canPlace(World world, int x, int y, int z, int meta, AABB blocker) {
        return !overlaps(getCollisionBounds(meta), x, y, z, blocker);
    }

    public void onPlaced(World world, int x, int y, int z, int meta) {}

    /** Called after the block at (x,y,z) has been removed by the player. */
    public void onBroken(World world, int x, int y, int z, int meta) {}

    /** Item id dropped when broken, or AIR_ID for none. */
    public int getDropId(int meta) { return id; }

    private static final AABB TMP = new AABB();

    protected static boolean overlaps(AABB local, int x, int y, int z, AABB blocker) {
        if (local == null || blocker == null) return false;
        return TMP.setOffset(local, x, y, z).intersects(blocker);
    }

    @Override public String toString() { return name + "#" + id; }

    /** Builder for block properties. */
    public static final class Props {
        boolean opaque = true, fullCube = true, solid = true;
        int lightRadius;
        String side = "placeholder", top, bottom;

        public static Props of(String texture) { Props p = new Props(); p.side = texture; return p; }

        public Props top(String t) { top = t; return this; }
        public Props bottom(String t) { bottom = t; return this; }
        /** Full cube with see-through pixels (glass, leaves). */
        public Props transparent() { opaque = false; return this; }
        /** Shape smaller than the cell. */
        public Props partial() { opaque = false; fullCube = false; return this; }
        public Props nonSolid() { solid = false; return this; }
        public Props light(int radius) { lightRadius = radius; return this; }
    }
}
