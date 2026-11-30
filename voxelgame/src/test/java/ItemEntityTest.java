import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import voxelgame.core.BlockStore;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemEntityTest {
    @Test void droppedItemsRestOnBlocksThroughTheStore() {   // Review Focus 5
        BlockStore s = new BlockStore();
        s.set(0, -2, 0, 0, 0);
        ItemEntity item = new ItemEntity(new Vector3f(0, 0.5f, 0), new Vector3f(), 0);
        for (int i = 0; i < 120; i++) item.update(1 / 60f, s);
        assertTrue(item.position.y > -1.7f, "item landed on the block, not through it");
        assertTrue(item.position.y < -1.3f);
    }
}
