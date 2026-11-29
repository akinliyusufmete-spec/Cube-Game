package voxelgame.world;

import voxelgame.world.Block.Props;

/** Block registry. Ids are stored as bytes in chunks, so at most 256 types. */
public final class Blocks {
    private Blocks() {}

    public static final int AIR_ID = 0;
    private static final Block[] REGISTRY = new Block[256];

    public static final Block AIR = register(new Block(AIR_ID, "air", Props.of("placeholder").partial().nonSolid()) {
        @Override public voxelgame.physics.AABB getBounds(int meta) { return null; }
        @Override public int getDropId(int meta) { return AIR_ID; }
    });
    public static final Block GRASS = register(new Block(1, "grass", Props.of("grass-side").top("grass-top").bottom("dirt")) {
        @Override public int getDropId(int meta) { return 2; } // grass drops dirt
    });
    public static final Block DIRT = register(new Block(2, "dirt", Props.of("dirt")));
    public static final Block LOG = register(new Block(3, "log", Props.of("log-side").top("log-top")));
    public static final Block PLANKS = register(new Block(4, "planks", Props.of("planks")));
    public static final Block COBBLESTONE = register(new Block(5, "cobblestone", Props.of("cobblestone")));
    public static final Block STONE = register(new Block(6, "stone", Props.of("stone")) {
        @Override public int getDropId(int meta) { return 5; } // stone drops cobblestone
    });
    public static final Block LEAVES = register(new Block(7, "leaves", Props.of("leaves").transparent()));
    public static final Block GLASS = register(new Block(8, "glass", Props.of("glass").transparent()) {
        @Override public int getDropId(int meta) { return id; }
    });
    public static final Block TORCH = register(new TorchBlock(9, "torch", 6));
    public static final Block DOOR = register(new DoorBlock(10, "door"));

    public static <T extends Block> T register(T block) {
        if (REGISTRY[block.id] != null) throw new IllegalStateException("Duplicate block id " + block.id);
        REGISTRY[block.id] = block;
        return block;
    }

    public static Block get(int id) {
        Block b = (id >= 0 && id < REGISTRY.length) ? REGISTRY[id] : null;
        return b != null ? b : AIR;
    }

    /** All registered blocks (null entries for unused ids). */
    public static Block[] all() { return REGISTRY; }

    public static int maxLightRadius() {
        int r = 0;
        for (Block b : REGISTRY) if (b != null) r = Math.max(r, b.lightRadius);
        return r;
    }
}
