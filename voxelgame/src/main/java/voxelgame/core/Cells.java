package voxelgame.core;

/**
 * Cell maths for the voxel grid. Block centres sit on integer coordinates and each
 * cell spans +/-0.5 around its centre, so cell = floor(pos + 0.5).
 */
public final class Cells {
    private Cells() {}

    /** The cell containing the world coordinate {@code p}. */
    public static int cellOf(float p) {
        return (int) Math.floor(p + 0.5f);
    }

    /** The lowest world coordinate (min corner) of {@code cell} along one axis. */
    public static float minOf(int cell) {
        return cell - 0.5f;
    }
}
