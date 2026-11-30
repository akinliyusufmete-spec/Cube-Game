import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;
import voxelgame.core.BlockStore;
import voxelgame.core.Collision;
import voxelgame.physics.AABB;

public class ItemEntity {
    public Vector3f position;
    public Vector3f velocity;
    public int type;
    public float pickupDelay = 1.0f;
    
    // Size of the item (it's small, 0.25 blocks wide)
    private float size = 0.25f;

    // Reused per check so collision makes no garbage.
    private final AABB box = new AABB();
    private final AABB region = new AABB();
    private final List<AABB> pool = new ArrayList<>();

    public ItemEntity(Vector3f pos, Vector3f vel, int type) {
        this.position = new Vector3f(pos);
        this.velocity = new Vector3f(vel);
        this.type = type;
    }

    public void update(float delta, BlockStore store) {
        // 1. Apply Gravity
        velocity.y -= 20.0f * delta;
        if (pickupDelay > 0) pickupDelay -= delta;

        // 2. Move X and Check Collision
        position.x += velocity.x * delta;
        if (checkCollision(store)) {
            position.x -= velocity.x * delta; // Undo move
            velocity.x *= -0.5f; // Bounce off wall slightly
        }

        // 3. Move Y and Check Collision
        position.y += velocity.y * delta;
        if (checkCollision(store)) {
            position.y -= velocity.y * delta; // Undo move
            velocity.y = 0; // Stop falling
            
            // Friction (slow down sliding on floor)
            velocity.x *= 0.9f;
            velocity.z *= 0.9f;
        }

        // 4. Move Z and Check Collision
        position.z += velocity.z * delta;
        if (checkCollision(store)) {
            position.z -= velocity.z * delta; // Undo move
            velocity.z *= -0.5f; // Bounce off wall
        }
    }

    /** True if the item's 0.25 cube overlaps any block's collision shape. */
    private boolean checkCollision(BlockStore store) {
        float h = size / 2;
        box.set(position.x - h, position.y - h, position.z - h, position.x + h, position.y + h, position.z + h);
        region.set(box.minX - 1, box.minY - 1, box.minZ - 1, box.maxX + 1, box.maxY + 1, box.maxZ + 1);
        int n = Collision.collect(store, region, pool, 0);
        for (int i = 0; i < n; i++) {
            if (pool.get(i).intersects(box)) return true;
        }
        return false;
    }
}
