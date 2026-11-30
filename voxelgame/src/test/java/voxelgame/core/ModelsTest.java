package voxelgame.core;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import voxelgame.physics.AABB;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelsTest {
    @Test void fullCubeSpansTheWholeCell() {
        AABB b = BlockModel.worldBox(Models.draw(5, 0).boxes().get(0), -2, 3, -1, new AABB());
        assertEquals(-2.5f, b.minX, 1e-6f); assertEquals(-1.5f, b.maxX, 1e-6f);
        assertEquals(2.5f, b.minY, 1e-6f);  assertEquals(3.5f, b.maxY, 1e-6f);
        assertEquals(-1.5f, b.minZ, 1e-6f); assertEquals(-0.5f, b.maxZ, 1e-6f);
    }
    @Test void floorTorchIsThinTallAndCentred() {
        BlockBox t = Models.draw(8, Models.TORCH_FLOOR).boxes().get(0);
        assertEquals(7, t.ox()); assertEquals(0, t.oy()); assertEquals(7, t.oz());
        assertEquals(2, t.w()); assertEquals(10, t.h()); assertEquals(2, t.d());
        assertEquals(new PixelRect(7, 4, 9, 14), t.sideCrop());   // cols 7-8, rows 4-13
        assertEquals(new PixelRect(7, 4, 9, 6), t.topCrop());     // flame
        assertEquals(new PixelRect(7, 12, 9, 14), t.bottomCrop()); // stick
    }
    @Test void torchHasNoCollisionBoxes() {
        assertTrue(Models.collision(8, Models.TORCH_FLOOR).isEmpty());
        assertTrue(Models.collision(8, Models.TORCH_WALL_EAST).isEmpty());
    }
    @Test void wallTorchSelectionBoxEnclosesTheLean() {
        BlockBox b = Models.selection(8, Models.TORCH_WALL_EAST).get(0);
        assertEquals(0, b.ox()); assertEquals(6, b.w());   // from the -x wall, out far enough for a 25 deg lean
        assertEquals(3, b.oy()); assertEquals(10, b.h());  // base 3/16, top ~13/16
        assertEquals(7, b.oz()); assertEquals(2, b.d());
    }
    @Test void wallTorchLeansAwayFromItsWall() {
        Matrix4f m = new Matrix4f();
        Models.applyTransform(8, Models.TORCH_WALL_EAST, m);
        // torch bottom-centre and top-centre in cell-centred space (the model stands on the cell floor, y = -0.5)
        Vector3f base = m.transformPosition(new Vector3f(0f, -0.5f, 0f), new Vector3f());
        Vector3f top = m.transformPosition(new Vector3f(0f, -0.5f + 10 / 16f, 0f), new Vector3f());
        assertEquals(-0.5f + 3.25f / 16f, base.y, 1e-5f);
        assertTrue(base.x < 0f, "base sits back against the -x wall");
        assertTrue(top.x > base.x, "top leans out away from the wall");
        assertTrue(top.y > base.y);
    }
    @Test void floorTorchTransformIsIdentity() {
        Matrix4f m = new Matrix4f();
        Models.applyTransform(8, Models.TORCH_FLOOR, m);
        assertEquals(new Matrix4f(), m);
    }
    @Test void doorPanelSitsOnTheEdgeNearestThePlacerAndSwingsOnOpen() {
        BlockBox closedS = Models.collision(9, 2 << 2).get(0);            // placer looked +z
        assertEquals(0, closedS.oz()); assertEquals(3, closedS.d());      // panel on the -z edge
        assertEquals(0, closedS.ox()); assertEquals(16, closedS.w());
        assertEquals(16, closedS.h());
        BlockBox openS = Models.collision(9, (2 << 2) | Models.DOOR_OPEN).get(0);
        assertEquals(13, openS.ox()); assertEquals(3, openS.w());         // swung to the +x side
        assertEquals(16, openS.d());
    }
    @Test void doorHalvesCropOppositeHalvesOfTheTexture() {
        assertEquals(new PixelRect(0, 8, 16, 16), Models.draw(9, 2 << 2).boxes().get(0).sideCrop());
        assertEquals(new PixelRect(0, 0, 16, 8), Models.draw(9, (2 << 2) | Models.DOOR_UPPER).boxes().get(0).sideCrop());
    }
    @Test void metaAccessorsRoundTrip() {
        int meta = (3 << 2) | Models.DOOR_OPEN | Models.DOOR_UPPER;
        assertEquals(3, Models.doorFacing(meta));
        assertTrue(Models.doorOpen(meta));
        assertTrue(Models.doorUpper(meta));
    }
}
