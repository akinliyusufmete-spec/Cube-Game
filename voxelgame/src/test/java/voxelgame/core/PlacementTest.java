package voxelgame.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import voxelgame.physics.AABB;

class PlacementTest {
    private static AABB body(float x, float eyeY, float z) {
        return new AABB(x - 0.3f, eyeY - 1.8f, z - 0.3f, x + 0.3f, eyeY, z + 0.3f);
    }

    @Test void refusesToStackIntoAnOccupiedCell() {           // scenario 4
        BlockStore s = new BlockStore();
        s.set(2, 0, 0, 5, 0);
        assertFalse(Placement.tryPlace(s, 3, 0, 2, 0, 0, body(0, 0.4f, 0), new Vector3f()));
        assertEquals(5, s.id(2, 0, 0), "the existing block is untouched");
    }

    @Test void placingAtTheFeetPlacesAndLiftsThePlayer() {    // scenario 2
        BlockStore s = new BlockStore();
        Vector3f push = new Vector3f();
        assertTrue(Placement.tryPlace(s, 5, 0, 0, -1, 0, body(0, 0.4f, 0), push));
        assertEquals(5, s.id(0, -1, 0));
        assertEquals(0.9f + PushOut.SKIN, push.y, 1e-5f);
    }

    @Test void refusesAndPlacesNothingWhenThePlayerCannotBeFreed() {  // Review Focus 1
        BlockStore s = new BlockStore();
        // A 1-wide shaft around the player: wall ring at x,z = +-1 for y -2..0, ceiling over 3x3 at y = 1.
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            s.set(x, 1, z, 5, 0);
            if (x != 0 || z != 0) for (int y = -2; y <= 0; y++) s.set(x, y, z, 5, 0);
        }
        s.remove(0, -1, 0);                                    // target cell stays empty
        Vector3f push = new Vector3f();
        assertFalse(Placement.tryPlace(s, 5, 0, 0, -1, 0, body(0, 0.4f, 0), push));
        assertTrue(s.isAir(0, -1, 0), "a refused placement must not change the world");
        assertEquals(new Vector3f(), push);
    }

    @Test void nonSolidBlocksIgnoreThePlayerEntirely() {
        BlockStore s = new BlockStore();
        Vector3f push = new Vector3f();
        assertTrue(Placement.tryPlace(s, 8, Models.TORCH_FLOOR, 0, 0, 0, body(0, 0.4f, 0), push));
        assertEquals(new Vector3f(), push);
    }
}
