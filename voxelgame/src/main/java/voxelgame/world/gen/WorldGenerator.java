package voxelgame.world.gen;

import voxelgame.world.World;

/** Pluggable terrain source; swap the implementation to change the world. */
public interface WorldGenerator {
    void generate(World world);
}
