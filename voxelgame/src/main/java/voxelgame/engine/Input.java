package voxelgame.engine;

import static org.lwjgl.glfw.GLFW.*;

/**
 * Callback-driven input state with per-frame edge detection.
 * Replaces ad-hoc "time - lastToggle > 0.3" debouncing: a toggle fires exactly once per key press.
 */
public final class Input {
    private final long window;
    private final boolean[] keys = new boolean[GLFW_KEY_LAST + 1];
    private final boolean[] prevKeys = new boolean[GLFW_KEY_LAST + 1];
    private final boolean[] buttons = new boolean[GLFW_MOUSE_BUTTON_LAST + 1];
    private final boolean[] prevButtons = new boolean[GLFW_MOUSE_BUTTON_LAST + 1];
    // Latched presses: a tap shorter than one frame still registers.
    private final boolean[] keyHits = new boolean[GLFW_KEY_LAST + 1];
    private final boolean[] buttonHits = new boolean[GLFW_MOUSE_BUTTON_LAST + 1];

    private double mouseX, mouseY, lastX, lastY;
    private float deltaX, deltaY;
    private boolean firstMouse = true;
    private boolean captured;
    private double scroll;

    public Input(Window win) {
        this.window = win.handle();
        glfwSetKeyCallback(window, (w, key, sc, action, mods) -> {
            if (key < 0 || key > GLFW_KEY_LAST) return;
            if (action == GLFW_PRESS) { keys[key] = true; keyHits[key] = true; }
            else if (action == GLFW_RELEASE) keys[key] = false;
        });
        glfwSetMouseButtonCallback(window, (w, button, action, mods) -> {
            if (button < 0 || button > GLFW_MOUSE_BUTTON_LAST) return;
            buttons[button] = action == GLFW_PRESS;
            if (action == GLFW_PRESS) buttonHits[button] = true;
        });
        glfwSetCursorPosCallback(window, (w, x, y) -> {
            mouseX = x; mouseY = y;
            if (firstMouse) { lastX = x; lastY = y; firstMouse = false; }
            deltaX += (float) (x - lastX);
            deltaY += (float) (y - lastY);
            lastX = x; lastY = y;
        });
        glfwSetScrollCallback(window, (w, dx, dy) -> scroll += dy);
        glfwSetWindowFocusCallback(window, (w, focused) -> {
            if (!focused) { // avoid "stuck" keys when alt-tabbing away
                java.util.Arrays.fill(keys, false);
                java.util.Arrays.fill(buttons, false);
            }
        });
        if (glfwRawMouseMotionSupported()) glfwSetInputMode(window, GLFW_RAW_MOUSE_MOTION, GLFW_TRUE);
    }

    /** Call once at the end of every frame. */
    public void endFrame() {
        System.arraycopy(keys, 0, prevKeys, 0, keys.length);
        System.arraycopy(buttons, 0, prevButtons, 0, buttons.length);
        java.util.Arrays.fill(keyHits, false);
        java.util.Arrays.fill(buttonHits, false);
        deltaX = deltaY = 0;
        scroll = 0;
    }

    public void setCursorCaptured(boolean capture) {
        if (capture == captured) return;
        captured = capture;
        glfwSetInputMode(window, GLFW_CURSOR, capture ? GLFW_CURSOR_DISABLED : GLFW_CURSOR_NORMAL);
        // Reset so the cursor warp doesn't turn into a huge camera snap.
        firstMouse = true;
        deltaX = deltaY = 0;
    }

    public boolean isCursorCaptured() { return captured; }
    public boolean isKeyDown(int key) { return keys[key]; }
    public boolean isKeyPressed(int key) { return keyHits[key]; }
    public boolean isButtonDown(int b) { return buttons[b]; }
    public boolean isButtonPressed(int b) { return buttonHits[b]; }
    public float mouseDeltaX() { return deltaX; }
    public float mouseDeltaY() { return deltaY; }
    public double mouseX() { return mouseX; }
    public double mouseY() { return mouseY; }
    public double scroll() { return scroll; }
}
