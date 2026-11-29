package voxelgame.world.gen;

import voxelgame.world.Blocks;
import voxelgame.world.World;

/** The original starting area: a 16x16 grass platform. */
public final class FlatPlatformGenerator implements WorldGenerator {
    @Override
    public void generate(World world) {
        for (int x = -8; x < 8; x++)
            for (int z = -8; z < 8; z++)
                world.setBlock(x, -2, z, Blocks.GRASS.id, 0);
    }
}
