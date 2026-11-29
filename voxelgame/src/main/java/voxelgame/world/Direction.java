package voxelgame.world;

/** The six block faces. {@code shade} is the fixed directional brightness used by the mesher. */
public enum Direction {
    EAST(1, 0, 0, 0.6f),
    WEST(-1, 0, 0, 0.6f),
    UP(0, 1, 0, 1.0f),
    DOWN(0, -1, 0, 0.5f),
    SOUTH(0, 0, 1, 0.8f),
    NORTH(0, 0, -1, 0.8f);

    public static final Direction[] VALUES = values();

    public final int dx, dy, dz;
    public final float shade;

    Direction(int dx, int dy, int dz, float shade) {
        this.dx = dx; this.dy = dy; this.dz = dz; this.shade = shade;
    }
}
