package voxelgame.core;

/** The six axis-aligned faces of a cell, each with its outward unit normal. */
public enum Face {
    EAST(1, 0, 0), WEST(-1, 0, 0), UP(0, 1, 0), DOWN(0, -1, 0), SOUTH(0, 0, 1), NORTH(0, 0, -1);

    /** Cached {@link #values()} so hot loops do not clone the array each call. */
    public static final Face[] VALUES = values();

    public final int dx, dy, dz;

    Face(int dx, int dy, int dz) {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
    }

    public Face opposite() {
        switch (this) {
            case EAST: return WEST;
            case WEST: return EAST;
            case UP: return DOWN;
            case DOWN: return UP;
            case SOUTH: return NORTH;
            default: return SOUTH;
        }
    }
}
