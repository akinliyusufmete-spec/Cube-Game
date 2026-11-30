package voxelgame.core;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LightGridTest {
    @Test void lightReachesEightCellsAndStopsAtNine() {        // scenario 6
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(9, g.level(0, 0, 0));
        assertEquals(8, g.level(1, 0, 0));
        assertEquals(1, g.level(8, 0, 0));
        assertEquals(0, g.level(9, 0, 0));
    }
    @Test void lightBendsAroundACornerLosingStrengthAlongThePath() {   // scenario 6
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        s.set(1, 0, 0, 5, 0);                                   // stone directly in the way
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(0, g.level(1, 0, 0));                      // the stone itself is unlit
        assertEquals(5, g.level(2, 0, 0));                      // (0,1,0) (1,1,0) (2,1,0) (2,0,0) = 4 steps, not 1
    }
    @Test void aSingleBlockWallStopsTheLight() {                // scenario 7, anti-goal 1
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        for (int y = -4; y <= 4; y++) for (int z = -4; z <= 4; z++) s.set(1, y, z, 5, 0);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(0, g.level(1, 0, 0), "the wall cell itself is unlit");
        assertEquals(0, g.level(2, 0, 0), "and nothing leaks past it");
    }
    @Test void seeThroughBlocksDoNotStopLight() {
        assertFalse(LightGrid.blocksLight(7));                  // glass
        assertFalse(LightGrid.blocksLight(6));                  // leaves
        assertFalse(LightGrid.blocksLight(9));                  // door
        assertFalse(LightGrid.blocksLight(8));                  // torch
        assertTrue(LightGrid.blocksLight(5));                   // stone
        assertTrue(LightGrid.blocksLight(0));                   // grass
        assertFalse(LightGrid.blocksLight(BlockStore.AIR));     // air must not fall back to Grass
    }
    @Test void overlappingTorchesTakeTheMaximumNotTheSum() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        s.set(2, 0, 0, 8, Models.TORCH_FLOOR);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(8, g.level(1, 0, 0));                      // not 8 + 8
    }
    @Test void buildingOutsideTheGridGrowsIt() {                // Review Focus 3
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        s.set(60, 40, -70, 8, Models.TORCH_FLOOR);
        g.rebuild(s);                                           // must not throw
        assertEquals(9, g.level(60, 40, -70));
        assertEquals(9, g.level(0, 0, 0));
    }
    @Test void anEmptyWorldIsEntirelyUnlit() {
        LightGrid g = new LightGrid();
        g.rebuild(new BlockStore());
        assertEquals(0, g.level(0, 0, 0));
    }
    @Test void brightnessStartsAtTheAmbientBaseAndAddsWarmLight() {
        assertArrayEquals(new float[]{0.7f, 0.7f, 0.7f}, g().brightness(0), 1e-5f);
        float[] lit = g().brightness(9);
        assertEquals(0.7f + 0.45f, lit[0], 1e-5f);
        assertEquals(0.7f + 0.45f * 0.82f, lit[1], 1e-5f);
        assertEquals(0.7f + 0.45f * 0.55f, lit[2], 1e-5f);
        float[] mid = g().brightness(3);                        // ease(1/3) = 1/9
        assertEquals(0.7f + 0.45f * (1 / 9f), mid[0], 1e-5f);
    }
    private static LightGrid g() { LightGrid g = new LightGrid(); g.rebuild(new BlockStore()); return g; }

    // ---- additions beyond the brief: grid geometry and the byte buffer Task 12 uploads ----

    @Test void gridSpansTheStoreBoundsPlusANineCellMargin() {
        BlockStore s = new BlockStore();
        s.set(2, 3, 4, 8, Models.TORCH_FLOOR);
        s.set(5, 3, 10, 5, 0);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(2 - 9, g.originX());
        assertEquals(3 - 9, g.originY());
        assertEquals(4 - 9, g.originZ());
        assertEquals(4 + 18, g.sizeX());
        assertEquals(1 + 18, g.sizeY());
        assertEquals(7 + 18, g.sizeZ());
        assertEquals(g.sizeX() * g.sizeY() * g.sizeZ(), g.data().length);
    }
    @Test void aTorchAtTheEdgeOfTheBuildStillLightsEightCellsOutwardInsideTheGrid() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        s.set(10, 0, 0, 5, 0);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(1, g.level(-8, 0, 0));
        assertEquals(1, g.level(0, -8, 0));
        assertEquals(1, g.level(0, 0, -8));
        assertEquals(0, g.level(-9, 0, 0));
    }
    @Test void levelIsZeroOutsideTheGrid() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(0, g.level(g.originX() - 1, 0, 0));
        assertEquals(0, g.level(g.originX() + g.sizeX(), 0, 0));
        assertEquals(0, g.level(0, g.originY() - 1, 0));
        assertEquals(0, g.level(0, g.originY() + g.sizeY(), 0));
        assertEquals(0, g.level(0, 0, g.originZ() - 1));
        assertEquals(0, g.level(0, 0, g.originZ() + g.sizeZ()));
        assertEquals(0, new LightGrid().level(3, 3, 3));        // before any rebuild
    }
    @Test void dataHoldsLevelScaledToAByteInXThenZThenYOrder() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        byte[] d = g.data();
        assertEquals((byte) 255, d[index(g, 0, 0, 0)]);                         // level 9
        assertEquals((byte) Math.round(8 * 255 / 9f), d[index(g, 1, 0, 0)]);    // level 8
        assertEquals((byte) Math.round(1 * 255 / 9f), d[index(g, 8, 0, 0)]);    // level 1
        assertEquals(0, d[index(g, 9, 0, 0)]);                                  // level 0
        assertEquals((byte) Math.round(8 * 255 / 9f), d[index(g, 0, 1, 0)]);    // y neighbour
        assertEquals((byte) Math.round(8 * 255 / 9f), d[index(g, 0, 0, 1)]);    // z neighbour
        assertEquals(0, d[0]);                                                  // far corner
    }
    @Test void anEmptyWorldHasATinyValidGrid() {
        LightGrid g = new LightGrid();
        g.rebuild(new BlockStore());
        assertEquals(1, g.sizeX());
        assertEquals(1, g.sizeY());
        assertEquals(1, g.sizeZ());
        assertEquals(1, g.data().length);
        assertEquals(0, g.data()[0]);
    }
    @Test void aNeverBuiltGridIsAlsoTinyAndValid() {
        LightGrid g = new LightGrid();
        assertEquals(1, g.sizeX());
        assertEquals(1, g.data().length);
    }
    @Test void removingTheTorchAndRebuildingClearsTheLight() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        s.set(3, 0, 0, 5, 0);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(9, g.level(0, 0, 0));
        s.remove(0, 0, 0);
        g.rebuild(s);                                           // same size: arrays are re-filled
        assertEquals(0, g.level(0, 0, 0));
        assertEquals(0, g.level(1, 0, 0));
        for (byte b : g.data()) assertEquals(0, b);
    }
    @Test void aRebuildAfterShrinkingTheLightedAreaDoesNotKeepStaleLevels() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        s.set(2, 0, 0, 5, 0);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(8, g.level(1, 0, 0));
        s.set(0, 0, 0, 5, 0);                                   // torch replaced by stone, same bounds
        g.rebuild(s);
        assertEquals(0, g.level(1, 0, 0));
    }
    @Test void glassDoesNotStopLightButStoneDoes() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        for (int y = -4; y <= 4; y++) for (int z = -4; z <= 4; z++) s.set(1, y, z, 7, 0);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(8, g.level(1, 0, 0));                      // glass cells are lit
        assertEquals(7, g.level(2, 0, 0));                      // and let it through
    }
    @Test void theBlockASupportingTorchSitsOnIsUnlitButTheAirAboveIsLit() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        s.set(0, -1, 0, 5, 0);                                  // the torch's support
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(0, g.level(0, -1, 0));                     // support block is unlit
        assertEquals(8, g.level(0, 1, 0));
    }
    @Test void brightnessTableCoversEveryLevelAndClampsOutOfRangeInputs() {
        LightGrid g = g();
        for (int l = 0; l <= 9; l++) {
            float e = (l / 9f) * (l / 9f);
            float[] b = g.brightness(l);
            assertEquals(0.7f + 0.45f * e, b[0], 1e-5f);
            assertEquals(0.7f + 0.45f * e * 0.82f, b[1], 1e-5f);
            assertEquals(0.7f + 0.45f * e * 0.55f, b[2], 1e-5f);
        }
        assertArrayEquals(g.brightness(0), g.brightness(-3), 0f);
        assertArrayEquals(g.brightness(9), g.brightness(12), 0f);
    }

    @Test void matchesAnIndependentRelaxationOnARandomBuild() {
        Random rnd = new Random(12345);
        BlockStore s = new BlockStore();
        int[] ids = {5, 0, 7, 6, 8, 9};
        for (int i = 0; i < 260; i++) {
            int id = ids[rnd.nextInt(ids.length)];
            s.set(rnd.nextInt(14) - 3, rnd.nextInt(7) - 2, rnd.nextInt(14) - 5, id, id == 8 ? Models.TORCH_FLOOR : 0);
        }
        LightGrid g = new LightGrid();
        g.rebuild(s);
        // Reference: relax every cell towards (max neighbour level - 1) until nothing changes.
        Map<Cell, Integer> ref = new HashMap<>();
        for (Cell c : s.cells()) if (s.id(c.x(), c.y(), c.z()) == 8) ref.put(c, 9);
        int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<Cell, Integer> e : new HashMap<>(ref).entrySet()) {
                Cell c = e.getKey();
                if (e.getValue() < 2) continue;
                for (int[] v : d) {
                    int nx = c.x() + v[0], ny = c.y() + v[1], nz = c.z() + v[2];
                    if (LightGrid.blocksLight(s.id(nx, ny, nz))) continue;
                    Cell n = new Cell(nx, ny, nz);
                    if (ref.getOrDefault(n, 0) < e.getValue() - 1) { ref.put(n, e.getValue() - 1); changed = true; }
                }
            }
        }
        for (int x = g.originX() - 2; x < g.originX() + g.sizeX() + 2; x++)
            for (int y = g.originY() - 2; y < g.originY() + g.sizeY() + 2; y++)
                for (int z = g.originZ() - 2; z < g.originZ() + g.sizeZ() + 2; z++)
                    assertEquals(ref.getOrDefault(new Cell(x, y, z), 0), g.level(x, y, z), x + "," + y + "," + z);
    }

    private static int index(LightGrid g, int cx, int cy, int cz) {
        int x = cx - g.originX(), y = cy - g.originY(), z = cz - g.originZ();
        return (y * g.sizeZ() + z) * g.sizeX() + x;
    }
}
