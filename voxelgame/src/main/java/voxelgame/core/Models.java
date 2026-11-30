package voxelgame.core;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;

/**
 * Block shapes for drawing, selection and collision, keyed by block id and meta. Every lookup
 * returns a shared, precomputed, immutable instance so it is safe on hot paths.
 *
 * <p>Ids below 0 (including {@link BlockStore#AIR}) have no boxes. Ids 8 (Torch) and 9 (Door)
 * have their own shapes; every other id is a full cube.
 */
public final class Models {
    private Models() {}

    public static final int TORCH_ID = 8;
    public static final int DOOR_ID = 9;

    /**
     * Torch metas. A wall meta names the direction from the supporting block toward the torch
     * cell: {@code TORCH_WALL_EAST} has its wall on the torch's -x side and leans toward +x.
     */
    public static final int TORCH_FLOOR = 0;
    public static final int TORCH_WALL_EAST = 1;
    public static final int TORCH_WALL_WEST = 2;
    public static final int TORCH_WALL_SOUTH = 3;
    public static final int TORCH_WALL_NORTH = 4;

    /**
     * Door meta bits. Bits 2-3 hold the facing, the direction the placer was looking
     * (0 = N/-z, 1 = E/+x, 2 = S/+z, 3 = W/-x).
     */
    public static final int DOOR_OPEN = 1;
    public static final int DOOR_UPPER = 2;

    public static int doorFacing(int meta) { return (meta >> 2) & 3; }
    public static boolean doorOpen(int meta) { return (meta & DOOR_OPEN) != 0; }
    public static boolean doorUpper(int meta) { return (meta & DOOR_UPPER) != 0; }

    /** Wall torches lean 25 degrees; their base centre is 3.25/16 above the cell bottom. */
    private static final float TORCH_LEAN_RAD = (float) Math.toRadians(25.0);
    private static final float TORCH_BASE_Y = 3.25f / 16f;
    /**
     * Pivot (torch base centre) offset along the outward axis, in cell-centred space. After the
     * lean (rotateX(+25 deg)) the torch's back-bottom edge, at local (y = 0, z = -1/16), moves to
     * z = -cos(25 deg)/16 (and up by sin(25 deg)/16), and it is the hindmost point of the torch
     * because the back face slopes forward as it rises. Putting that edge on the wall plane
     * z = -0.5 gives pivotZ = -0.5 + cos(25 deg)/16, about -0.4434.
     */
    private static final float TORCH_PIVOT_Z = -0.5f + (float) Math.cos(TORCH_LEAN_RAD) / 16f;

    private static final BlockModel EMPTY = new BlockModel(List.of());
    private static final BlockModel FULL_CUBE = new BlockModel(List.of(BlockBox.of(0, 0, 0, 16, 16, 16)));

    /** Upright torch: cols 7-8, rows 4-13 of its texture; flame on top, stick at the bottom. */
    private static final BlockBox TORCH_BOX = new BlockBox(7, 0, 7, 2, 10, 2, false,
            new PixelRect(7, 4, 9, 14), new PixelRect(7, 4, 9, 6), new PixelRect(7, 12, 9, 14));
    private static final BlockModel TORCH_MODEL = new BlockModel(List.of(TORCH_BOX));

    /**
     * Wall-torch selection boxes, indexed by meta. A 10/16 torch at 25 degrees rises
     * 10*cos25 ~ 9.06 from its 3/16 base (box 3..13) and reaches 10*sin25 ~ 4.2 out, plus 2/16
     * thickness (box 0..6 from the wall along the outward axis).
     */
    private static final List<List<BlockBox>> TORCH_SELECTION = List.of(
            List.of(TORCH_BOX),
            List.of(torchSel(0, 3, 7, 6, 10, 2)),    // EAST: wall at -x
            List.of(torchSel(10, 3, 7, 6, 10, 2)),   // WEST: wall at +x
            List.of(torchSel(7, 3, 0, 2, 10, 6)),    // SOUTH: wall at -z
            List.of(torchSel(7, 3, 10, 2, 10, 6)));  // NORTH: wall at +z

    /** Y rotation taking local +z to the outward direction, indexed by wall meta. */
    private static final float[] TORCH_YAW = {
            0f, (float) Math.toRadians(90), (float) Math.toRadians(-90), 0f, (float) Math.toRadians(180)};

    private static final PixelRect DOOR_LOWER_CROP = new PixelRect(0, 8, 16, 16);
    private static final PixelRect DOOR_UPPER_CROP = new PixelRect(0, 0, 16, 8);
    /** Door models indexed by the low four meta bits (open, upper, facing). */
    private static final BlockModel[] DOOR_MODELS = new BlockModel[16];

    static {
        for (int meta = 0; meta < 16; meta++) {
            int closedSide = (doorFacing(meta) + 2) & 3;
            int side = doorOpen(meta) ? (closedSide + 1) & 3 : closedSide;
            PixelRect crop = doorUpper(meta) ? DOOR_UPPER_CROP : DOOR_LOWER_CROP;
            DOOR_MODELS[meta] = new BlockModel(List.of(doorPanel(side, crop)));
        }
    }

    private static BlockBox torchSel(int ox, int oy, int oz, int w, int h, int d) {
        return new BlockBox(ox, oy, oz, w, h, d, false, null, null, null);
    }

    /** A 3/16-thick full-height panel on cell edge {@code side} (0 = N/-z, 1 = E/+x, 2 = S/+z, 3 = W/-x). */
    private static BlockBox doorPanel(int side, PixelRect crop) {
        switch (side) {
            case 0: return new BlockBox(0, 0, 0, 16, 16, 3, true, crop, null, null);
            case 1: return new BlockBox(13, 0, 0, 3, 16, 16, true, crop, null, null);
            case 2: return new BlockBox(0, 0, 13, 16, 16, 3, true, crop, null, null);
            default: return new BlockBox(0, 0, 0, 3, 16, 16, true, crop, null, null);
        }
    }

    private static boolean isWallTorch(int id, int meta) {
        return id == TORCH_ID && meta >= TORCH_WALL_EAST && meta <= TORCH_WALL_NORTH;
    }

    /** The boxes to draw. Torch boxes are upright; wall torches get their lean from {@link #applyTransform}. */
    public static BlockModel draw(int id, int meta) {
        if (id < 0) return EMPTY;
        if (id == TORCH_ID) return TORCH_MODEL;
        if (id == DOOR_ID) return DOOR_MODELS[meta & 15];
        return FULL_CUBE;
    }

    /** The boxes the selection outline and ray picking use. */
    public static List<BlockBox> selection(int id, int meta) {
        if (isWallTorch(id, meta)) return TORCH_SELECTION.get(meta);
        return draw(id, meta).boxes();
    }

    /** The boxes that block movement; empty for air and non-solid blocks. */
    public static List<BlockBox> collision(int id, int meta) {
        if (id < 0 || !BlockData.get(id).isSolid) return List.of();
        List<BlockBox> boxes = draw(id, meta).boxes();
        for (BlockBox b : boxes) {
            if (!b.collides()) return collidingOnly(boxes);
        }
        return boxes;
    }

    private static List<BlockBox> collidingOnly(List<BlockBox> boxes) {
        List<BlockBox> out = new ArrayList<>();
        for (BlockBox b : boxes) {
            if (b.collides()) out.add(b);
        }
        return List.copyOf(out);
    }

    /**
     * Post-multiplies the block's model transform onto {@code model}, in cell-centred space
     * (origin at the cell centre, cell spans +-0.5; mesh vertices stand on y = -0.5). Only wall
     * torches have one: rotate about Y so local +z is the outward direction, move to the pivot
     * (base centre, 3.25/16 up, back against the wall), lean the top 25 degrees out, and lift the
     * mesh so its bottom (y = -0.5) lands on the pivot. Everything else leaves {@code model} as is.
     */
    public static void applyTransform(int id, int meta, Matrix4f model) {
        if (!isWallTorch(id, meta)) return;
        model.rotateY(TORCH_YAW[meta])
             .translate(0f, -0.5f + TORCH_BASE_Y, TORCH_PIVOT_Z)
             .rotateX(TORCH_LEAN_RAD)
             .translate(0f, 0.5f, 0f);
    }
}
