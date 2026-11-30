package voxelgame.core;

/**
 * One box of a block model, measured in 1/16 units from the cell's min (bottom-left-back)
 * corner. {@code collides} says whether the box takes part in collision. The crops pick the
 * texture pixels used for the side, top and bottom faces; null means the whole texture.
 */
public record BlockBox(int ox, int oy, int oz, int w, int h, int d, boolean collides,
                       PixelRect sideCrop, PixelRect topCrop, PixelRect bottomCrop) {

    /** A colliding box with no texture crops. */
    public static BlockBox of(int ox, int oy, int oz, int w, int h, int d) {
        return new BlockBox(ox, oy, oz, w, h, d, true, null, null, null);
    }
}
