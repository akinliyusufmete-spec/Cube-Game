package voxelgame.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockStoreTest {
    @Test void absentCellsAreAirNotBlockZero() {
        BlockStore s = new BlockStore();
        assertEquals(BlockStore.AIR, s.id(0, 0, 0));
        assertTrue(s.isAir(0, 0, 0));
        s.set(0, 0, 0, 0, 0);                 // id 0 is Grass, a real block
        assertFalse(s.isAir(0, 0, 0));
        assertEquals(0, s.id(0, 0, 0));
    }

    @Test void storesIdAndMetaAtNegativeCoordinates() {
        BlockStore s = new BlockStore();
        s.set(-3, -2, -9, 9, 6);
        assertEquals(9, s.id(-3, -2, -9));
        assertEquals(6, s.meta(-3, -2, -9));
        s.remove(-3, -2, -9);
        assertEquals(BlockStore.AIR, s.id(-3, -2, -9));
        assertEquals(0, s.meta(-3, -2, -9));
    }

    @Test void boundsCoverEveryCellEverSetAndDoNotShrink() {
        BlockStore s = new BlockStore();
        assertTrue(s.isEmpty());
        s.set(-8, -2, 7, 0, 0);
        s.set(4, 11, -1, 5, 0);
        assertEquals(-8, s.minX()); assertEquals(4, s.maxX());
        assertEquals(-2, s.minY()); assertEquals(11, s.maxY());
        assertEquals(-1, s.minZ()); assertEquals(7, s.maxZ());
        s.remove(4, 11, -1);
        assertEquals(11, s.maxY());           // bounds never shrink
        assertEquals(1, s.size());
    }
}
