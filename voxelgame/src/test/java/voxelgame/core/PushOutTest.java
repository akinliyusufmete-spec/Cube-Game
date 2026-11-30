package voxelgame.core;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import voxelgame.physics.AABB;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PushOutTest {
    /** Eye-height body: half-width 0.3, 1.8 tall, eye at the top. */
    private static AABB body(float x, float eyeY, float z) {
        return new AABB(x - 0.3f, eyeY - 1.8f, z - 0.3f, x + 0.3f, eyeY, z + 0.3f);
    }
    @Test void freeBodyIsNotMoved() {
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0, 0.4f, 0), new BlockStore(), d));
        assertEquals(new Vector3f(), d);
    }
    @Test void blockAtTheFeetLiftsThePlayerOntoIt() {        // scenario 1
        BlockStore s = new BlockStore();
        s.set(0, -1, 0, 5, 0);                               // spans y -1.5..-0.5, feet at -1.4
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0, 0.4f, 0), s, d));
        assertEquals(0f, d.x, 1e-6f);
        assertEquals(0f, d.z, 1e-6f);
        assertEquals(0.9f + PushOut.SKIN, d.y, 1e-5f);       // feet -1.4 -> block top -0.5, plus the skin
    }
    @Test void feetRuleWinsEvenWhenSidewaysIsShorter() {     // scenario 1, spec 8.8
        BlockStore s = new BlockStore();
        s.set(0, -1, 0, 5, 0);
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0.75f, 0.4f, 0), s, d)); // 0.05 sideways would clear it
        assertEquals(0.9f + PushOut.SKIN, d.y, 1e-5f);
        assertEquals(0f, d.x, 1e-6f);
    }
    @Test void blockAtHeadHeightPushesTheShortestWaySideways() {
        BlockStore s = new BlockStore();
        s.set(1, 0, 0, 5, 0);                                // spans x 0.5..1.5, above the feet
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0.3f, 0.4f, 0), s, d));
        assertEquals(-0.1f - PushOut.SKIN, d.x, 1e-5f);
        assertEquals(0f, d.y, 1e-6f);
    }
    @Test void neverPushesDown() {
        BlockStore s = new BlockStore();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) s.set(x, 1, z, 5, 0);
        s.set(0, -1, 0, 5, 0);
        Vector3f d = new Vector3f();
        PushOut.resolve(body(0, 0.4f, 0), s, d);
        assertTrue(d.y >= 0f, "a blocked lift must not become a downward push");
    }
    @Test void fullyEnclosedBodyReportsFailure() {
        BlockStore s = new BlockStore();
        for (int x = -1; x <= 1; x++)
            for (int y = -2; y <= 2; y++)
                for (int z = -1; z <= 1; z++) s.set(x, y, z, 5, 0);
        Vector3f d = new Vector3f();
        assertFalse(PushOut.resolve(body(0, 0.4f, 0), s, d));
        assertEquals(new Vector3f(), d);
    }

    // Added beyond the brief: the lift is blocked by a ceiling, and the sideways candidates that
    // would land inside a second block are discarded; only the one free direction (-z) is taken.
    @Test void blockedLiftFallsBackToTheOnlyFreeSidewaysMove() {
        BlockStore s = new BlockStore();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) s.set(x, 1, z, 5, 0);
        s.set(0, -1, 0, 5, 0);                               // the block the feet are in
        s.set(1, -1, 0, 5, 0);                               // +x would land in this
        s.set(-1, -1, 0, 5, 0);                              // -x would land in this
        s.set(0, -1, 1, 5, 0);                               // +z would land in this
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0, 0.4f, 0), s, d));
        assertEquals(0f, d.x, 1e-6f);
        assertEquals(0f, d.y, 1e-6f);
        assertEquals(-0.8f - PushOut.SKIN, d.z, 1e-5f);
    }

    @Test void bodyIsNotMutated() {
        BlockStore s = new BlockStore();
        s.set(0, -1, 0, 5, 0);
        AABB b = body(0, 0.4f, 0);
        PushOut.resolve(b, s, new Vector3f());
        assertEquals(-1.4f, b.minY, 1e-6f);
        assertEquals(0.4f, b.maxY, 1e-6f);
    }
}
