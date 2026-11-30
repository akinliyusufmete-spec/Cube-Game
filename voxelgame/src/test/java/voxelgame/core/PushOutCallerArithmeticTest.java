package voxelgame.core;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import voxelgame.physics.AABB;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Applies the push-out displacement exactly as the engine does ({@code position += d} in float,
 * then the body rebuilt from the new position, feet at {@code y - 1.8f}) and checks that the
 * rebuilt body is really free. Comparing the delta with a tolerance cannot catch a body left one
 * float ulp inside the block it was lifted out of, which the strict {@code AABB.intersects} in
 * Camera's collision check treats as stuck.
 */
class PushOutCallerArithmeticTest {
    private static final List<AABB> POOL = new ArrayList<>();

    private static AABB body(float x, float y, float z) {
        return new AABB(x - 0.3f, y - 1.8f, z - 0.3f, x + 0.3f, y, z + 0.3f);
    }

    /** Resolves, applies the delta the way the engine does and returns the rebuilt body. */
    private static AABB pushAndRebuild(BlockStore s, float x, float y, float z, String what) {
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(x, y, z), s, d), what + ": no way out");
        Vector3f pos = new Vector3f(x, y, z);
        pos.add(d);                                         // camera.position.add(push)
        return body(pos.x, pos.y, pos.z);                   // camera.bodyBox
    }

    @Test void liftedBodyIsFreeAfterTheCallerAppliesTheDelta() {
        int failures = 0, cases = 0;
        String first = null;
        BlockStore s = new BlockStore();
        // Eye heights from -3 to 120 in 4,000 uneven float steps, so the feet land at many
        // fractional depths inside blocks whose tops range over that whole height.
        for (int i = 0; i <= 4000; i++) {
            float y = -3f + i * (123f / 4000f);
            float feet = y - 1.8f;
            int cy = Cells.cellOf(feet);
            float x = 0.137f * (i % 7), z = -0.211f * (i % 5);
            int cx = Cells.cellOf(x), cz = Cells.cellOf(z);
            s.set(cx, cy, cz, 5, 0);
            if (Collision.collect(s, body(x, y, z), POOL, 0) > 0) {
                cases++;
                AABB after = pushAndRebuild(s, x, y, z, "lift y=" + y);
                if (Collision.collect(s, after, POOL, 0) != 0) {
                    failures++;
                    if (first == null) first = "eye y=" + y + " block top=" + (cy + 0.5f) + " feet after=" + after.minY;
                }
            }
            s.remove(cx, cy, cz);
        }
        assertTrue(cases > 3500, "the sweep must exercise the lift: " + cases);
        assertEquals(0, failures, failures + " of " + cases + " lifts left the body inside a block, first: " + first);
    }

    @Test void sidewaysPushedBodyIsFreeAfterTheCallerAppliesTheDelta() {
        int failures = 0, cases = 0;
        String first = null;
        BlockStore s = new BlockStore();
        // A block at head height beside the body (its bottom well above the feet), so the lift
        // rule does not apply and the shortest sideways move is taken. Swept along x and along z
        // at block positions from -60 to 60 so the edge sits at many float exponents.
        for (int b = -60; b <= 60; b += 3) {
            for (int k = 1; k < 120; k++) {
                float off = -0.29f + k * (0.58f / 120f);    // body centre 0.21..0.79 short of the block
                for (int axis = 0; axis < 2; axis++) {
                    int bx = axis == 0 ? b : 0, bz = axis == 0 ? 0 : b;
                    float x = axis == 0 ? (b - 0.5f) + off : 0.05f;
                    float z = axis == 0 ? 0.05f : (b - 0.5f) + off;
                    float y = 3.4f;                          // feet 1.6, block y=3 spans 2.5..3.5
                    s.set(bx, 3, bz, 5, 0);
                    if (Collision.collect(s, body(x, y, z), POOL, 0) > 0) {
                        cases++;
                        AABB after = pushAndRebuild(s, x, y, z, "side b=" + b + " off=" + off);
                        if (Collision.collect(s, after, POOL, 0) != 0) {
                            failures++;
                            if (first == null) first = "axis " + axis + " block " + b + " pos " + x + "," + z + " after " + after;
                        }
                    }
                    s.remove(bx, 3, bz);
                }
            }
        }
        assertTrue(cases > 5000, "the sweep must exercise the sideways push: " + cases);
        assertEquals(0, failures, failures + " of " + cases + " sideways pushes left the body inside a block, first: " + first);
    }
}
