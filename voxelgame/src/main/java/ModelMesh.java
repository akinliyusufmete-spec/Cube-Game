import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_TRIANGLES;
import static org.lwjgl.opengl.GL11.glDrawArrays;
import static org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15.GL_STATIC_DRAW;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL15.glBufferData;
import static org.lwjgl.opengl.GL15.glGenBuffers;
import static org.lwjgl.opengl.GL20.glEnableVertexAttribArray;
import static org.lwjgl.opengl.GL20.glVertexAttribPointer;
import static org.lwjgl.opengl.GL30.glBindVertexArray;
import static org.lwjgl.opengl.GL30.glGenVertexArrays;

import voxelgame.core.MeshBuilder;

/**
 * A VAO/VBO holding {@link MeshBuilder} output: 9 floats per vertex, attribute 0 = position
 * (3), 1 = atlas-space uv (2), 2 = face kind (1), 3 = normal (3). Draw it with {@code uvRaw = 1}.
 */
public final class ModelMesh {
    private static final int STRIDE = MeshBuilder.FLOATS_PER_VERTEX * Float.BYTES;

    private final int vao;
    private final int vbo;
    private final int vertexCount;

    public ModelMesh(float[] vertices) {
        if (vertices.length % MeshBuilder.FLOATS_PER_VERTEX != 0) {
            throw new IllegalArgumentException("vertex data is not a whole number of "
                    + MeshBuilder.FLOATS_PER_VERTEX + "-float vertices: " + vertices.length);
        }
        vertexCount = vertices.length / MeshBuilder.FLOATS_PER_VERTEX;
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, STRIDE, 0);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, STRIDE, 3L * Float.BYTES);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(2, 1, GL_FLOAT, false, STRIDE, 5L * Float.BYTES);
        glEnableVertexAttribArray(2);
        glVertexAttribPointer(3, 3, GL_FLOAT, false, STRIDE, 6L * Float.BYTES);
        glEnableVertexAttribArray(3);
    }

    public void bind() { glBindVertexArray(vao); }

    /** Draws every triangle; the mesh must be bound. */
    public void draw() { glDrawArrays(GL_TRIANGLES, 0, vertexCount); }
}
