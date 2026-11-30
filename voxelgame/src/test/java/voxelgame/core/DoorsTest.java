package voxelgame.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import voxelgame.physics.AABB;

class DoorsTest {
    private static AABB body(float x, float eyeY, float z) {
        return new AABB(x - 0.3f, eyeY - 1.8f, z - 0.3f, x + 0.3f, eyeY, z + 0.3f);
    }
    @Test void yawSnapsToFourFacings() {
        assertEquals(1, Doors.facingFromYaw(0f));      // looking +x
        assertEquals(2, Doors.facingFromYaw(90f));     // looking +z
        assertEquals(3, Doors.facingFromYaw(180f));    // looking -x
        assertEquals(0, Doors.facingFromYaw(-90f));    // looking -z
        assertEquals(1, Doors.facingFromYaw(40f));
    }
    @Test void placingMakesTwoHalvesFacingThePlayer() {   // scenario 10
        BlockStore s = new BlockStore();
        assertTrue(Doors.tryPlace(s, 4, 0, 4, 90f, body(0, 0.4f, 0)));
        assertEquals(9, s.id(4, 0, 4));
        assertEquals(9, s.id(4, 1, 4));
        assertEquals(2, Models.doorFacing(s.meta(4, 0, 4)));
        assertFalse(Models.doorUpper(s.meta(4, 0, 4)));
        assertTrue(Models.doorUpper(s.meta(4, 1, 4)));
    }
    @Test void blockedUpperCellPlacesNothing() {          // Review Focus 4
        BlockStore s = new BlockStore();
        s.set(4, 1, 4, 5, 0);
        assertFalse(Doors.tryPlace(s, 4, 0, 4, 90f, body(0, 0.4f, 0)));
        assertTrue(s.isAir(4, 0, 4), "no half may be placed when the top cell is blocked");
    }
    @Test void aDoorOverlappingThePlayerIsRefused() {
        BlockStore s = new BlockStore();
        // yaw 180 -> facing W -> panel on the +x edge (x 0.3125..0.5); a body spanning x -0.1..0.5 overlaps it
        assertFalse(Doors.tryPlace(s, 0, 0, 0, 180f, body(0.2f, 0.4f, 0)));
        assertTrue(s.isAir(0, 0, 0));
        assertTrue(s.isAir(0, 1, 0));
    }
    @Test void toggleFlipsBothHalvesFromEitherOne() {
        BlockStore s = new BlockStore();
        Doors.tryPlace(s, 4, 0, 4, 90f, body(0, 0.4f, 0));
        Doors.toggle(s, 4, 1, 4);                        // clicked the upper half
        assertTrue(Models.doorOpen(s.meta(4, 0, 4)));
        assertTrue(Models.doorOpen(s.meta(4, 1, 4)));
        Doors.toggle(s, 4, 0, 4);
        assertFalse(Models.doorOpen(s.meta(4, 0, 4)));
        assertFalse(Models.doorOpen(s.meta(4, 1, 4)));
    }
    @Test void breakingEitherHalfRemovesBoth() {
        BlockStore s = new BlockStore();
        Doors.tryPlace(s, 4, 0, 4, 90f, body(0, 0.4f, 0));
        Doors.breakBoth(s, 4, 1, 4);
        assertTrue(s.isAir(4, 0, 4));
        assertTrue(s.isAir(4, 1, 4));
    }
}
