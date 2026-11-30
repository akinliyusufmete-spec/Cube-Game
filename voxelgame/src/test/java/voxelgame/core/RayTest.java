package voxelgame.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class RayTest {
    @Test void hitsTheFaceItIsAimedAt() {                    // scenario 3
        BlockStore s = new BlockStore();
        s.set(3, 0, 0, 5, 0);
        RayHit h = Ray.cast(s, 0, 0, 0, 1, 0, 0, 6);
        assertNotNull(h);
        assertEquals(3, h.x());
        assertEquals(Face.WEST, h.face());
        assertEquals(2.5f, h.distance(), 1e-4f);
        assertEquals(2, h.adjX());                            // placing never goes diagonal
        assertEquals(0, h.adjY());
        assertEquals(0, h.adjZ());
    }

    @Test void worksAtNegativeCoordinates() {                 // scenario 12
        BlockStore s = new BlockStore();
        s.set(-4, -2, -3, 0, 0);
        RayHit h = Ray.cast(s, -0.2f, -1.6f, -3.1f, -1, -0.1f, 0, 6);
        assertNotNull(h);
        assertEquals(-4, h.x());
        assertEquals(-2, h.y());
        assertEquals(-3, h.z());
    }

    @Test void stopsAtTheReachLimit() {
        BlockStore s = new BlockStore();
        s.set(7, 0, 0, 5, 0);
        assertNull(Ray.cast(s, 0, 0, 0, 1, 0, 0, 6));
    }

    @Test void missesTheGapBesideAThinTorch() {
        BlockStore s = new BlockStore();
        s.set(3, 0, 0, 8, Models.TORCH_FLOOR);                // 2/16 wide, centred
        assertNull(Ray.cast(s, 0, 0.35f, 0, 1, 0, 0, 6));     // above the 10/16 torch top
        assertNotNull(Ray.cast(s, 0, -0.2f, 0, 1, 0, 0, 6));  // through the torch body
    }

    @Test void aimsPastTheOpenSideOfADoor() {
        BlockStore s = new BlockStore();
        s.set(3, 0, 0, 9, 2 << 2);                            // closed: panel on the -z edge
        assertNotNull(Ray.cast(s, 3, 0, -3, 0, 0, 1, 6));
        s.set(3, 0, 0, 9, (2 << 2) | Models.DOOR_OPEN);       // open: panel swung to the +x edge
        assertNull(Ray.cast(s, 3, 0, -3, 0, 0, 1, 6), "through the empty middle of the cell");
        assertNotNull(Ray.cast(s, 3.45f, 0, -3, 0, 0, 1, 6), "along the open panel");
    }

    @Test void doesNotSkipBlockCornersOnDiagonalRays() {
        BlockStore s = new BlockStore();
        s.set(1, 1, 0, 5, 0);
        assertNotNull(Ray.cast(s, 0, 0, 0, 0.7071f, 0.7071f, 0, 6));
    }

    @Test void reportsTheEntryFaceOnEveryAxisAndDirection() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        assertEquals(Face.EAST, Ray.cast(s, 3, 0, 0, -1, 0, 0, 6).face());
        assertEquals(Face.WEST, Ray.cast(s, -3, 0, 0, 1, 0, 0, 6).face());
        assertEquals(Face.UP, Ray.cast(s, 0, 3, 0, 0, -1, 0, 6).face());
        assertEquals(Face.DOWN, Ray.cast(s, 0, -3, 0, 0, 1, 0, 6).face());
        assertEquals(Face.SOUTH, Ray.cast(s, 0, 0, 3, 0, 0, -1, 6).face());
        assertEquals(Face.NORTH, Ray.cast(s, 0, 0, -3, 0, 0, 1, 6).face());
    }

    @Test void placementCellIsTheOneOnTheOtherSideOfTheHitFace() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        RayHit top = Ray.cast(s, 0.2f, 3, -0.1f, 0, -1, 0, 6);
        assertNotNull(top);
        assertEquals(Face.UP, top.face());
        assertEquals(0, top.adjX());
        assertEquals(1, top.adjY());
        assertEquals(0, top.adjZ());
        RayHit north = Ray.cast(s, 0, 0, -3, 0, 0, 1, 6);
        assertEquals(-1, north.adjZ());
    }

    @Test void measuresDistanceInWorldUnitsWhateverTheDirectionLength() {
        BlockStore s = new BlockStore();
        s.set(3, 0, 0, 5, 0);
        RayHit h = Ray.cast(s, 0, 0, 0, 5, 0, 0, 6);
        assertNotNull(h);
        assertEquals(2.5f, h.distance(), 1e-4f);
    }

    @Test void startingInsideAShapeHitsItWithNoFace() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        RayHit h = Ray.cast(s, 0.1f, 0.1f, 0.1f, 1, 0, 0, 6);
        assertNotNull(h);
        assertNull(h.face());
        assertEquals(0f, h.distance(), 0f);
        assertEquals(0, h.adjX());
        assertEquals(0, h.adjY());
        assertEquals(0, h.adjZ());
    }

    @Test void anEyeInsideAPassableWallTorchSeesWhatLiesBeyondIt() {
        BlockStore s = new BlockStore();
        s.set(-1, 0, 0, 5, 0);                                             // the wall
        s.set(0, 0, 0, 8, Models.TORCH_WALL_EAST);                         // sticks out 6/16 toward +x
        s.set(3, 0, 0, 5, 0);                                              // the stone aimed at
        RayHit h = Ray.cast(s, -0.4f, 0, 0, 1, 0, 0, 6);                   // eye inside the torch box
        assertNotNull(h);
        assertEquals(3, h.x());
        assertEquals(Face.WEST, h.face());
        assertEquals(2.9f, h.distance(), 1e-4f);
        RayHit back = Ray.cast(s, -0.4f, 0, 0, -1, 0, 0, 6);               // looking at the wall
        assertNotNull(back);
        assertEquals(-1, back.x());
        assertEquals(Face.EAST, back.face());
        assertEquals(0.1f, back.distance(), 1e-4f);
    }

    @Test void startingInTheCellButOutsideAThinShapeDoesNotCountAsInside() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        assertNull(Ray.cast(s, -0.4f, 0, 0, -1, 0, 0, 6));                 // pointing away from the torch
        RayHit h = Ray.cast(s, -0.4f, 0, 0, 1, 0, 0, 6);                   // pointing at it
        assertNotNull(h);
        assertEquals(Face.WEST, h.face());
        assertEquals(0.4f - 1f / 16f, h.distance(), 1e-4f);
    }

    @Test void returnsTheNearerOfTwoBlocksInLine() {
        BlockStore s = new BlockStore();
        s.set(2, 0, 0, 5, 0);
        s.set(4, 0, 0, 5, 0);
        assertEquals(2, Ray.cast(s, 0, 0, 0, 1, 0, 0, 6).x());
    }

    @Test void aZeroLengthDirectionHitsNothing() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        assertNull(Ray.cast(s, 3, 0, 0, 0, 0, 0, 6));
    }

    @Test void emptyStoreHitsNothing() {
        assertNull(Ray.cast(new BlockStore(), 0, 0, 0, 1, 0, 0, 6));
    }
}
