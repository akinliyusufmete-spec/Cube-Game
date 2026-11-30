import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import static org.lwjgl.opengl.GL20.GL_COMPILE_STATUS;
import static org.lwjgl.opengl.GL20.GL_FRAGMENT_SHADER;
import static org.lwjgl.opengl.GL20.GL_LINK_STATUS;
import static org.lwjgl.opengl.GL20.GL_VERTEX_SHADER;
import static org.lwjgl.opengl.GL20.glAttachShader;
import static org.lwjgl.opengl.GL20.glCompileShader;
import static org.lwjgl.opengl.GL20.glCreateProgram;
import static org.lwjgl.opengl.GL20.glCreateShader;
import static org.lwjgl.opengl.GL20.glDeleteShader;
import static org.lwjgl.opengl.GL20.glDetachShader;
import static org.lwjgl.opengl.GL20.glGetProgramInfoLog;
import static org.lwjgl.opengl.GL20.glGetProgrami;
import static org.lwjgl.opengl.GL20.glGetShaderInfoLog;
import static org.lwjgl.opengl.GL20.glGetShaderi;
import static org.lwjgl.opengl.GL20.glGetUniformLocation;
import static org.lwjgl.opengl.GL20.glLinkProgram;
import static org.lwjgl.opengl.GL20.glShaderSource;
import static org.lwjgl.opengl.GL20.glUniform1f;
import static org.lwjgl.opengl.GL20.glUniform1i;
import static org.lwjgl.opengl.GL20.glUniform3f;
import static org.lwjgl.opengl.GL20.glUniform4f;
import static org.lwjgl.opengl.GL20.glUniformMatrix4fv;
import static org.lwjgl.opengl.GL20.glUseProgram;

/**
 * The one shader program everything draws with.
 *
 * <p>Two texture-coordinate paths: with {@code uvRaw = 0} (the HUD, {@code PlayerRenderer} and
 * their 6-float layout) {@code aTexCoord.x} is 0..1 inside an atlas slot chosen by
 * {@code texSide/texTop/texBottom}; with {@code uvRaw = 1} (model meshes from
 * {@code MeshBuilder}) {@code aTexCoord} is already in atlas space.
 *
 * <p>Two colour paths: with {@code lit = 1} the fragment samples the 3D light texture at the
 * cell in front of the face (half a block out along the normal) and applies
 * {@code 0.7 + 0.45 * e * e * warm}, the same curve as {@code LightGrid.brightness}; with
 * {@code lit = 0} it multiplies by {@code colorTint}. The atlas is on texture unit 0
 * ({@code ourTexture}) and the light texture on unit 1 ({@code lightTex}).
 */
public class Shader {
    /** Texture unit of the block atlas ({@code ourTexture}). */
    public static final int ATLAS_UNIT = 0;
    /** Texture unit of the 3D light texture ({@code lightTex}). */
    public static final int LIGHT_UNIT = 1;

    static final String VERTEX_SOURCE = "#version 330 core\n" +
            "layout (location = 0) in vec3 aPos;\n" +
            "layout (location = 1) in vec2 aTexCoord;\n" +
            "layout (location = 2) in float aFace;\n" +
            "layout (location = 3) in vec3 aNormal;\n" +
            "out vec2 TexCoord;\n" +
            "out vec3 WorldPos;\n" +
            "out vec3 Normal;\n" +
            "uniform mat4 model;\n" +
            "uniform mat4 view;\n" +
            "uniform mat4 projection;\n" +
            "uniform float texSide;\n" +
            "uniform float texTop;\n" +
            "uniform float texBottom;\n" +
            "uniform float uvRaw;\n" +
            "void main() {\n" +
            "    vec4 world = model * vec4(aPos, 1.0);\n" +
            "    gl_Position = projection * view * world;\n" +
            "    WorldPos = vec3(world);\n" +
            // Legacy VAOs leave attribute 3 disabled, so aNormal reads (0,0,0); keep it finite.
            "    vec3 n = mat3(model) * aNormal;\n" +
            "    Normal = dot(n, n) > 0.0 ? normalize(n) : vec3(0.0);\n" +
            "    if (uvRaw > 0.5) {\n" +
            "        TexCoord = aTexCoord;\n" +
            "    } else {\n" +
            "        float index = texSide;\n" +
            "        if (aFace > 0.5) index = texTop;\n" +
            "        if (aFace > 1.5) index = texBottom;\n" +
            "        TexCoord = vec2((aTexCoord.x + index) * 0.0625, aTexCoord.y);\n" +
            "    }\n" +
            "}\n";

    static final String FRAGMENT_SOURCE = "#version 330 core\n" +
            "out vec4 FragColor;\n" +
            "in vec2 TexCoord;\n" +
            "in vec3 WorldPos;\n" +
            "in vec3 Normal;\n" +
            "uniform sampler2D ourTexture;\n" +
            "uniform sampler3D lightTex;\n" +
            "uniform vec4 colorTint;\n" +
            "uniform float lit;\n" +
            "uniform vec3 lightOrigin;\n" +
            "uniform vec3 lightSize;\n" +
            "const vec3 WARM = vec3(1.0, 0.82, 0.55);\n" +
            "void main() {\n" +
            "    vec4 texColor = texture(ourTexture, TexCoord);\n" +
            "    if (texColor.a < 0.1) discard;\n" +
            "    if (lit > 0.5) {\n" +
            // Half a block out along the normal is the centre of the cell in front of the face;
            // +0.5 because cell c spans c +- 0.5, so its texel centre is (c - origin + 0.5) / size.
            "        vec3 p = (WorldPos + Normal * 0.5 - lightOrigin + vec3(0.5)) / lightSize;\n" +
            "        float e = texture(lightTex, p).r;\n" +
            "        vec3 brightness = 0.7 + 0.45 * e * e * WARM;\n" +
            "        FragColor = texColor * vec4(brightness, 1.0);\n" +
            "    } else {\n" +
            "        FragColor = texColor * colorTint;\n" +
            "    }\n" +
            "}\n";

    public int programId;

    private final Map<String, Integer> uniformLocations = new HashMap<>();
    private final FloatBuffer matrixBuffer = BufferUtils.createFloatBuffer(16);

    public Shader() {
        int v = compile(GL_VERTEX_SHADER, VERTEX_SOURCE);
        int f = compile(GL_FRAGMENT_SHADER, FRAGMENT_SOURCE);
        programId = glCreateProgram();
        glAttachShader(programId, v);
        glAttachShader(programId, f);
        glLinkProgram(programId);
        if (glGetProgrami(programId, GL_LINK_STATUS) == 0) {
            throw new RuntimeException("Shader link error: " + glGetProgramInfoLog(programId));
        }
        glDetachShader(programId, v);
        glDetachShader(programId, f);
        glDeleteShader(v);
        glDeleteShader(f);

        // Two sampler types must never share a unit, so point each at its own unit explicitly.
        bind();
        setUniform("ourTexture", ATLAS_UNIT);
        setUniform("lightTex", LIGHT_UNIT);
        setUniform("uvRaw", 0f);
        setUniform("lit", 0f);
        setUniform("colorTint", 1f, 1f, 1f, 1f);
    }

    public void bind() { glUseProgram(programId); }

    public void setUniform(String name, Matrix4f value) {
        matrixBuffer.clear();
        value.get(matrixBuffer);
        glUniformMatrix4fv(location(name), false, matrixBuffer);
    }

    public void setUniform(String name, int value) { glUniform1i(location(name), value); }
    public void setUniform(String name, float val) { glUniform1f(location(name), val); }
    public void setUniform(String name, float x, float y, float z) { glUniform3f(location(name), x, y, z); }
    public void setUniform(String name, float r, float g, float b, float a) { glUniform4f(location(name), r, g, b, a); }

    /** Cached uniform location; -1 (unknown or unused uniform) is cached too and makes the set a no-op. */
    private int location(String name) {
        Integer loc = uniformLocations.get(name);
        if (loc == null) {
            loc = glGetUniformLocation(programId, name);
            uniformLocations.put(name, loc);
        }
        return loc;
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0)
            throw new RuntimeException("Shader Error: " + glGetShaderInfoLog(shader));
        return shader;
    }
}
