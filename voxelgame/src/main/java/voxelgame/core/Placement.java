package voxelgame.core;

import org.joml.Vector3f;
import voxelgame.physics.AABB;

/**
 * Rules for putting a block into the world next to the player. Pure logic: it changes the store
 * and reports the player displacement, leaving applying it to the caller.
 *
 * <p>Relies on {@link PushOut}'s static scratch state, so call it from the game loop thread only.
 */
public final class Placement {
    private Placement() {}

    /**
     * Places block {@code id} with {@code meta} at cell (cx, cy, cz) and returns true, writing
     * into {@code outPush} the displacement that frees {@code body} from the new block ((0,0,0)
     * when it needs none). Returns false, writes (0,0,0) and leaves the store untouched when the
     * cell is occupied or a solid block would trap the body with no way out. Blocks without a
     * collision shape (torches) never interact with the body. {@code body} is not modified.
     */
    public static boolean tryPlace(BlockStore store, int id, int meta, int cx, int cy, int cz,
                                   AABB body, Vector3f outPush) {
        outPush.set(0f, 0f, 0f);
        if (!store.isAir(cx, cy, cz)) return false;
        store.set(cx, cy, cz, id, meta);
        if (Models.collision(id, meta).isEmpty()) return true;
        if (PushOut.resolve(body, store, outPush)) return true;
        store.remove(cx, cy, cz);
        outPush.set(0f, 0f, 0f);
        return false;
    }
}
