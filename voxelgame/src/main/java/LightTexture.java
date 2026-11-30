import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;
import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL11.GL_UNPACK_ALIGNMENT;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glBindTexture;
import static org.lwjgl.opengl.GL11.glGenTextures;
import static org.lwjgl.opengl.GL11.glGetInteger;
import static org.lwjgl.opengl.GL11.glPixelStorei;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL12.GL_MAX_3D_TEXTURE_SIZE;
import static org.lwjgl.opengl.GL12.GL_TEXTURE_3D;
import static org.lwjgl.opengl.GL12.GL_TEXTURE_WRAP_R;
import static org.lwjgl.opengl.GL12.glTexImage3D;
import static org.lwjgl.opengl.GL12.glTexSubImage3D;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;
import static org.lwjgl.opengl.GL30.GL_R8;

import voxelgame.core.LightGrid;

/**
 * The {@link LightGrid} on the GPU: a {@code GL_R8} 3D texture, one texel per grid cell,
 * linearly filtered and clamped to its edges. Texel (x, y, z) holds grid cell (x, y, z), so the
 * shader samples it at {@code (worldPos - origin + 0.5) / size}.
 *
 * <p>{@link LightGrid#data()} is laid out {@code (y * sizeZ + z) * sizeX + x} (x, then z, then
 * y) while GL reads x, then y, then z, so {@link #upload} reorders while it copies.
 *
 * <p>If the grid is larger than {@code GL_MAX_3D_TEXTURE_SIZE} along any axis the upload is
 * skipped, {@link #usable()} turns false and one warning goes to stderr; the caller then draws
 * unlit. Render thread only.
 */
public final class LightTexture {
    private final int id;
    private final int maxSize;
    /** Size the GL texture storage was last allocated with; 0 until the first upload. */
    private int width, height, depth;
    private boolean usable;
    private boolean warned;
    private ByteBuffer staging = BufferUtils.createByteBuffer(1);

    public LightTexture() {
        maxSize = glGetInteger(GL_MAX_3D_TEXTURE_SIZE);
        id = glGenTextures();
        glBindTexture(GL_TEXTURE_3D, id);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
    }

    /**
     * Uploads the grid's current levels. Call it right after {@link LightGrid#rebuild}, since
     * {@link LightGrid#data()} is live. Reallocates the texture only when the size changed.
     * Binds the texture on the active unit.
     */
    public void upload(LightGrid grid) {
        int sx = grid.sizeX(), sy = grid.sizeY(), sz = grid.sizeZ();
        if (sx > maxSize || sy > maxSize || sz > maxSize) {
            usable = false;
            if (!warned) {
                System.err.println("Light grid " + sx + " x " + sy + " x " + sz
                        + " exceeds GL_MAX_3D_TEXTURE_SIZE " + maxSize + "; drawing without torch light.");
                warned = true;
            }
            return;
        }

        int count = sx * sy * sz;
        if (staging.capacity() < count) {
            staging = BufferUtils.createByteBuffer(count);
        }
        staging.clear();
        byte[] data = grid.data();
        for (int z = 0; z < sz; z++) {
            for (int y = 0; y < sy; y++) {
                int row = (y * sz + z) * sx;
                staging.put(data, row, sx);
            }
        }
        staging.flip();

        glBindTexture(GL_TEXTURE_3D, id);
        int previousAlignment = glGetInteger(GL_UNPACK_ALIGNMENT);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        if (sx != width || sy != height || sz != depth) {
            glTexImage3D(GL_TEXTURE_3D, 0, GL_R8, sx, sy, sz, 0, GL_RED, GL_UNSIGNED_BYTE, staging);
            width = sx; height = sy; depth = sz;
        } else {
            glTexSubImage3D(GL_TEXTURE_3D, 0, 0, 0, 0, sx, sy, sz, GL_RED, GL_UNSIGNED_BYTE, staging);
        }
        glPixelStorei(GL_UNPACK_ALIGNMENT, previousAlignment);
        usable = true;
    }

    /** True if the last upload succeeded and the shader may light from this texture. */
    public boolean usable() { return usable; }

    /** Binds the texture to {@code unit}, then makes unit 0 active again. */
    public void bind(int unit) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_3D, id);
        glActiveTexture(GL_TEXTURE0);
    }
}
