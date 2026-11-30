package voxelgame.core;

import voxelgame.physics.AABB;

/**
 * Two-cell-tall doors. The lower half sits at the placed cell and the upper half, flagged
 * {@link Models#DOOR_UPPER}, directly above it; both carry the same facing and open bit.
 *
 * <p>Uses static scratch state, so call it from the game loop thread only.
 */
public final class Doors {
    private Doors() {}

    private static final AABB SCRATCH = new AABB();

    /**
     * The door facing (0 = N/-z, 1 = E/+x, 2 = S/+z, 3 = W/-x) nearest to the view direction for
     * {@code yaw} in degrees, using the camera convention {@code front = (cos yaw, sin yaw)}:
     * yaw 0 looks +x, 90 looks +z, 180 looks -x, -90 looks -z.
     */
    public static int facingFromYaw(float yaw) {
        return Math.floorMod(Math.round(yaw / 90f) + 1, 4);
    }

    /** The y of the other half of the door half at {@code cy} with {@code meta}. */
    public static int otherHalfY(int cy, int meta) {
        return Models.doorUpper(meta) ? cy - 1 : cy + 1;
    }

    /**
     * Places a closed door with its lower half at (cx, cy, cz) and upper half above it, facing
     * the way {@code yaw} looks, and returns true. Returns false and writes nothing when either
     * cell is occupied or either half's panel would overlap {@code body}. Doors need no support
     * block. {@code body} is not modified.
     */
    public static boolean tryPlace(BlockStore store, int cx, int cy, int cz, float yaw, AABB body) {
        int lowerMeta = facingFromYaw(yaw) << 2;
        int upperMeta = lowerMeta | Models.DOOR_UPPER;
        if (!store.isAir(cx, cy, cz) || !store.isAir(cx, cy + 1, cz)) return false;
        if (overlaps(lowerMeta, cx, cy, cz, body) || overlaps(upperMeta, cx, cy + 1, cz, body)) return false;
        store.set(cx, cy, cz, Models.DOOR_ID, lowerMeta);
        store.set(cx, cy + 1, cz, Models.DOOR_ID, upperMeta);
        return true;
    }

    /**
     * Opens a closed door or closes an open one, given either half. Both halves end with the
     * opposite of the clicked half's state. Does nothing if the cell is not a door.
     */
    public static void toggle(BlockStore store, int cx, int cy, int cz) {
        if (store.id(cx, cy, cz) != Models.DOOR_ID) return;
        int meta = store.meta(cx, cy, cz);
        boolean open = !Models.doorOpen(meta);
        setOpen(store, cx, cy, cz, open);
        int oy = otherHalfY(cy, meta);
        if (isPartner(store, cx, oy, cz, meta)) setOpen(store, cx, oy, cz, open);
    }

    /** Removes the door half at the cell and its partner. Does nothing if the cell is not a door. */
    public static void breakBoth(BlockStore store, int cx, int cy, int cz) {
        if (store.id(cx, cy, cz) != Models.DOOR_ID) return;
        int meta = store.meta(cx, cy, cz);
        int oy = otherHalfY(cy, meta);
        if (isPartner(store, cx, oy, cz, meta)) store.remove(cx, oy, cz);
        store.remove(cx, cy, cz);
    }

    /** True when (x, y, z) holds the door half that pairs with a half of meta {@code meta}. */
    private static boolean isPartner(BlockStore store, int x, int y, int z, int meta) {
        return store.id(x, y, z) == Models.DOOR_ID
                && Models.doorUpper(store.meta(x, y, z)) != Models.doorUpper(meta);
    }

    private static void setOpen(BlockStore store, int x, int y, int z, boolean open) {
        int meta = store.meta(x, y, z);
        store.set(x, y, z, Models.DOOR_ID, open ? meta | Models.DOOR_OPEN : meta & ~Models.DOOR_OPEN);
    }

    private static boolean overlaps(int meta, int cx, int cy, int cz, AABB body) {
        for (BlockBox b : Models.collision(Models.DOOR_ID, meta)) {
            if (BlockModel.worldBox(b, cx, cy, cz, SCRATCH).intersects(body)) return true;
        }
        return false;
    }
}
