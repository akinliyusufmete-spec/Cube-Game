import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import voxelgame.core.BlockData;
import voxelgame.core.BlockStore;
import voxelgame.core.Cell;
import voxelgame.core.Cells;
import voxelgame.core.Collision;
import voxelgame.core.Models;
import voxelgame.core.Placement;
import voxelgame.core.PushOut;
import voxelgame.core.Ray;
import voxelgame.core.RayHit;
import voxelgame.core.Torches;
import voxelgame.physics.AABB;
import static org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MAJOR;
import static org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MINOR;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR_DISABLED;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR_NORMAL;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_1;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F5;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Q;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_2;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_CORE_PROFILE;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_PROFILE;
import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDefaultWindowHints;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwGetCursorPos;
import static org.lwjgl.glfw.GLFW.glfwGetKey;
import static org.lwjgl.glfw.GLFW.glfwGetMouseButton;
import static org.lwjgl.glfw.GLFW.glfwGetTime;
import static org.lwjgl.glfw.GLFW.glfwInit;
import static org.lwjgl.glfw.GLFW.glfwMakeContextCurrent;
import static org.lwjgl.glfw.GLFW.glfwPollEvents;
import static org.lwjgl.glfw.GLFW.glfwSetInputMode;
import static org.lwjgl.glfw.GLFW.glfwSetWindowTitle;
import static org.lwjgl.glfw.GLFW.glfwShowWindow;
import static org.lwjgl.glfw.GLFW.glfwSwapBuffers;
import static org.lwjgl.glfw.GLFW.glfwSwapInterval;
import static org.lwjgl.glfw.GLFW.glfwTerminate;
import static org.lwjgl.glfw.GLFW.glfwWindowHint;
import static org.lwjgl.glfw.GLFW.glfwWindowShouldClose;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import static org.lwjgl.opengl.GL11.GL_BLEND;
import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_TEST;
import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_TRIANGLES;
import static org.lwjgl.opengl.GL11.glBlendFunc;
import static org.lwjgl.opengl.GL11.glClear;
import static org.lwjgl.opengl.GL11.glClearColor;
import static org.lwjgl.opengl.GL11.glDrawArrays;
import static org.lwjgl.opengl.GL11.glEnable;
import static org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15.GL_STATIC_DRAW;
import static org.lwjgl.opengl.GL20.glEnableVertexAttribArray;
import static org.lwjgl.opengl.GL20.glVertexAttribPointer;
import static org.lwjgl.opengl.GL30.glBindVertexArray;
import static org.lwjgl.opengl.GL30.glGenVertexArrays;
import org.lwjgl.system.MemoryStack;
import static org.lwjgl.system.MemoryUtil.NULL;

public class VoxelEngine {
    private long window;
    private static final int WIDTH = 1000, HEIGHT = 800;
    
    private final BlockStore store = new BlockStore();
    private List<ItemEntity> droppedItems = new ArrayList<>();

    private Inventory inventory = new Inventory();
    private boolean isInventoryOpen = false;
    private int selectedSlot = 0; 
    
    private static final float REACH = 6.0f;
    /** Scratch state for placement and push-out; game-loop thread only. */
    private final AABB bodyScratch = new AABB();
    private final Vector3f pushScratch = new Vector3f();
    private final List<AABB> doorPool = new ArrayList<>();

    private boolean thirdPerson = false;
    private float lastF5 = 0.0f;

    public void run() {
        init();
        loop();
        glfwDestroyWindow(window);
        glfwTerminate();
    }

    private void init() {
        GLFWErrorCallback.createPrint(System.err).set();
        if (!glfwInit()) throw new IllegalStateException("Unable to initialize GLFW");
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);

        window = glfwCreateWindow(WIDTH, HEIGHT, "Minecraft Clone", NULL, NULL);
        if (window == NULL) throw new RuntimeException("Failed to create window");
        glfwMakeContextCurrent(window);
        glfwSwapInterval(1);
        glfwShowWindow(window);
        
        // Floor
        for(int x = -8; x < 8; x++) {
            for(int z = -8; z < 8; z++) store.set(x, -2, z, 0, 0);
        }
    }

    private void loop() {
        GL.createCapabilities();
        glEnable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glClearColor(0.5f, 0.8f, 1.0f, 1.0f); // Sky Blue

        Texture atlas = new Texture();
        Shader shader = new Shader();
        HUD hud = new HUD();
        Camera camera = new Camera(window);
        PlayerRenderer playerRenderer = new PlayerRenderer();

        // Mesh (Cube) with Face IDs (0=Side, 1=Top, 2=Bottom)
        // Texture rows are uploaded top-first, so v=0 is the TOP of a texture.
        // Side faces therefore use v = 0 at the block's top edge (y=+0.5) and v = 1 at its
        // bottom edge, and u runs left-to-right as seen from outside the face, so every
        // side texture stands upright and unmirrored.
        float[] vertices = {
            // BACK (Side, -Z; seen from outside, right is -X)
            -0.5f,-0.5f,-0.5f, 1,1, 0,  0.5f,-0.5f,-0.5f, 0,1, 0,  0.5f, 0.5f,-0.5f, 0,0, 0,  0.5f, 0.5f,-0.5f, 0,0, 0, -0.5f, 0.5f,-0.5f, 1,0, 0, -0.5f,-0.5f,-0.5f, 1,1, 0,
            // FRONT (Side, +Z; seen from outside, right is +X)
            -0.5f,-0.5f, 0.5f, 0,1, 0,  0.5f,-0.5f, 0.5f, 1,1, 0,  0.5f, 0.5f, 0.5f, 1,0, 0,  0.5f, 0.5f, 0.5f, 1,0, 0, -0.5f, 0.5f, 0.5f, 0,0, 0, -0.5f,-0.5f, 0.5f, 0,1, 0,
            // LEFT (Side, -X; seen from outside, right is +Z)
            -0.5f, 0.5f, 0.5f, 1,0, 0, -0.5f, 0.5f,-0.5f, 0,0, 0, -0.5f,-0.5f,-0.5f, 0,1, 0, -0.5f,-0.5f,-0.5f, 0,1, 0, -0.5f,-0.5f, 0.5f, 1,1, 0, -0.5f, 0.5f, 0.5f, 1,0, 0,
            // RIGHT (Side, +X; seen from outside, right is -Z)
             0.5f, 0.5f, 0.5f, 0,0, 0,  0.5f, 0.5f,-0.5f, 1,0, 0,  0.5f,-0.5f,-0.5f, 1,1, 0,  0.5f,-0.5f,-0.5f, 1,1, 0,  0.5f,-0.5f, 0.5f, 0,1, 0,  0.5f, 0.5f, 0.5f, 0,0, 0,
            // BOTTOM
            -0.5f,-0.5f,-0.5f, 0,1, 2,  0.5f,-0.5f,-0.5f, 1,1, 2,  0.5f,-0.5f, 0.5f, 1,0, 2,  0.5f,-0.5f, 0.5f, 1,0, 2, -0.5f,-0.5f, 0.5f, 0,0, 2, -0.5f,-0.5f,-0.5f, 0,1, 2,
            // TOP
            -0.5f, 0.5f,-0.5f, 0,1, 1,  0.5f, 0.5f,-0.5f, 1,1, 1,  0.5f, 0.5f, 0.5f, 1,0, 1,  0.5f, 0.5f, 0.5f, 1,0, 1, -0.5f, 0.5f, 0.5f, 0,0, 1, -0.5f, 0.5f,-0.5f, 0,1, 1
        };

        int vao = glGenVertexArrays();
        int vbo = org.lwjgl.opengl.GL15.glGenBuffers();
        glBindVertexArray(vao);
        org.lwjgl.opengl.GL15.glBindBuffer(GL_ARRAY_BUFFER, vbo);
        org.lwjgl.opengl.GL15.glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 6 * Float.BYTES, 0); glEnableVertexAttribArray(0);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 6 * Float.BYTES, 3 * Float.BYTES); glEnableVertexAttribArray(1);
        glVertexAttribPointer(2, 1, GL_FLOAT, false, 6 * Float.BYTES, 5 * Float.BYTES); glEnableVertexAttribArray(2);

        Matrix4f model = new Matrix4f();
        float lastFrame = 0.0f, lastClick = 0.0f, lastToggle = 0.0f, lastDrop = 0.0f;

        while (!glfwWindowShouldClose(window)) {
            float time = (float)glfwGetTime();
            float delta = time - lastFrame;
            lastFrame = time;

            String title = String.format("Pos: %d %d %d", Cells.cellOf(camera.position.x), Cells.cellOf(camera.position.y), Cells.cellOf(camera.position.z));
            glfwSetWindowTitle(window, title);

            if (glfwGetKey(window, GLFW_KEY_E) == GLFW_PRESS && time - lastToggle > 0.3f) {
                isInventoryOpen = !isInventoryOpen;
                glfwSetInputMode(window, GLFW_CURSOR, isInventoryOpen ? GLFW_CURSOR_NORMAL : GLFW_CURSOR_DISABLED);
                lastToggle = time;
            }
            if (glfwGetKey(window, GLFW_KEY_F5) == GLFW_PRESS && time - lastF5 > 0.3f) {
                thirdPerson = !thirdPerson;
                lastF5 = time;
            }

            if (!isInventoryOpen && glfwGetKey(window, GLFW_KEY_Q) == GLFW_PRESS && time - lastDrop > 0.2f) {
                ItemStack stack = inventory.items[selectedSlot];
                if (stack != null) { 
                    inventory.consume(selectedSlot);
                    Vector3f dropPos = new Vector3f(camera.position).add(0, -0.5f, 0);
                    Vector3f dropVel = camera.getDirection().mul(5.0f);
                    droppedItems.add(new ItemEntity(dropPos, dropVel, stack.type));
                }
                lastDrop = time;
            }

            if (!isInventoryOpen) {
                // Safety net: never leave the player inside a block (runs before movement).
                camera.bodyBox(bodyScratch);
                if (PushOut.resolve(bodyScratch, store, pushScratch)
                        && Math.max(Math.abs(pushScratch.x), Math.max(Math.abs(pushScratch.y), Math.abs(pushScratch.z))) >= 1e-5f) {
                    applyPush(camera, pushScratch);
                }
                camera.update(window, delta, store);
                for(int i=0; i<8; i++) if(glfwGetKey(window, GLFW_KEY_1 + i) == GLFW_PRESS) selectedSlot = i;
                
                if (glfwGetMouseButton(window, GLFW_MOUSE_BUTTON_2) == GLFW_PRESS && time - lastClick > 0.2f) { 
                    RayHit hit = castFromEye(camera);
                    if (hit != null) {
                        if (store.id(hit.x(), hit.y(), hit.z()) == Models.DOOR_ID) {
                            toggleDoor(hit.x(), hit.y(), hit.z(), !Models.doorOpen(store.meta(hit.x(), hit.y(), hit.z())));
                        } else if (hit.face() != null && store.isAir(hit.adjX(), hit.adjY(), hit.adjZ())) {
                            placeSelected(camera, hit);
                        }
                    }
                    lastClick = time;
                }
                
                if (glfwGetMouseButton(window, GLFW_MOUSE_BUTTON_1) == GLFW_PRESS && time - lastClick > 0.2f) { 
                    RayHit hit = castFromEye(camera);
                    if (hit != null) {
                        int bx = hit.x(), by = hit.y(), bz = hit.z();
                        int id = store.id(bx, by, bz);
                        if (id != BlockStore.AIR) {
                            // Torches hanging on this block go with it; collect before removing.
                            List<Cell> dependents = new ArrayList<>();
                            Torches.collectDependents(store, bx, by, bz, dependents);
                            droppedItems.add(new ItemEntity(new Vector3f(bx, by, bz), new Vector3f(0,2,0), id));
                            if (id == Models.DOOR_ID) { // Door half breakage: remove the other half too
                                int otherY = Models.doorUpper(store.meta(bx, by, bz)) ? by - 1 : by + 1;
                                if (store.id(bx, otherY, bz) == Models.DOOR_ID) store.remove(bx, otherY, bz);
                            }
                            store.remove(bx, by, bz);
                            for (Cell t : dependents) { // one torch item per torch, at its own cell
                                store.remove(t.x(), t.y(), t.z());
                                droppedItems.add(new ItemEntity(new Vector3f(t.x(), t.y(), t.z()), new Vector3f(0,2,0), Models.TORCH_ID));
                            }
                        }
                    }
                    lastClick = time;
                }
            } else {
                if (glfwGetMouseButton(window, GLFW_MOUSE_BUTTON_1) == GLFW_PRESS && time - lastClick > 0.2f) {
                    double[] mx = new double[1], my = new double[1];
                    glfwGetCursorPos(window, mx, my);
                    int slot = getSlotAtMouse((float)mx[0], (float)my[0], WIDTH, HEIGHT);
                    inventory.swap(slot);
                    lastClick = time;
                }
            }

            Iterator<ItemEntity> it = droppedItems.iterator();
            while(it.hasNext()) {
                ItemEntity item = it.next();
                item.update(delta, store);
                if (item.pickupDelay <= 0 && item.position.distance(camera.position) < 2.0f) {
                    if (inventory.add(item.type)) it.remove(); 
                }
            }

            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            shader.bind();
            atlas.bind();

            try (MemoryStack stack = MemoryStack.stackPush()) {
                Matrix4f view = camera.getViewMatrix();
                if(thirdPerson) view.translate(0, 0, -4.0f);
                shader.setUniform("projection", new Matrix4f().perspective((float)Math.toRadians(110.0f), (float)WIDTH/HEIGHT, 0.1f, 100.0f));
                shader.setUniform("view", view);

                glBindVertexArray(vao);
                
                for(Cell b : store.cells()) {
                    int id = store.id(b.x(), b.y(), b.z());
                    BlockData.Block info = BlockData.get(id);
                    float brightness = 0.7f;
                    if (id == 8) brightness = 1.0f; 
                    else {
                        for(Cell check : store.cells()) {
                            if (store.id(check.x(), check.y(), check.z()) == 8) {
                                float dist = new Vector3f(b.x(), b.y(), b.z()).distance(new Vector3f(check.x(), check.y(), check.z()));
                                if (dist < 6.0f) { brightness = 1.0f; break; }
                            }
                        }
                    }
                    shader.setUniform("colorTint", brightness, brightness, brightness, 1.0f);

                    model.identity().translate(b.x(), b.y(), b.z());
                    if (id == 9) {
                         if (Models.doorOpen(store.meta(b.x(), b.y(), b.z()))) {
                             model.translate(-0.45f, 0, 0.45f).rotate((float)Math.toRadians(90), 0, 1, 0);
                         }
                         model.scale(0.15f, 1.0f, 1.0f);
                    }
                    if (id == 8) model.scale(0.2f, 0.8f, 0.2f);

                    shader.setUniform("model", model);
                    shader.setUniform("texSide", (float)info.texSide);
                    shader.setUniform("texTop", (float)info.texTop);
                    shader.setUniform("texBottom", (float)info.texBottom);
                    glDrawArrays(GL_TRIANGLES, 0, 36);
                }

                shader.setUniform("colorTint", 1.0f, 1.0f, 1.0f, 1.0f);
                for(ItemEntity item : droppedItems) {
                    BlockData.Block info = BlockData.get(item.type);
                    model.identity().translate(item.position).rotate((float)glfwGetTime(), 0, 1, 0).scale(0.25f);
                    shader.setUniform("model", model);
                    shader.setUniform("texSide", (float)info.texSide);
                    shader.setUniform("texTop", (float)info.texTop);
                    shader.setUniform("texBottom", (float)info.texBottom);
                    glDrawArrays(GL_TRIANGLES, 0, 36);
                }

                if (thirdPerson) {
                    boolean isWalking = glfwGetKey(window, GLFW_KEY_W) == GLFW_PRESS;
                    playerRenderer.render(shader, camera.position.x, camera.position.y - 1.0f, camera.position.z, camera.getYaw(), isWalking);
                }

                if (!isInventoryOpen && !thirdPerson) {
                    ItemStack held = inventory.items[selectedSlot];
                    if (held != null) {
                        BlockData.Block info = BlockData.get(held.type);
                        glClear(GL_DEPTH_BUFFER_BIT); 
                        model.identity().translate(0.6f, -0.7f, -1.0f).rotate((float)Math.toRadians(35), 0, 1, 0).scale(0.4f);
                        shader.setUniform("model", model);
                        shader.setUniform("view", new Matrix4f().identity());
                        shader.setUniform("texSide", (float)info.texSide);
                        shader.setUniform("texTop", (float)info.texTop);
                        shader.setUniform("texBottom", (float)info.texBottom);
                        glDrawArrays(GL_TRIANGLES, 0, 36);
                    }
                }

                double[] mx = new double[1], my = new double[1];
                glfwGetCursorPos(window, mx, my);
                hud.render(shader, inventory, selectedSlot, WIDTH, HEIGHT, isInventoryOpen, (float)mx[0], (float)my[0]);
            }
            glfwSwapBuffers(window);
            glfwPollEvents();
        }
    }

    /** Sets the open bit on the door cells in this column within one cell of y, keeping their other meta bits. */
    private void toggleDoor(int x, int y, int z, boolean open) {
        for (int cy = y - 1; cy <= y + 1; cy++) {
            if (store.id(x, cy, z) != Models.DOOR_ID) continue;
            int meta = store.meta(x, cy, z);
            store.set(x, cy, z, Models.DOOR_ID, open ? meta | Models.DOOR_OPEN : meta & ~Models.DOOR_OPEN);
        }
    }

    private int getSlotAtMouse(float mx, float my, int width, int height) {
        float invY = height - my;
        int slotSize = 40, gap = 5;
        int startX = (width / 2) - ((slotSize + gap) * 8 / 2);
        
        if (invY >= 20 && invY <= 20+slotSize) {
            int col = (int)(mx - startX) / (slotSize+gap);
            if (col >= 0 && col < 8) return col;
        }
        if (invY >= 100 && invY <= 100 + (slotSize+gap)*3) {
            int col = (int)(mx - startX) / (slotSize+gap);
            int row = (int)(invY - 100) / (slotSize+gap);
            if (col >= 0 && col < 8 && row >= 0 && row < 3) return 8 + ((2-row) * 8) + col;
        }
        return -1;
    }
    
    /** One exact grid raycast from the eye along the view direction, out to the 6-block reach. */
    private RayHit castFromEye(Camera cam) {
        Vector3f dir = cam.getDirection();
        return Ray.cast(store, cam.position.x, cam.position.y, cam.position.z, dir.x, dir.y, dir.z, REACH);
    }

    /**
     * Places the selected hotbar item into the empty cell next to the clicked face of {@code hit}.
     * The item is consumed only when the block actually goes into the world. A torch takes its
     * meta from the clicked face and is refused (item kept) on a bottom face or on a block that
     * cannot hold it.
     */
    private void placeSelected(Camera camera, RayHit hit) {
        int x = hit.adjX(), y = hit.adjY(), z = hit.adjZ();
        ItemStack stack = inventory.items[selectedSlot];
        if (stack == null) return;
        if (stack.type == Models.DOOR_ID) {
            if (placeDoor(camera, x, y, z)) inventory.consume(selectedSlot);
            return;
        }
        int meta = 0;
        if (stack.type == Models.TORCH_ID) {
            meta = Torches.metaFor(hit.face());
            if (meta < 0 || !Torches.canAttach(store, hit.x(), hit.y(), hit.z())) return;
        }
        camera.bodyBox(bodyScratch);
        if (Placement.tryPlace(store, stack.type, meta, x, y, z, bodyScratch, pushScratch)) {
            inventory.consume(selectedSlot);
            applyPush(camera, pushScratch);
        }
    }

    /**
     * Interim two-cell door placement (Task 9 replaces it): closed lower half at (x, y, z), upper
     * half flagged DOOR_UPPER above it. Refused, leaving the world unchanged, when the upper cell
     * is taken or either half would overlap the player.
     */
    private boolean placeDoor(Camera camera, int x, int y, int z) {
        if (!store.isAir(x, y, z) || !store.isAir(x, y + 1, z)) return false;
        camera.bodyBox(bodyScratch);
        int before = Collision.collect(store, bodyScratch, doorPool, 0);
        store.set(x, y, z, Models.DOOR_ID, 0);
        store.set(x, y + 1, z, Models.DOOR_ID, Models.DOOR_UPPER);
        if (Collision.collect(store, bodyScratch, doorPool, 0) > before) {
            store.remove(x, y, z);
            store.remove(x, y + 1, z);
            return false;
        }
        return true;
    }

    /** Moves the camera by a push-out displacement, cancelling a fall when the push lifts it. */
    private static void applyPush(Camera camera, Vector3f push) {
        camera.position.add(push);
        if (push.y > 0f && camera.verticalVelocity < 0f) camera.verticalVelocity = 0f;
    }
    
    public static void main(String[] args) { new VoxelEngine().run(); }
}
