package voxelgame.core;

/**
 * Where a ray struck a block shape.
 *
 * @param x        hit cell
 * @param y        hit cell
 * @param z        hit cell
 * @param face     the face of the shape the ray entered through, or {@code null} when the ray
 *                 began inside the shape (then {@code distance} is 0)
 * @param distance world-space distance from the ray origin to the entry point
 */
public record RayHit(int x, int y, int z, Face face, float distance) {
    /** The cell on the other side of the hit face; the hit cell itself when {@code face} is null. */
    public int adjX() { return face == null ? x : x + face.dx; }

    public int adjY() { return face == null ? y : y + face.dy; }

    public int adjZ() { return face == null ? z : z + face.dz; }
}
