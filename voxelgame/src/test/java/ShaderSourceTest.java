import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Compiles the exact shader strings from {@link Shader} with the Khronos reference compiler
 * when {@code glslangValidator} is on the PATH (skipped otherwise). Needs no GL context.
 */
class ShaderSourceTest {
    @TempDir Path dir;

    @Test void vertexShaderCompiles() throws Exception {
        validate("shader.vert", "vert", source("VERTEX_SOURCE"));
    }

    @Test void fragmentShaderCompiles() throws Exception {
        validate("shader.frag", "frag", source("FRAGMENT_SOURCE"));
    }

    /**
     * Read reflectively: javac inlines {@code static final String} constants, so a direct
     * reference would keep testing a stale copy after Shader changes until this class recompiles.
     */
    private static String source(String field) throws Exception {
        return (String) Shader.class.getDeclaredField(field).get(null);
    }

    private void validate(String fileName, String stage, String source) throws Exception {
        String validator = findOnPath("glslangValidator");
        assumeTrue(validator != null, "glslangValidator not installed");
        Path file = dir.resolve(fileName);
        Files.writeString(file, source, StandardCharsets.UTF_8);
        // Output goes to a file, so the process can never block on a full pipe and the timeout
        // below can really fire. A binary that cannot start throws here and fails the test.
        Path log = dir.resolve(fileName + ".log");
        Process p = new ProcessBuilder(validator, "-S", stage, file.toString())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(30, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            fail("glslangValidator did not finish within 30 s");
        }
        String output = Files.readString(log, StandardCharsets.UTF_8);
        assertEquals(0, p.exitValue(), output);
    }

    private static String findOnPath(String name) {
        String path = System.getenv("PATH");
        if (path == null) return null;
        for (String d : path.split(File.pathSeparator)) {
            File f = new File(d, name);
            if (f.isFile() && f.canExecute()) return f.getPath();
        }
        return null;
    }
}
