package voxelgame.core;

/**
 * Turns a {@link BlockModel} into triangles with texture coordinates already in atlas space.
 *
 * <p>Vertex layout ({@link #FLOATS_PER_VERTEX} floats): {@code x, y, z, u, v, face, nx, ny, nz}.
 * Positions are cell-centred (the cell spans +-0.5, a box with {@code oy = 0} stands on
 * y = -0.5). {@code u, v} are atlas coordinates: {@code U = (slot * 16 + u_px) / 256},
 * {@code V = v_px / 16}, with v = 0 at the top of a texture. {@code face} is 0 for sides, 1 for
 * top, 2 for bottom. {@code nx, ny, nz} is the outward face normal.
 *
 * <p>Each face's vertex order, winding and canonical (u, v) corners come from the corrected live
 * cube table in {@code VoxelEngine}: side faces have v = 0 at their top edge and u running
 * left-to-right as seen from outside, so textures stand upright and unmirrored. Within a face the
 * triangles are only rotated (never re-wound) so that each side face starts at its bottom-left.
 *
 * <p>The canonical corners are interpolation weights into the face's pixel rectangle: the box's
 * explicit crop if it has one, otherwise the rectangle a full cube would show at the box's
 * location ({@link #derivedCrop}), so a small box shows a small, unstretched part of the texture.
 * An explicit side crop's columns are used only on side faces as wide as the crop; narrower or
 * wider side faces keep the crop's rows but derive their columns ({@link #sideCrop}).
 */
public final class MeshBuilder {
    private MeshBuilder() {}

    public static final int FLOATS_PER_VERTEX = 9;
    private static final int VERTS_PER_BOX = 36;

    private static final int SIDE = 0, TOP = 1, BOTTOM = 2;

    /** Faces in the live table's order: BACK, FRONT, LEFT, RIGHT, BOTTOM, TOP. */
    private static final Face[] FACES = {Face.NORTH, Face.SOUTH, Face.WEST, Face.EAST, Face.DOWN, Face.UP};

    /**
     * Per face, six vertices of {cx, cy, cz, cu, cv}: corner selectors (0 = box min, 1 = box max)
     * and canonical texture weights, copied from the live cube table.
     */
    private static final int[][][] CORNERS = {
        // BACK (-Z; seen from outside, right is -X). Live first triangle rotated to start bottom-left.
        {{1,0,0, 0,1}, {1,1,0, 0,0}, {0,0,0, 1,1},   {1,1,0, 0,0}, {0,1,0, 1,0}, {0,0,0, 1,1}},
        // FRONT (+Z; right is +X)
        {{0,0,1, 0,1}, {1,0,1, 1,1}, {1,1,1, 1,0},   {1,1,1, 1,0}, {0,1,1, 0,0}, {0,0,1, 0,1}},
        // LEFT (-X; right is +Z). Live first triangle rotated to start bottom-left.
        {{0,0,0, 0,1}, {0,1,1, 1,0}, {0,1,0, 0,0},   {0,0,0, 0,1}, {0,0,1, 1,1}, {0,1,1, 1,0}},
        // RIGHT (+X; right is -Z). Live triangles swapped, second rotated to start bottom-left.
        {{1,0,1, 0,1}, {1,1,1, 0,0}, {1,0,0, 1,1},   {1,1,1, 0,0}, {1,1,0, 1,0}, {1,0,0, 1,1}},
        // BOTTOM
        {{0,0,0, 0,1}, {1,0,0, 1,1}, {1,0,1, 1,0},   {1,0,1, 1,0}, {0,0,1, 0,0}, {0,0,0, 0,1}},
        // TOP
        {{0,1,0, 0,1}, {1,1,0, 1,1}, {1,1,1, 1,0},   {1,1,1, 1,0}, {0,1,1, 0,0}, {0,1,0, 0,1}},
    };

    /** Builds all boxes of {@code model}; side faces use {@code texSide}, and so on. */
    public static float[] build(BlockModel model, int texSide, int texTop, int texBottom) {
        float[] out = new float[model.boxes().size() * VERTS_PER_BOX * FLOATS_PER_VERTEX];
        int p = 0;
        for (BlockBox b : model.boxes()) {
            for (int f = 0; f < FACES.length; f++) {
                Face face = FACES[f];
                int kind = face == Face.UP ? TOP : face == Face.DOWN ? BOTTOM : SIDE;
                int slot = kind == TOP ? texTop : kind == BOTTOM ? texBottom : texSide;
                PixelRect explicit = kind == TOP ? b.topCrop() : kind == BOTTOM ? b.bottomCrop() : b.sideCrop();
                PixelRect crop = explicit == null ? derivedCrop(b, face)
                        : kind == SIDE ? sideCrop(b, face, explicit) : explicit;
                for (int[] c : CORNERS[f]) {
                    out[p++] = (c[0] == 0 ? b.ox() : b.ox() + b.w()) / 16f - 0.5f;
                    out[p++] = (c[1] == 0 ? b.oy() : b.oy() + b.h()) / 16f - 0.5f;
                    out[p++] = (c[2] == 0 ? b.oz() : b.oz() + b.d()) / 16f - 0.5f;
                    float uPx = c[3] == 0 ? crop.u0() : crop.u1();
                    float vPx = c[4] == 0 ? crop.v0() : crop.v1();
                    out[p++] = (slot * Atlas.SLOT_PX + uPx) / Atlas.WIDTH_PX;
                    out[p++] = vPx / Atlas.SLOT_PX;
                    out[p++] = kind;
                    out[p++] = face.dx;
                    out[p++] = face.dy;
                    out[p++] = face.dz;
                }
            }
        }
        return out;
    }

    /**
     * An explicit side crop on side face {@code face}. Its rows apply to every side face; its
     * columns only where the face's width in sixteenths equals the crop width. Other side faces
     * (e.g. a door panel's thin edges) take their columns from the full-cube mapping, so they
     * stay one texel per sixteenth instead of squeezing the whole crop.
     */
    private static PixelRect sideCrop(BlockBox b, Face face, PixelRect crop) {
        int width = (face == Face.NORTH || face == Face.SOUTH) ? b.w() : b.d();
        if (width == crop.u1() - crop.u0()) return crop;
        PixelRect d = derivedCrop(b, face);
        return new PixelRect(d.u0(), crop.v0(), d.u1(), crop.v1());
    }

    /**
     * The pixels a full cube shows on {@code face} over the box's extent, read off the live table:
     * on BACK and RIGHT u grows toward -x / -z, on TOP and BOTTOM v grows toward -z.
     */
    static PixelRect derivedCrop(BlockBox b, Face face) {
        int x0 = b.ox(), x1 = b.ox() + b.w();
        int y0 = b.oy(), y1 = b.oy() + b.h();
        int z0 = b.oz(), z1 = b.oz() + b.d();
        switch (face) {
            case SOUTH: return new PixelRect(x0, 16 - y1, x1, 16 - y0);
            case NORTH: return new PixelRect(16 - x1, 16 - y1, 16 - x0, 16 - y0);
            case WEST:  return new PixelRect(z0, 16 - y1, z1, 16 - y0);
            case EAST:  return new PixelRect(16 - z1, 16 - y1, 16 - z0, 16 - y0);
            default:    return new PixelRect(x0, 16 - z1, x1, 16 - z0);   // UP, DOWN
        }
    }
}
