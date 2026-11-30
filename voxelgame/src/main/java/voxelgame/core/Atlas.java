package voxelgame.core;

/**
 * Layout of the block texture atlas: {@link #SLOTS} square slots of {@link #SLOT_PX} pixels side
 * by side in one row, so the atlas is {@link #WIDTH_PX} x {@link #SLOT_PX} pixels. Lives here
 * because named-package code cannot reference the default-package {@code Texture}.
 */
public final class Atlas {
    private Atlas() {}

    public static final int SLOT_PX = 16;
    public static final int SLOTS = 16;
    public static final int WIDTH_PX = SLOT_PX * SLOTS;   // 256

    /** The HUD's placeholder (slot backgrounds, crosshair); no block may use it. */
    public static final int SLOT_HUD = 10;
    public static final int SLOT_DOOR = 11;
    public static final int SLOT_LEAVES = 12;
}
