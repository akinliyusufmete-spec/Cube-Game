package voxelgame.core;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TorchesTest {
    @Test void clickedFaceChoosesFloorOrWallMeta() {          // scenario 8
        assertEquals(Models.TORCH_FLOOR, Torches.metaFor(Face.UP));
        assertEquals(Models.TORCH_WALL_EAST, Torches.metaFor(Face.EAST));
        assertEquals(Models.TORCH_WALL_NORTH, Torches.metaFor(Face.NORTH));
        assertEquals(-1, Torches.metaFor(Face.DOWN));
    }
    @Test void torchesAttachOnlyToOpaqueFullBlocks() {        // Review Focus (spec 8.3)
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);                                  // stone
        s.set(1, 0, 0, 7, 0);                                  // glass
        s.set(2, 0, 0, 6, 0);                                  // leaves
        s.set(3, 0, 0, 9, 0);                                  // door
        s.set(4, 0, 0, 8, Models.TORCH_FLOOR);                 // torch
        assertTrue(Torches.canAttach(s, 0, 0, 0));
        assertFalse(Torches.canAttach(s, 1, 0, 0));
        assertFalse(Torches.canAttach(s, 2, 0, 0));
        assertFalse(Torches.canAttach(s, 3, 0, 0));
        assertFalse(Torches.canAttach(s, 4, 0, 0));
        assertFalse(Torches.canAttach(s, 5, 0, 0));            // air
    }
    @Test void supportCellIsBelowAFloorTorchAndBehindAWallTorch() {
        int[] out = new int[3];
        Torches.supportCell(2, 3, 4, Models.TORCH_FLOOR, out);
        assertArrayEquals(new int[]{2, 2, 4}, out);
        Torches.supportCell(2, 3, 4, Models.TORCH_WALL_EAST, out);
        assertArrayEquals(new int[]{1, 3, 4}, out);            // wall on the -x side
    }
    @Test void breakingOneBlockCollectsEveryTorchItSupports() {   // Review Focus 2
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        s.set(0, 1, 0, 8, Models.TORCH_FLOOR);
        s.set(1, 0, 0, 8, Models.TORCH_WALL_EAST);
        s.set(-1, 0, 0, 8, Models.TORCH_WALL_WEST);
        s.set(0, 0, 1, 8, Models.TORCH_WALL_SOUTH);
        s.set(0, 0, -1, 8, Models.TORCH_WALL_NORTH);
        List<Cell> out = new ArrayList<>();
        Torches.collectDependents(s, 0, 0, 0, out);
        assertEquals(5, out.size());
    }
    @Test void aTorchOnAnotherBlockIsNotCollected() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        s.set(5, 1, 0, 8, Models.TORCH_FLOOR);
        List<Cell> out = new ArrayList<>();
        Torches.collectDependents(s, 0, 0, 0, out);
        assertTrue(out.isEmpty());
    }
    @Test void neighbouringTorchesHangingOnOtherBlocksAreNotCollected() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);                                  // block A, the one broken
        s.set(0, 1, 0, 8, Models.TORCH_WALL_EAST);             // above A, but its wall is (-1,1,0)
        s.set(1, 0, 0, 8, Models.TORCH_FLOOR);                 // beside A, but stands on (1,-1,0)
        s.set(0, 0, 1, 8, Models.TORCH_WALL_NORTH);            // beside A, but its wall is (0,0,2)
        s.set(-1, 0, 0, 8, Models.TORCH_WALL_WEST);            // hangs on A (wall at +x)
        s.set(0, 0, -1, 8, Models.TORCH_WALL_NORTH);           // hangs on A (wall at +z)
        List<Cell> out = new ArrayList<>();
        Torches.collectDependents(s, 0, 0, 0, out);
        assertEquals(2, out.size(), out.toString());
        assertTrue(out.contains(new Cell(-1, 0, 0)), out.toString());
        assertTrue(out.contains(new Cell(0, 0, -1)), out.toString());
    }
}
