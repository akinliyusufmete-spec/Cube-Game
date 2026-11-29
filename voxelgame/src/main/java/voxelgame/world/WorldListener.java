package voxelgame.world;

/** Notified after every block change (the renderer uses it to mark meshes dirty). */
public interface WorldListener {
    void onBlockChanged(int x, int y, int z, Block oldBlock, Block newBlock);
}
