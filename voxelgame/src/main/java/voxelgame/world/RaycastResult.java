package voxelgame.world;

/** A block hit. {@code face} is null when the ray started inside the block. */
public record RaycastResult(int x, int y, int z, Direction face, float distance) {
    public int adjacentX() { return face == null ? x : x + face.dx; }
    public int adjacentY() { return face == null ? y : y + face.dy; }
    public int adjacentZ() { return face == null ? z : z + face.dz; }
}
