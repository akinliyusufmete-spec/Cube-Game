package voxelgame.world;

import voxelgame.physics.AABB;

/** Thin, non-solid light source. Bounds match the opaque pixels of torch.png (cols 6-9, rows 4-15). */
public final class TorchBlock extends Block {
    private static final AABB BOUNDS = new AABB(6 / 16f, 0, 6 / 16f, 10 / 16f, 12 / 16f, 10 / 16f);

    public TorchBlock(int id, String name, int lightRadius) {
        super(id, name, Props.of("torch").partial().nonSolid().light(lightRadius));
    }

    @Override public AABB getBounds(int meta) { return BOUNDS; }
}
