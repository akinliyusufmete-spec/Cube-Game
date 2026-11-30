package voxelgame.core;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeshBuilderTest {
    @Test void aFullCubeHasSixQuadsOfNineFloatVertices() {
        float[] v = MeshBuilder.build(Models.draw(5, 0), 6, 6, 6);
        assertEquals(36 * MeshBuilder.FLOATS_PER_VERTEX, v.length);
    }
    @Test void cubeCornersSpanTheCellAndUvsCoverTheWholeSlot() {  // scenario 11
        float[] v = MeshBuilder.build(Models.draw(5, 0), 6, 6, 6);
        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX) {
            assertEquals(0.5f, Math.abs(v[i]), 1e-6f);
            assertEquals(0.5f, Math.abs(v[i + 1]), 1e-6f);
            assertEquals(0.5f, Math.abs(v[i + 2]), 1e-6f);
            assertTrue(v[i + 3] >= 6 * 16 / 256f - 1e-6f && v[i + 3] <= 7 * 16 / 256f + 1e-6f);
            assertTrue(v[i + 4] >= -1e-6f && v[i + 4] <= 1 + 1e-6f);
        }
    }
    @Test void sideFacesKeepTheCorrectedOrientation() {           // guards the earlier texture fix
        float[] v = MeshBuilder.build(Models.draw(5, 0), 6, 6, 6);
        // The +Z (front) face's first vertex is its bottom-left as seen from outside:
        // position (-0.5,-0.5,+0.5), u at the slot's left edge, v at the texture's bottom.
        int f = faceStart(v, Face.SOUTH);
        assertEquals(-0.5f, v[f], 1e-6f);
        assertEquals(-0.5f, v[f + 1], 1e-6f);
        assertEquals(0.5f, v[f + 2], 1e-6f);
        assertEquals(6 * 16 / 256f, v[f + 3], 1e-6f);
        assertEquals(1f, v[f + 4], 1e-6f);
    }
    @Test void everyVertexCarriesItsFaceNormal() {
        float[] v = MeshBuilder.build(Models.draw(5, 0), 6, 6, 6);
        int f = faceStart(v, Face.UP);
        assertEquals(0f, v[f + 6], 1e-6f);
        assertEquals(1f, v[f + 7], 1e-6f);
        assertEquals(0f, v[f + 8], 1e-6f);
    }
    @Test void torchMapsItsCropOneToOneWithNoStretching() {       // scenario 11, anti-goal 4
        float[] v = MeshBuilder.build(Models.draw(8, Models.TORCH_FLOOR), 9, 9, 9);
        int f = faceStart(v, Face.SOUTH);
        // 2/16 wide, 10/16 tall box showing torch.png cols 7-8, rows 4-13 from slot 9
        assertEquals((9 * 16 + 7) / 256f, v[f + 3], 1e-6f);
        assertEquals(14 / 16f, v[f + 4], 1e-6f);
        assertEquals(-1 / 16f, v[f], 1e-6f);                      // centred: 7/16 - 0.5
        assertEquals(-0.5f, v[f + 1], 1e-6f);                     // standing on the cell floor
    }
    @Test void doorAndLeavesGetTheirOwnAtlasSlotsAndSlotTenStaysTheHudsPlaceholder() {
        assertEquals(11, Atlas.SLOT_DOOR);
        assertEquals(12, Atlas.SLOT_LEAVES);
        assertEquals(11, BlockData.get(9).texSide);
        assertEquals(12, BlockData.get(6).texSide);
        for (BlockData.Block b : BlockData.blocks.values()) {
            assertNotEquals(10, b.texSide, b.name);             // slot 10 is the HUD's, no block may use it
            assertNotEquals(10, b.texTop, b.name);
            assertNotEquals(10, b.texBottom, b.name);
        }
    }
    /** Float index of the first vertex whose normal equals {@code face}'s; fails the test if none. */
    private static int faceStart(float[] v, Face face) {
        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX)
            if (v[i + 6] == face.dx && v[i + 7] == face.dy && v[i + 8] == face.dz) return i;
        throw new AssertionError("no vertex with normal " + face);
    }

    // ---- Tests added beyond the brief ----

    /** The live 6-float cube table from VoxelEngine (x, y, z, u, v, faceId), copied verbatim. */
    private static final float[] LIVE_CUBE = {
        -0.5f,-0.5f,-0.5f, 1,1, 0,  0.5f,-0.5f,-0.5f, 0,1, 0,  0.5f, 0.5f,-0.5f, 0,0, 0,  0.5f, 0.5f,-0.5f, 0,0, 0, -0.5f, 0.5f,-0.5f, 1,0, 0, -0.5f,-0.5f,-0.5f, 1,1, 0,
        -0.5f,-0.5f, 0.5f, 0,1, 0,  0.5f,-0.5f, 0.5f, 1,1, 0,  0.5f, 0.5f, 0.5f, 1,0, 0,  0.5f, 0.5f, 0.5f, 1,0, 0, -0.5f, 0.5f, 0.5f, 0,0, 0, -0.5f,-0.5f, 0.5f, 0,1, 0,
        -0.5f, 0.5f, 0.5f, 1,0, 0, -0.5f, 0.5f,-0.5f, 0,0, 0, -0.5f,-0.5f,-0.5f, 0,1, 0, -0.5f,-0.5f,-0.5f, 0,1, 0, -0.5f,-0.5f, 0.5f, 1,1, 0, -0.5f, 0.5f, 0.5f, 1,0, 0,
         0.5f, 0.5f, 0.5f, 0,0, 0,  0.5f, 0.5f,-0.5f, 1,0, 0,  0.5f,-0.5f,-0.5f, 1,1, 0,  0.5f,-0.5f,-0.5f, 1,1, 0,  0.5f,-0.5f, 0.5f, 0,1, 0,  0.5f, 0.5f, 0.5f, 0,0, 0,
        -0.5f,-0.5f,-0.5f, 0,1, 2,  0.5f,-0.5f,-0.5f, 1,1, 2,  0.5f,-0.5f, 0.5f, 1,0, 2,  0.5f,-0.5f, 0.5f, 1,0, 2, -0.5f,-0.5f, 0.5f, 0,0, 2, -0.5f,-0.5f,-0.5f, 0,1, 2,
        -0.5f, 0.5f,-0.5f, 0,1, 1,  0.5f, 0.5f,-0.5f, 1,1, 1,  0.5f, 0.5f, 0.5f, 1,0, 1,  0.5f, 0.5f, 0.5f, 1,0, 1, -0.5f, 0.5f, 0.5f, 0,0, 1, -0.5f, 0.5f,-0.5f, 0,1, 1
    };
    /** Live table face order: BACK, FRONT, LEFT, RIGHT, BOTTOM, TOP. */
    private static final Face[] LIVE_FACES = {Face.NORTH, Face.SOUTH, Face.WEST, Face.EAST, Face.DOWN, Face.UP};

    @Test void aFullCubeReproducesEveryLiveTriangleWithItsWindingUvsAndFaceId() {
        float[] v = MeshBuilder.build(Models.draw(5, 0), 0, 0, 0);   // slot 0: atlas u = u / 16
        int n = MeshBuilder.FLOATS_PER_VERTEX;
        for (int t = 0; t < 12; t++) {
            Face face = LIVE_FACES[t / 2];
            boolean found = false;
            for (int b = 0; b < v.length / n / 3 && !found; b++) {
                for (int rot = 0; rot < 3 && !found; rot++) {
                    boolean all = true;
                    for (int k = 0; k < 3 && all; k++) {
                        int L = (t * 3 + k) * 6;
                        int B = (b * 3 + (k + rot) % 3) * n;
                        all = near(v[B], LIVE_CUBE[L]) && near(v[B + 1], LIVE_CUBE[L + 1])
                                && near(v[B + 2], LIVE_CUBE[L + 2])
                                && near(v[B + 3], LIVE_CUBE[L + 3] / 16f) && near(v[B + 4], LIVE_CUBE[L + 4])
                                && near(v[B + 5], LIVE_CUBE[L + 5])
                                && v[B + 6] == face.dx && v[B + 7] == face.dy && v[B + 8] == face.dz;
                    }
                    found = all;
                }
            }
            assertTrue(found, "live triangle " + t + " (" + face + ") missing or re-wound");
        }
    }

    @Test void everySideFaceStartsAtItsBottomLeftSeenFromOutside() {
        float[] v = MeshBuilder.build(Models.draw(5, 0), 0, 0, 0);
        for (Face face : new Face[] {Face.NORTH, Face.SOUTH, Face.WEST, Face.EAST}) {
            int f = faceStart(v, face);
            assertEquals(-0.5f, v[f + 1], 1e-6f, face + " y");
            assertEquals(0f, v[f + 3], 1e-6f, face + " u");
            assertEquals(1f, v[f + 4], 1e-6f, face + " v");
        }
    }

    @Test void eachFaceUsesItsOwnSlotAndFaceId() {
        float[] v = MeshBuilder.build(Models.draw(0, 0), 1, 0, 2);   // grass: side 1, top 0, bottom 2
        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX) {
            int slot, id;
            if (v[i + 7] > 0) { slot = 0; id = 1; }
            else if (v[i + 7] < 0) { slot = 2; id = 2; }
            else { slot = 1; id = 0; }
            assertTrue(v[i + 3] >= slot / 16f - 1e-6f && v[i + 3] <= (slot + 1) / 16f + 1e-6f);
            assertEquals(id, v[i + 5], 0f);
        }
    }

    /**
     * A null-crop box shows exactly the pixels a full cube would show at the same place. The
     * expected mapping per face is written from the live table: u, v in pixels as a function of
     * the vertex position in sixteenths (0..16 from the cell's min corner).
     */
    @Test void aNullCropBoxShowsTheFullCubePixelsAtItsLocationOnAllSixFaces() {
        BlockModel m = new BlockModel(List.of(BlockBox.of(2, 3, 4, 5, 6, 7)));
        float[] v = MeshBuilder.build(m, 0, 0, 0);
        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX) {
            float x = (v[i] + 0.5f) * 16, y = (v[i + 1] + 0.5f) * 16, z = (v[i + 2] + 0.5f) * 16;
            Face face = faceOf(v, i);
            float u, w;
            switch (face) {
                case SOUTH: u = x;      w = 16 - y; break;
                case NORTH: u = 16 - x; w = 16 - y; break;
                case WEST:  u = z;      w = 16 - y; break;
                case EAST:  u = 16 - z; w = 16 - y; break;
                default:    u = x;      w = 16 - z; break;   // UP and DOWN
            }
            assertEquals(u, v[i + 3] * 256, 1e-4f, face + " u at vertex " + i / MeshBuilder.FLOATS_PER_VERTEX);
            assertEquals(w, v[i + 4] * 16, 1e-4f, face + " v at vertex " + i / MeshBuilder.FLOATS_PER_VERTEX);
        }
        // And the explicit derived pixel ranges, face by face.
        assertRange(v, Face.SOUTH, 2, 7, 7, 13);
        assertRange(v, Face.NORTH, 9, 14, 7, 13);
        assertRange(v, Face.WEST, 4, 11, 7, 13);
        assertRange(v, Face.EAST, 5, 12, 7, 13);
        assertRange(v, Face.UP, 2, 7, 5, 12);
        assertRange(v, Face.DOWN, 2, 7, 5, 12);
        // Box positions: x 2..7, y 3..9, z 4..11 sixteenths.
        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX) {
            float x = (v[i] + 0.5f) * 16, y = (v[i + 1] + 0.5f) * 16, z = (v[i + 2] + 0.5f) * 16;
            assertTrue(near(x, 2) || near(x, 7));
            assertTrue(near(y, 3) || near(y, 9));
            assertTrue(near(z, 4) || near(z, 11));
        }
    }

    @Test void doorHalvesShowTheirOwnRowsOfTheDoorTexture() {
        // facing 0 (north): closed panel on the +z edge, box (0,0,13, 16,16,3)
        float[] lower = MeshBuilder.build(Models.draw(9, 0), Atlas.SLOT_DOOR, Atlas.SLOT_DOOR, Atlas.SLOT_DOOR);
        float[] upper = MeshBuilder.build(Models.draw(9, Models.DOOR_UPPER), Atlas.SLOT_DOOR, Atlas.SLOT_DOOR, Atlas.SLOT_DOOR);
        int s = Atlas.SLOT_DOOR * 16;
        for (Face f : new Face[] {Face.SOUTH, Face.NORTH}) {
            assertRange(lower, f, s, s + 16, 8, 16);
            assertRange(upper, f, s, s + 16, 0, 8);
        }
        // The door's lower half stands upright: the face's bottom edge shows row 16 (texture bottom).
        int f = faceStart(lower, Face.SOUTH);
        assertEquals(-0.5f, lower[f + 1], 1e-6f);
        assertEquals(1f, lower[f + 4], 1e-6f);
        // Null-crop top: the 3/16 strip a full cube's top shows over z 13..16.
        assertRange(lower, Face.UP, s, s + 16, 0, 3);
    }

    /**
     * Every door half, closed and open, at two facings: on all four side faces the texture is
     * 1 texel per sixteenth horizontally (u follows the full-cube mapping of the vertex position,
     * so the thin 3/16 edges show 3 columns, mirrored on BACK and RIGHT), and the rows are the
     * half's crop rows (lower 8..16, upper 0..8) on every side face.
     */
    @Test void doorSideFacesAreUnstretchedHorizontallyAndKeepTheirHalfsRowsOnAllFourSides() {
        int s = Atlas.SLOT_DOOR * 16;
        for (int facing = 0; facing < 2; facing++) {
            for (int open = 0; open < 2; open++) {
                for (int upper = 0; upper < 2; upper++) {
                    int meta = (facing << 2) | (upper * Models.DOOR_UPPER) | (open * Models.DOOR_OPEN);
                    float[] v = MeshBuilder.build(Models.draw(9, meta), Atlas.SLOT_DOOR, Atlas.SLOT_DOOR, Atlas.SLOT_DOOR);
                    BlockBox b = Models.draw(9, meta).boxes().get(0);
                    int r0 = upper == 1 ? 0 : 8, r1 = upper == 1 ? 8 : 16;
                    for (Face face : new Face[] {Face.NORTH, Face.SOUTH, Face.WEST, Face.EAST}) {
                        String what = "meta " + meta + " " + face;
                        int ext = (face == Face.NORTH || face == Face.SOUTH) ? b.w() : b.d();
                        float uMin = Float.MAX_VALUE, uMax = -Float.MAX_VALUE;
                        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX) {
                            if (faceOf(v, i) != face) continue;
                            float x = (v[i] + 0.5f) * 16, z = (v[i + 2] + 0.5f) * 16;
                            float u = face == Face.SOUTH ? x : face == Face.NORTH ? 16 - x
                                    : face == Face.WEST ? z : 16 - z;
                            float got = v[i + 3] * 256 - s;
                            assertEquals(u, got, 1e-4f, what + " u (full-cube mapping)");
                            uMin = Math.min(uMin, got); uMax = Math.max(uMax, got);
                        }
                        assertEquals(ext, uMax - uMin, 1e-4f, what + " texels per sixteenth != 1");
                        assertRange(v, face, s + (int) uMin, s + (int) uMax, r0, r1);
                    }
                }
            }
        }
    }

    @Test void closedSouthFacingLowerDoorShowsEdgeColumnsMirroredOnItsRightEdge() {
        // facing 2 (south): panel on the -z edge, box (0,0,0, 16,16,3), crop (0,8,16,16)
        float[] v = MeshBuilder.build(Models.draw(9, 2 << 2), Atlas.SLOT_DOOR, Atlas.SLOT_DOOR, Atlas.SLOT_DOOR);
        int s = Atlas.SLOT_DOOR * 16;
        assertRange(v, Face.WEST, s, s + 3, 8, 16);
        assertRange(v, Face.EAST, s + 13, s + 16, 8, 16);
        assertRange(v, Face.NORTH, s, s + 16, 8, 16);
        assertRange(v, Face.SOUTH, s, s + 16, 8, 16);
    }

    @Test void boxesAreConcatenatedAndAnEmptyModelGivesNoVertices() {
        BlockModel two = new BlockModel(List.of(BlockBox.of(0, 0, 0, 16, 8, 16), BlockBox.of(0, 8, 0, 8, 8, 8)));
        assertEquals(72 * MeshBuilder.FLOATS_PER_VERTEX, MeshBuilder.build(two, 0, 0, 0).length);
        assertEquals(0, MeshBuilder.build(Models.draw(BlockStore.AIR, 0), 0, 0, 0).length);
    }

    private static void assertRange(float[] v, Face face, int u0, int u1, int v0, int v1) {
        List<Float> us = new ArrayList<>(), vs = new ArrayList<>();
        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX) {
            if (faceOf(v, i) != face) continue;
            us.add(v[i + 3] * 256);
            vs.add(v[i + 4] * 16);
        }
        assertEquals(6, us.size(), face + " vertex count");
        assertEquals(u0, us.stream().min(Float::compare).get(), 1e-4f, face + " u0");
        assertEquals(u1, us.stream().max(Float::compare).get(), 1e-4f, face + " u1");
        assertEquals(v0, vs.stream().min(Float::compare).get(), 1e-4f, face + " v0");
        assertEquals(v1, vs.stream().max(Float::compare).get(), 1e-4f, face + " v1");
    }

    private static Face faceOf(float[] v, int i) {
        for (Face f : Face.VALUES)
            if (v[i + 6] == f.dx && v[i + 7] == f.dy && v[i + 8] == f.dz) return f;
        throw new AssertionError("bad normal at " + i);
    }

    private static boolean near(float a, float b) { return Math.abs(a - b) < 1e-5f; }
}
