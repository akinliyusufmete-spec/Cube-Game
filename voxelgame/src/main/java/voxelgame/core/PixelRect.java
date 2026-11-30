package voxelgame.core;

/**
 * A rectangle of texture pixels, half-open: columns {@code u0..u1-1}, rows {@code v0..v1-1},
 * with v measured from the texture's top.
 */
public record PixelRect(int u0, int v0, int u1, int v1) {}
