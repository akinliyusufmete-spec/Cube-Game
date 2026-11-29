package voxelgame.engine;

/**
 * Central place for tunable constants. Keeping them here (instead of sprinkled
 * through gameplay code) makes balancing and debugging much easier.
 */
public final class GameConfig {
    private GameConfig() {}

    // --- Window / rendering ---
    public static final int WINDOW_WIDTH = 1280;
    public static final int WINDOW_HEIGHT = 720;
    public static final String WINDOW_TITLE = "VoxelGame";
    public static final boolean VSYNC = true;
    public static final float FOV_DEGREES = 110f;
    public static final float NEAR_PLANE = 0.05f;
    public static final float FAR_PLANE = 160f;
    public static final float FOG_START = 48f;
    public static final float FOG_END = 96f;
    public static final float[] SKY_COLOR = {0.5f, 0.8f, 1.0f};
    /** Max chunk meshes rebuilt per frame, spreads big edits over several frames. */
    public static final int CHUNK_REBUILDS_PER_FRAME = 8;

    // --- Simulation ---
    /** Fixed simulation step (60 ticks/s). Physics is frame-rate independent. */
    public static final float TICK = 1f / 60f;
    /** Longest real-time gap simulated in one frame; avoids the "spiral of death" after a hitch. */
    public static final float MAX_FRAME_TIME = 0.30f;

    // --- World ---
    public static final int WORLD_MIN_Y = -64;
    public static final int WORLD_MAX_Y = 255;
    /** Falling below this respawns the player. */
    public static final float VOID_Y = WORLD_MIN_Y;

    // --- Player ---
    public static final float MOUSE_SENSITIVITY = 0.1f;
    public static final float WALK_SPEED = 5f;
    public static final float GRAVITY = -20f;
    public static final float JUMP_VELOCITY = 7f;
    public static final float TERMINAL_VELOCITY = 60f;
    public static final float REACH = 6f;
    public static final float ACTION_REPEAT = 0.25f;
    public static final float SPAWN_X = 0.5f, SPAWN_Y = 3f, SPAWN_Z = 0.5f;
    public static final float THIRD_PERSON_DISTANCE = 4f;

    // --- Items ---
    public static final float ITEM_PICKUP_DELAY = 1.0f;
    public static final float ITEM_DROP_PICKUP_DELAY = 1.5f;
    public static final float ITEM_DESPAWN_SECONDS = 300f;
    public static final float ITEM_PICKUP_RADIUS = 1.5f;
    public static final float ITEM_MERGE_RADIUS = 0.75f;

    // --- Lighting ---
    public static final float AMBIENT_LIGHT = 1.0f;
}
