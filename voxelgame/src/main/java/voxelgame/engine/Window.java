package voxelgame.engine;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.glViewport;
import static org.lwjgl.system.MemoryUtil.NULL;

/** GLFW window + GL context. Tracks framebuffer (pixels) and window (logical) sizes separately for HiDPI. */
public final class Window {
    private final long handle;
    private int fbWidth, fbHeight;
    private int winWidth, winHeight;
    private boolean resized = true;
    private double lastTitleUpdate;
    private int framesSinceTitle;

    public Window(int width, int height, String title) {
        GLFWErrorCallback.createPrint(System.err).set();
        if (!glfwInit()) throw new IllegalStateException("Unable to initialize GLFW");

        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE); // required for core profile on macOS
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);

        handle = glfwCreateWindow(width, height, title, NULL, NULL);
        if (handle == NULL) throw new IllegalStateException("Failed to create GLFW window");

        glfwMakeContextCurrent(handle);
        GL.createCapabilities();
        glfwSwapInterval(GameConfig.VSYNC ? 1 : 0);

        int[] w = new int[1], h = new int[1];
        glfwGetFramebufferSize(handle, w, h);
        fbWidth = w[0]; fbHeight = h[0];
        glfwGetWindowSize(handle, w, h);
        winWidth = w[0]; winHeight = h[0];

        glfwSetFramebufferSizeCallback(handle, (win, fw, fh) -> { fbWidth = fw; fbHeight = fh; resized = true; });
        glfwSetWindowSizeCallback(handle, (win, ww, wh) -> { winWidth = ww; winHeight = wh; resized = true; });

        glfwShowWindow(handle);
        lastTitleUpdate = glfwGetTime();
    }

    /** Applies the viewport if the window changed size. Returns true if it did. */
    public boolean handleResize() {
        if (!resized) return false;
        resized = false;
        glViewport(0, 0, Math.max(fbWidth, 1), Math.max(fbHeight, 1));
        return true;
    }

    /** Updates the title with FPS twice a second instead of formatting a string every frame. */
    public void tickTitle(String extra) {
        framesSinceTitle++;
        double now = glfwGetTime();
        double elapsed = now - lastTitleUpdate;
        if (elapsed >= 0.5) {
            int fps = (int) Math.round(framesSinceTitle / elapsed);
            glfwSetWindowTitle(handle, GameConfig.WINDOW_TITLE + " | " + fps + " FPS" + (extra == null ? "" : " | " + extra));
            framesSinceTitle = 0;
            lastTitleUpdate = now;
        }
    }

    public boolean shouldClose() { return glfwWindowShouldClose(handle); }
    public void requestClose() { glfwSetWindowShouldClose(handle, true); }
    public void swapBuffers() { glfwSwapBuffers(handle); }
    public long handle() { return handle; }
    public int fbWidth() { return fbWidth; }
    public int fbHeight() { return fbHeight; }
    public int width() { return winWidth; }
    public int height() { return winHeight; }
    public float aspect() { return fbHeight == 0 ? 1f : (float) fbWidth / fbHeight; }
    public boolean isMinimized() { return fbWidth == 0 || fbHeight == 0; }

    public void destroy() {
        org.lwjgl.glfw.Callbacks.glfwFreeCallbacks(handle);
        glfwDestroyWindow(handle);
        glfwTerminate();
        GLFWErrorCallback cb = glfwSetErrorCallback(null);
        if (cb != null) cb.free();
    }
}
