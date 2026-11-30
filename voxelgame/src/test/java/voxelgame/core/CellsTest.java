package voxelgame.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CellsTest {
    @Test void cellOfRoundsHalvesUpAndHandlesNegatives() {
        assertEquals(0, Cells.cellOf(0.0f));
        assertEquals(0, Cells.cellOf(0.49f));
        assertEquals(1, Cells.cellOf(0.5f));
        assertEquals(0, Cells.cellOf(-0.4f));
        assertEquals(-1, Cells.cellOf(-0.6f));
        assertEquals(-1, Cells.cellOf(-1.5f));
        assertEquals(-2, Cells.cellOf(-1.6f));
        assertEquals(8, Cells.cellOf(7.5f));
    }

    @Test void minOfIsHalfBelowTheCentre() {
        assertEquals(-2.5f, Cells.minOf(-2), 1e-6f);
        assertEquals(6.5f, Cells.minOf(7), 1e-6f);
    }
}
