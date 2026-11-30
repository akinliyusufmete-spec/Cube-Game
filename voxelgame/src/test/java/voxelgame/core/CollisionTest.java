package voxelgame.core;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import voxelgame.physics.AABB;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CollisionTest {
    private static AABB region(float x, float y, float z, float r) {
        return new AABB(x - r, y - r, z - r, x + r, y + r, z + r);
    }

    @Test void fullBlockContributesItsWholeCell() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        List<AABB> pool = new ArrayList<>();
        assertEquals(1, Collision.collect(s, region(0, 0, 0, 0.6f), pool, 0));
        assertEquals(-0.5f, pool.get(0).minX, 1e-6f);
        assertEquals(0.5f, pool.get(0).maxY, 1e-6f);
    }

    @Test void torchesContributeNothing() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        assertEquals(0, Collision.collect(s, region(0, 0, 0, 0.6f), new ArrayList<>(), 0));
    }

    @Test void doorContributesOnlyItsThinPanel() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 9, 2 << 2);
        List<AABB> pool = new ArrayList<>();
        assertEquals(1, Collision.collect(s, region(0, 0, 0, 0.6f), pool, 0));
        assertEquals(3 / 16f, pool.get(0).maxZ - pool.get(0).minZ, 1e-5f);
    }

    @Test void distantBlocksAreNotCollected() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        s.set(9, 0, 0, 5, 0);
        assertEquals(1, Collision.collect(s, region(0, 0, 0, 0.6f), new ArrayList<>(), 0));
    }
}
