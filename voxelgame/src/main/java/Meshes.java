import java.util.HashMap;
import java.util.Map;

import voxelgame.core.BlockData;
import voxelgame.core.BlockStore;
import voxelgame.core.MeshBuilder;
import voxelgame.core.Models;

/**
 * Lazily built GPU meshes per (block id, meta), from {@link Models#draw} and the block's
 * {@link BlockData} texture slots. Needs a current GL context; render thread only.
 */
public final class Meshes {
    private Meshes() {}

    private static final int MAX_ID = 255;
    /** Metas below this go in a flat array; anything else falls back to a map. */
    private static final int SMALL_META = 16;

    private static final ModelMesh[] SMALL = new ModelMesh[(MAX_ID + 1) * SMALL_META];
    private static final Map<Long, ModelMesh> LARGE = new HashMap<>();

    /** The mesh for a block. Never call it for air: {@link BlockData} would answer with Grass. */
    public static ModelMesh get(int id, int meta) {
        if (id == BlockStore.AIR || id < 0 || id > MAX_ID) {
            throw new IllegalArgumentException("no mesh for block id " + id);
        }
        if (meta >= 0 && meta < SMALL_META) {
            int key = id * SMALL_META + meta;
            ModelMesh mesh = SMALL[key];
            if (mesh == null) {
                mesh = build(id, meta);
                SMALL[key] = mesh;
            }
            return mesh;
        }
        return LARGE.computeIfAbsent(((long) meta << 8) | id, k -> build(id, meta));
    }

    private static ModelMesh build(int id, int meta) {
        BlockData.Block info = BlockData.get(id);
        return new ModelMesh(MeshBuilder.build(Models.draw(id, meta), info.texSide, info.texTop, info.texBottom));
    }
}
