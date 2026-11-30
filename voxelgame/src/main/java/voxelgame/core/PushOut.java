package voxelgame.core;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;
import voxelgame.physics.AABB;

/**
 * Frees a body that has ended up inside blocks (a block placed into the player, a door closed on
 * them). Pure logic: it reports the displacement and leaves applying it to the caller.
 *
 * <p>Uses static scratch state, so it must only be called from one thread (the game loop).
 */
public final class PushOut {
    /** A box whose bottom is within this of the feet (or below them) counts as "at the feet". */
    private static final float FEET_EPS = 1e-4f;

    /**
     * Every candidate clears the box it moves away from by this much (lifts go to {@code top +
     * SKIN}, sideways moves to {@code edge +- SKIN}). It is about 65x the float ulp at y = 255, so
     * the caller's {@code position += d} followed by rebuilding the body ({@code position.y -
     * 1.8f}) can never round the body back inside that box, which the strict
     * {@code AABB.intersects} would treat as stuck.
     */
    public static final float SKIN = 1e-3f;

    private static final List<AABB> HITS = new ArrayList<>();
    private static final List<AABB> PROBE_HITS = new ArrayList<>();
    private static final AABB PROBE = new AABB();

    private PushOut() {}

    /**
     * Writes into {@code outDelta} the displacement that frees {@code body} and returns true; a
     * body that overlaps nothing gets (0,0,0). If a box overlapping the body has its bottom at or
     * below the feet, the body is lifted onto the highest such box's top, even when a sideways move
     * would be shorter. Otherwise (or when that lift is blocked) the shortest free move of +x, -x,
     * +z, -z or up is taken, each far enough to clear every overlapping box by {@link #SKIN}; a
     * candidate whose skinned position collides with any block is discarded. Never pushes
     * down. Returns false and writes (0,0,0) when no candidate frees the body. {@code body} is not
     * modified.
     */
    public static boolean resolve(AABB body, BlockStore store, Vector3f outDelta) {
        outDelta.set(0f, 0f, 0f);
        int n = Collision.collect(store, body, HITS, 0);
        if (n == 0) return true;

        float feetTop = Float.NEGATIVE_INFINITY;
        float top = Float.NEGATIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, minX = Float.POSITIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            AABB h = HITS.get(i);
            if (h.minY <= body.minY + FEET_EPS) feetTop = Math.max(feetTop, h.maxY);
            top = Math.max(top, h.maxY);
            maxX = Math.max(maxX, h.maxX); minX = Math.min(minX, h.minX);
            maxZ = Math.max(maxZ, h.maxZ); minZ = Math.min(minZ, h.minZ);
        }

        // Standing in a block: lift onto it.
        if (feetTop != Float.NEGATIVE_INFINITY && liftIsFree(body, store, feetTop + SKIN)) {
            outDelta.set(0f, (feetTop + SKIN) - body.minY, 0f);
            return true;
        }

        // Otherwise the shortest free move. Each probe has its leading face set to the target
        // (the box edge plus SKIN) exactly, and is checked against the whole world.
        float best = Float.POSITIVE_INFINITY;
        float toPlusX = maxX + SKIN, dPlusX = toPlusX - body.minX;
        if (dPlusX < best) {
            PROBE.setOffset(body, dPlusX, 0f, 0f).minX = toPlusX;
            if (isFree(store)) { best = dPlusX; outDelta.set(dPlusX, 0f, 0f); }
        }
        float toMinusX = minX - SKIN, dMinusX = toMinusX - body.maxX;
        if (-dMinusX < best) {
            PROBE.setOffset(body, dMinusX, 0f, 0f).maxX = toMinusX;
            if (isFree(store)) { best = -dMinusX; outDelta.set(dMinusX, 0f, 0f); }
        }
        float toPlusZ = maxZ + SKIN, dPlusZ = toPlusZ - body.minZ;
        if (dPlusZ < best) {
            PROBE.setOffset(body, 0f, 0f, dPlusZ).minZ = toPlusZ;
            if (isFree(store)) { best = dPlusZ; outDelta.set(0f, 0f, dPlusZ); }
        }
        float toMinusZ = minZ - SKIN, dMinusZ = toMinusZ - body.maxZ;
        if (-dMinusZ < best) {
            PROBE.setOffset(body, 0f, 0f, dMinusZ).maxZ = toMinusZ;
            if (isFree(store)) { best = -dMinusZ; outDelta.set(0f, 0f, dMinusZ); }
        }
        float dUp = (top + SKIN) - body.minY;
        if (dUp < best && liftIsFree(body, store, top + SKIN)) {
            best = dUp;
            outDelta.set(0f, dUp, 0f);
        }
        return best != Float.POSITIVE_INFINITY;
    }

    private static boolean liftIsFree(AABB body, BlockStore store, float feetTarget) {
        PROBE.setOffset(body, 0f, feetTarget - body.minY, 0f).minY = feetTarget;
        return isFree(store);
    }

    private static boolean isFree(BlockStore store) {
        return Collision.collect(store, PROBE, PROBE_HITS, 0) == 0;
    }
}
