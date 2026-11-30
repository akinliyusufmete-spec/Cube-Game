package voxelgame.core;

/** Integer cell coordinates in the voxel grid; used as the {@link BlockStore} map key. */
public record Cell(int x, int y, int z) {}
