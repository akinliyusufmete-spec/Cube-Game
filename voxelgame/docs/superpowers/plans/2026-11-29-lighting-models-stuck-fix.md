# Torch lighting, shaped block models, and the stuck-in-block fix — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make building feel solid (the player can never stay stuck in a block), give torches flood-filled light that fades over 8 blocks and stops at walls, and let blocks have their own shapes — starting with a real torch and a real door.

**Architecture:** All new gameplay logic goes in a new GL-free package `voxelgame.core` (cell maths, block store, models, collision, push-out, raycast, light grid, mesh building) so it can be unit-tested without OpenGL. The live default-package renderer (`VoxelEngine`, `Camera`, `HUD`, `Shader`, `Texture`, `BlockData`) keeps its structure and calls into `voxelgame.core`. `voxelgame.physics.AABB` is reused as-is; the rest of the legacy `voxelgame.world.*` / `voxelgame.engine.*` sub-package stays unused and untouched.

**Tech Stack:** Java 17, Maven, LWJGL 3.3.3, JOML 1.10.5, OpenGL 3.3 core, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-11-29-lighting-models-stuck-fix-design.md`

All file paths below are relative to the Maven project directory `voxelgame/` (run `mvn` there). `git` commands are written for the repository root, one level up, which is why they carry a `voxelgame/` prefix.

## Global Constraints

- Java 17, Maven, LWJGL 3.3.3, JOML, OpenGL 3.3 core. macOS needs `-XstartOnFirstThread`.
- **The game cannot be run in the cloud container**: the pom declares only `natives-macos-arm64` and there is no display. `mvn test` and `mvn compile` work there; every visual/behavioural check (acceptance scenarios 1–13) must be run by the project owner on their Mac. Never claim a visual scenario passes from the container.
- Keep the live default-package renderer and its structure. Do not switch to the legacy `voxelgame.world.*` package; do not modify it.
- Keep the HUD working: it shares the shader, keeps its own 6-float vertex layout, and uses atlas slot 10 for slot backgrounds and the crosshair. Slot 10 must not be overwritten.
- Cell conversion is `cell = floor(pos + 0.5)` everywhere — block centres are on integers, each cell spans ±0.5. No `(int)` casts on world coordinates anywhere, including the window title.
- Light: level 9 at the torch cell, `level = max(0, 9 - steps)`, so light reaches 8 cells and is gone at 9. Only opaque full blocks stop it. Overlapping torches take the **maximum**, never the sum.
- Brightness: `0.7 + 0.45 × ease(level/9) × warm`, `ease(x) = x*x`, `warm = (1.0, 0.82, 0.55)`. The 0.7 base applies everywhere; torches only add.
- Model boxes are measured in 1/16 units from the cell's bottom-left-back corner (cell min = `cell - 0.5`).
- Torch: 2/16 wide × 10/16 tall × 2/16 deep, centred horizontally. Wall torches tilt 25°, base 3.25/16 above the cell bottom. Non-solid.
- Door: 3/16 thick, full cell wide, two cells tall.
- Reach is 6 blocks. Player body: half-width 0.3, 1.8 tall, eye at the top (`position.y`), feet at `position.y - 1.8`.
- Block ids stay as live `BlockData` defines them (0 Grass … 6 Leaves, 7 Glass, 8 Torch, 9 Door). Absence from the store means air; `BlockStore.AIR == -1`.
- No frame-rate regression with 20 torches in a small build.
- **Java forbids named-package code from referencing default-package classes.** Everything under `voxelgame.core` (and its tests) may only use `voxelgame.*`, `org.joml.*`, and the JDK. `BlockData` therefore moves into `voxelgame.core` in Task 1; the default-package renderer imports it from there. Anything that must touch a default-package class (`ItemEntity`, `Camera`, `Texture`) is tested from a test class in the default package.
- **`BlockData.get(id)` falls back to Grass for unknown ids, including `BlockStore.AIR` (-1).** Always test for air (`id == BlockStore.AIR` / `store.isAir`) before asking `BlockData`, `Models` or `Torches` about a block.

## Review Focus

These are implied by the spec but easy to leave untested. Each has a test in the task that owns the code.

1. **A refused placement must not consume the item** — on every path: simple block, torch, door (Tasks 7, 8, 9).
2. **One block supporting several torches** — breaking it must drop *every* attached torch and clear all their light, not just the first (Task 8).
3. **Building outside the lit grid's bounds** must grow the grid rather than throw or silently drop light (Task 10).
4. **A door whose upper cell is blocked** must place nothing and keep the item (Task 9).
5. **Dropped items and the third-person player** must read the new store, not the removed `List<Vector4f>` — the signature change has to reach `ItemEntity` (Task 4).

---

### Task 1: Build setup and cell maths

**Files:**
- Modify: `pom.xml`
- Create: `.gitignore` (at repo root, i.e. `../.gitignore`)
- Create: `src/main/java/voxelgame/core/Cells.java`
- Create: `src/main/java/voxelgame/core/package-info.java`
- Move: `src/main/java/BlockData.java` → `src/main/java/voxelgame/core/BlockData.java` (`git mv`, add `package voxelgame.core;`, keep the API identical)
- Modify: `src/main/java/HUD.java`, `src/main/java/Inventory.java`, `src/main/java/VoxelEngine.java` (add `import voxelgame.core.BlockData;`)
- Test: `src/test/java/voxelgame/core/CellsTest.java`

**Interfaces:**
- Consumes: nothing.
- Produces: `Cells.cellOf(float) -> int`, `Cells.minOf(int) -> float`; `voxelgame.core.BlockData` (moved, unchanged API: `BlockData.get(int)`, `BlockData.blocks`, `BlockData.Block` fields `id, name, isTransparent, isSolid, isLightSource, texSide, texTop, texBottom`).

- [ ] **Step 1: Untrack build output and add `.gitignore`**

`target/` and `.DS_Store` are committed. Create `.gitignore` at the repo root with `target/`, `.DS_Store`, `*.class`, then `git rm -r --cached voxelgame/target` and `git rm --cached voxelgame/.DS_Store voxelgame/src/main/resources/textures/.DS_Store`. Every later commit depends on this being done first.

- [ ] **Step 2: Add JUnit 5 and Surefire to `pom.xml`**

Add `org.junit.jupiter:junit-jupiter:5.10.2` with `<scope>test</scope>`, and a `<build><plugins>` entry pinning `maven-surefire-plugin` to `3.2.5` (the default binding is 2.12.4 and will not run JUnit 5 tests).

- [ ] **Step 3: Write the failing test**

```java
class CellsTest {
    @Test void cellOfRoundsHalvesUpAndHandlesNegatives() {
        assertEquals(0, Cells.cellOf(0.0f));
        assertEquals(0, Cells.cellOf(0.49f));
        assertEquals(1, Cells.cellOf(0.5f));
        assertEquals(0, Cells.cellOf(-0.4f));
        assertEquals(-1, Cells.cellOf(-0.6f));
        assertEquals(-1, Cells.cellOf(-1.5f));
        assertEquals(-2, Cells.cellOf(-1.6f));
        assertEquals(8, Cells.cellOf(7.5f));
    }
    @Test void minOfIsHalfBelowTheCentre() {
        assertEquals(-2.5f, Cells.minOf(-2), 1e-6f);
        assertEquals(6.5f, Cells.minOf(7), 1e-6f);
    }
}
```

- [ ] **Step 4: Run test to verify it fails**

Run: `mvn -q test -Dtest=CellsTest`
Expected: FAIL — `Cells` does not exist.

- [ ] **Step 5: Implement `voxelgame.core.Cells`**

`public static int cellOf(float p)` returns `(int) Math.floor(p + 0.5f)`; `public static float minOf(int cell)` returns `cell - 0.5f`. Add `package-info.java` with a one-line javadoc: this package is the live world/physics/lighting system; `voxelgame.world` is unused legacy kept for reference.

- [ ] **Step 6: Run test to verify it passes**

Run: `mvn -q test -Dtest=CellsTest`
Expected: PASS.

- [ ] **Step 7: Move `BlockData` into `voxelgame.core`**

`git mv` it, add the `package` line, and add `import voxelgame.core.BlockData;` to `HUD`, `Inventory` and `VoxelEngine` (the only default-package users). No behaviour change.

- [ ] **Step 8: Verify everything still compiles and passes**

Run: `mvn -q test`
Expected: BUILD SUCCESS.

- [ ] **Step 9: Commit**

```bash
git add .gitignore voxelgame/pom.xml voxelgame/src
git commit -m "build: add JUnit 5, ignore build output, add cell maths, move BlockData into voxelgame.core"
```

---

### Task 2: Block store

**Files:**
- Create: `src/main/java/voxelgame/core/Cell.java`
- Create: `src/main/java/voxelgame/core/BlockStore.java`
- Test: `src/test/java/voxelgame/core/BlockStoreTest.java`

**Interfaces:**
- Consumes: `Cells`.
- Produces: `record Cell(int x, int y, int z)`; `BlockStore` with
  `public static final int AIR = -1`,
  `void set(int x, int y, int z, int id, int meta)`,
  `void remove(int x, int y, int z)`,
  `int id(int x, int y, int z)`,
  `int meta(int x, int y, int z)`,
  `boolean isAir(int x, int y, int z)`,
  `Iterable<Cell> cells()`,
  `int size()`,
  `boolean isEmpty()`,
  `int minX() / maxX() / minY() / maxY() / minZ() / maxZ()`.

- [ ] **Step 1: Write the failing test**

```java
class BlockStoreTest {
    @Test void absentCellsAreAirNotBlockZero() {
        BlockStore s = new BlockStore();
        assertEquals(BlockStore.AIR, s.id(0, 0, 0));
        assertTrue(s.isAir(0, 0, 0));
        s.set(0, 0, 0, 0, 0);                 // id 0 is Grass, a real block
        assertFalse(s.isAir(0, 0, 0));
        assertEquals(0, s.id(0, 0, 0));
    }
    @Test void storesIdAndMetaAtNegativeCoordinates() {
        BlockStore s = new BlockStore();
        s.set(-3, -2, -9, 9, 6);
        assertEquals(9, s.id(-3, -2, -9));
        assertEquals(6, s.meta(-3, -2, -9));
        s.remove(-3, -2, -9);
        assertEquals(BlockStore.AIR, s.id(-3, -2, -9));
        assertEquals(0, s.meta(-3, -2, -9));
    }
    @Test void boundsCoverEveryCellEverSetAndDoNotShrink() {
        BlockStore s = new BlockStore();
        assertTrue(s.isEmpty());
        s.set(-8, -2, 7, 0, 0);
        s.set(4, 11, -1, 5, 0);
        assertEquals(-8, s.minX()); assertEquals(4, s.maxX());
        assertEquals(-2, s.minY()); assertEquals(11, s.maxY());
        assertEquals(-1, s.minZ()); assertEquals(7, s.maxZ());
        s.remove(4, 11, -1);
        assertEquals(11, s.maxY());           // bounds never shrink
        assertEquals(1, s.size());
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=BlockStoreTest`
Expected: FAIL — `BlockStore` does not exist.

- [ ] **Step 3: Implement `Cell` and `BlockStore`**

`Cell` is a plain record used as the map key. `BlockStore` wraps a `HashMap<Cell, Integer>` whose value packs state as `(meta << 8) | id`. Bounds are tracked on `set` and deliberately never shrink (a slightly oversized light grid is harmless); document that in a comment.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=BlockStoreTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add voxelgame/src/main/java/voxelgame/core voxelgame/src/test
git commit -m "feat: add integer-cell block store with metadata"
```

---

### Task 3: Block models

**Files:**
- Create: `src/main/java/voxelgame/core/Face.java`
- Create: `src/main/java/voxelgame/core/PixelRect.java`
- Create: `src/main/java/voxelgame/core/BlockBox.java`
- Create: `src/main/java/voxelgame/core/BlockModel.java`
- Create: `src/main/java/voxelgame/core/Models.java`
- Test: `src/test/java/voxelgame/core/ModelsTest.java`

**Interfaces:**
- Consumes: `Cells`, `voxelgame.physics.AABB`.
- Produces:
  - `enum Face { EAST(1,0,0), WEST(-1,0,0), UP(0,1,0), DOWN(0,-1,0), SOUTH(0,0,1), NORTH(0,0,-1) }` with `int dx, dy, dz`, `Face opposite()`, `static Face[] VALUES`.
  - `record PixelRect(int u0, int v0, int u1, int v1)` — texture pixels, v measured from the texture's top.
  - `record BlockBox(int ox, int oy, int oz, int w, int h, int d, boolean collides, PixelRect sideCrop, PixelRect topCrop, PixelRect bottomCrop)` plus `static BlockBox of(int ox, int oy, int oz, int w, int h, int d)` (collides = true, crops null).
  - `record BlockModel(java.util.List<BlockBox> boxes)` with `static AABB worldBox(BlockBox b, int cx, int cy, int cz, AABB out)`.
  - `Models`: `static BlockModel draw(int id, int meta)`, `static java.util.List<BlockBox> selection(int id, int meta)`, `static java.util.List<BlockBox> collision(int id, int meta)`, `static void applyTransform(int id, int meta, org.joml.Matrix4f model)` (post-multiplies onto `model` in **cell-centred space**: origin at the cell centre, cell spans ±0.5 — the same space `MeshBuilder` emits vertices in), and the meta constants
    `TORCH_FLOOR = 0`, `TORCH_WALL_EAST = 1`, `TORCH_WALL_WEST = 2`, `TORCH_WALL_SOUTH = 3`, `TORCH_WALL_NORTH = 4`,
    `DOOR_OPEN = 1`, `DOOR_UPPER = 2`, `static int doorFacing(int meta)`, `static boolean doorOpen(int meta)`, `static boolean doorUpper(int meta)`.

Torch wall meta names the direction **from the supporting block toward the torch cell**, so `TORCH_WALL_EAST` means the wall is on the torch's −x side and the torch leans toward +x.

Door facing is the direction the placer was looking (0 = N/−z, 1 = E/+x, 2 = S/+z, 3 = W/−x), stored in bits 2–3. The closed panel sits on the cell edge nearest the placer, `(facing + 2) & 3`; the open panel sits on `(closedSide + 1) & 3`, which puts the hinge on the placer's left.

- [ ] **Step 1: Write the failing test**

```java
class ModelsTest {
    @Test void fullCubeSpansTheWholeCell() {
        AABB b = BlockModel.worldBox(Models.draw(5, 0).boxes().get(0), -2, 3, -1, new AABB());
        assertEquals(-2.5f, b.minX, 1e-6f); assertEquals(-1.5f, b.maxX, 1e-6f);
        assertEquals(2.5f, b.minY, 1e-6f);  assertEquals(3.5f, b.maxY, 1e-6f);
        assertEquals(-1.5f, b.minZ, 1e-6f); assertEquals(-0.5f, b.maxZ, 1e-6f);
    }
    @Test void floorTorchIsThinTallAndCentred() {
        BlockBox t = Models.draw(8, Models.TORCH_FLOOR).boxes().get(0);
        assertEquals(7, t.ox()); assertEquals(0, t.oy()); assertEquals(7, t.oz());
        assertEquals(2, t.w()); assertEquals(10, t.h()); assertEquals(2, t.d());
        assertEquals(new PixelRect(7, 4, 9, 14), t.sideCrop());   // cols 7-8, rows 4-13
        assertEquals(new PixelRect(7, 4, 9, 6), t.topCrop());     // flame
        assertEquals(new PixelRect(7, 12, 9, 14), t.bottomCrop()); // stick
    }
    @Test void torchHasNoCollisionBoxes() {
        assertTrue(Models.collision(8, Models.TORCH_FLOOR).isEmpty());
        assertTrue(Models.collision(8, Models.TORCH_WALL_EAST).isEmpty());
    }
    @Test void wallTorchSelectionBoxEnclosesTheLean() {
        BlockBox b = Models.selection(8, Models.TORCH_WALL_EAST).get(0);
        assertEquals(0, b.ox()); assertEquals(6, b.w());   // from the -x wall, out far enough for a 25 deg lean
        assertEquals(3, b.oy()); assertEquals(10, b.h());  // base 3/16, top ~13/16
        assertEquals(7, b.oz()); assertEquals(2, b.d());
    }
    @Test void wallTorchLeansAwayFromItsWall() {
        Matrix4f m = new Matrix4f();
        Models.applyTransform(8, Models.TORCH_WALL_EAST, m);
        // torch bottom-centre and top-centre in cell-centred space (the model stands on the cell floor, y = -0.5)
        Vector3f base = m.transformPosition(new Vector3f(0f, -0.5f, 0f), new Vector3f());
        Vector3f top = m.transformPosition(new Vector3f(0f, -0.5f + 10 / 16f, 0f), new Vector3f());
        assertEquals(-0.5f + 3.25f / 16f, base.y, 1e-5f);
        assertTrue(base.x < 0f, "base sits back against the -x wall");
        assertTrue(top.x > base.x, "top leans out away from the wall");
        assertTrue(top.y > base.y);
    }
    @Test void floorTorchTransformIsIdentity() {
        Matrix4f m = new Matrix4f();
        Models.applyTransform(8, Models.TORCH_FLOOR, m);
        assertEquals(new Matrix4f(), m);
    }
    @Test void doorPanelSitsOnTheEdgeNearestThePlacerAndSwingsOnOpen() {
        BlockBox closedS = Models.collision(9, 2 << 2).get(0);            // placer looked +z
        assertEquals(0, closedS.oz()); assertEquals(3, closedS.d());      // panel on the -z edge
        assertEquals(0, closedS.ox()); assertEquals(16, closedS.w());
        assertEquals(16, closedS.h());
        BlockBox openS = Models.collision(9, (2 << 2) | Models.DOOR_OPEN).get(0);
        assertEquals(13, openS.ox()); assertEquals(3, openS.w());         // swung to the +x side
        assertEquals(16, openS.d());
    }
    @Test void doorHalvesCropOppositeHalvesOfTheTexture() {
        assertEquals(new PixelRect(0, 8, 16, 16), Models.draw(9, 2 << 2).boxes().get(0).sideCrop());
        assertEquals(new PixelRect(0, 0, 16, 8), Models.draw(9, (2 << 2) | Models.DOOR_UPPER).boxes().get(0).sideCrop());
    }
    @Test void metaAccessorsRoundTrip() {
        int meta = (3 << 2) | Models.DOOR_OPEN | Models.DOOR_UPPER;
        assertEquals(3, Models.doorFacing(meta));
        assertTrue(Models.doorOpen(meta));
        assertTrue(Models.doorUpper(meta));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=ModelsTest`
Expected: FAIL — `Models` does not exist.

- [ ] **Step 3: Implement `Face`, `PixelRect`, `BlockBox`, `BlockModel`, `Models`**

`BlockModel.worldBox` maps sixteenths to world: `min = Cells.minOf(cell) + off/16f`, `max = min + size/16f`. In `Models`, ids 0–7 return a shared single-box full cube with null crops; `collision` returns an empty list whenever `BlockData.get(id).isSolid` is false. `applyTransform` is JOML only (no GL): for wall metas, translate to the cell-local pivot (base centre, 3.25/16 up, pushed back toward the wall), rotate 25° about the horizontal axis that leans the top away from the wall, chosen per facing.

The wall-torch selection box numbers come from the lean: a 10/16 torch at 25° reaches `10·cos25° ≈ 9.06` up from its 3/16 base (top ≈ 12.1/16, box 3→13) and `10·sin25° ≈ 4.2` out, plus 2/16 thickness (box 0→6 along the wall normal).

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=ModelsTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add voxelgame/src/main/java/voxelgame/core voxelgame/src/test
git commit -m "feat: define block models as boxes measured in sixteenths"
```

---

### Task 4: Collision against real shapes

**Files:**
- Create: `src/main/java/voxelgame/core/Collision.java`
- Modify: `src/main/java/Camera.java`
- Modify: `src/main/java/ItemEntity.java`
- Modify: `src/main/java/VoxelEngine.java` (minimum needed to keep the game compiling and drawing; see Step 5)
- Test: `src/test/java/voxelgame/core/CollisionTest.java`
- Test: `src/test/java/ItemEntityTest.java` (default package — `ItemEntity` is a default-package class)

**Interfaces:**
- Consumes: `BlockStore`, `Models`, `BlockModel`, `AABB`.
- Produces:
  - `Collision.collect(BlockStore store, AABB region, java.util.List<AABB> pool, int start) -> int` — fills `pool` from `start` with world-space collision boxes overlapping `region`, reusing pooled boxes, and returns the new count.
  - `Camera.update(long window, float deltaTime, BlockStore store)` (replaces the `List<Vector4f>` parameter), `Camera.bodyBox(AABB out) -> AABB`, `public boolean onGround`.
  - `ItemEntity.update(float delta, BlockStore store)` (replaces the `List<Vector4f>` parameter).

- [ ] **Step 1: Write the failing test**

```java
class CollisionTest {
    private static AABB region(float x, float y, float z, float r) {
        return new AABB(x - r, y - r, z - r, x + r, y + r, z + r);
    }
    @Test void fullBlockContributesItsWholeCell() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        List<AABB> pool = new ArrayList<>();
        assertEquals(1, Collision.collect(s, region(0, 0, 0, 0.6f), pool, 0));
        assertEquals(-0.5f, pool.get(0).minX, 1e-6f);
        assertEquals(0.5f, pool.get(0).maxY, 1e-6f);
    }
    @Test void torchesContributeNothing() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        assertEquals(0, Collision.collect(s, region(0, 0, 0, 0.6f), new ArrayList<>(), 0));
    }
    @Test void doorContributesOnlyItsThinPanel() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 9, 2 << 2);
        List<AABB> pool = new ArrayList<>();
        assertEquals(1, Collision.collect(s, region(0, 0, 0, 0.6f), pool, 0));
        assertEquals(3 / 16f, pool.get(0).maxZ - pool.get(0).minZ, 1e-5f);
    }
    @Test void distantBlocksAreNotCollected() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        s.set(9, 0, 0, 5, 0);
        assertEquals(1, Collision.collect(s, region(0, 0, 0, 0.6f), new ArrayList<>(), 0));
    }
}

// src/test/java/ItemEntityTest.java  (default package, imports voxelgame.core.BlockStore)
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=CollisionTest`
Expected: FAIL — `Collision` does not exist and `ItemEntity.update` still takes a list.

- [ ] **Step 3: Implement `Collision.collect` and migrate `Camera` and `ItemEntity`**

`collect` iterates the integer cells the region covers (one extra cell below, so two-tall doors below the region are caught), skipping air and non-collidable boxes. `Camera` replaces `checkCollision(List<Vector4f>)` with a `Collision.collect` query over its own body box grown by 1, keeps the move-then-revert order (X, Z, Y), and sets `onGround` **only** when a downward move is blocked — a ceiling bump must no longer allow a jump. `ItemEntity` does the same for its 0.25-cube.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=CollisionTest`
Expected: PASS.

- [ ] **Step 5: Confirm the whole module still compiles**

Run: `mvn -q compile`
Expected: BUILD SUCCESS. `VoxelEngine` must be updated to construct a `BlockStore` and pass it to `camera.update` / `item.update`; the floor generator now calls `store.set(x, -2, z, 0, 0)`. The existing draw loop and click handlers must keep working until Tasks 7 and 12 replace them, so adapt them minimally to iterate `store.cells()` (block id from `store.id`, a door's open state from meta bit 0 instead of `doorStates`) rather than deleting them.

- [ ] **Step 6: Commit**

```bash
git add voxelgame/src
git commit -m "feat: collide against block model shapes near the player only"
```

---

### Task 5: Push-out — the stuck fix

**Files:**
- Create: `src/main/java/voxelgame/core/PushOut.java`
- Test: `src/test/java/voxelgame/core/PushOutTest.java`

**Interfaces:**
- Consumes: `BlockStore`, `Collision`, `AABB`.
- Produces: `PushOut.resolve(AABB body, BlockStore store, org.joml.Vector3f outDelta) -> boolean` — writes the displacement that frees `body` into `outDelta` and returns true; returns false and writes `(0,0,0)` when no candidate frees it. A body that already overlaps nothing returns true with `(0,0,0)`.

Rules: if any overlapping box's `minY` is at or below the body's feet (the player is standing in it, not bumping its side), always lift straight up onto the highest such box's `maxY`, even when a sideways move is shorter. Otherwise take the shortest of +x, −x, +z, −z, +y that reaches a fully free position. Never push down.

- [ ] **Step 1: Write the failing test**

```java
class PushOutTest {
    /** Eye-height body: half-width 0.3, 1.8 tall, eye at the top. */
    private static AABB body(float x, float eyeY, float z) {
        return new AABB(x - 0.3f, eyeY - 1.8f, z - 0.3f, x + 0.3f, eyeY, z + 0.3f);
    }
    @Test void freeBodyIsNotMoved() {
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0, 0.4f, 0), new BlockStore(), d));
        assertEquals(new Vector3f(), d);
    }
    @Test void blockAtTheFeetLiftsThePlayerOntoIt() {        // scenario 1
        BlockStore s = new BlockStore();
        s.set(0, -1, 0, 5, 0);                               // spans y -1.5..-0.5, feet at -1.4
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0, 0.4f, 0), s, d));
        assertEquals(0f, d.x, 1e-6f);
        assertEquals(0f, d.z, 1e-6f);
        assertEquals(0.9f, d.y, 1e-5f);                      // feet -1.4 -> block top -0.5
    }
    @Test void feetRuleWinsEvenWhenSidewaysIsShorter() {     // scenario 1, spec 8.8
        BlockStore s = new BlockStore();
        s.set(0, -1, 0, 5, 0);
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0.75f, 0.4f, 0), s, d)); // 0.05 sideways would clear it
        assertEquals(0.9f, d.y, 1e-5f);
        assertEquals(0f, d.x, 1e-6f);
    }
    @Test void blockAtHeadHeightPushesTheShortestWaySideways() {
        BlockStore s = new BlockStore();
        s.set(1, 0, 0, 5, 0);                                // spans x 0.5..1.5, above the feet
        Vector3f d = new Vector3f();
        assertTrue(PushOut.resolve(body(0.3f, 0.4f, 0), s, d));
        assertEquals(-0.1f, d.x, 1e-5f);
        assertEquals(0f, d.y, 1e-6f);
    }
    @Test void neverPushesDown() {
        BlockStore s = new BlockStore();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) s.set(x, 1, z, 5, 0);
        s.set(0, -1, 0, 5, 0);
        Vector3f d = new Vector3f();
        PushOut.resolve(body(0, 0.4f, 0), s, d);
        assertTrue(d.y >= 0f, "a blocked lift must not become a downward push");
    }
    @Test void fullyEnclosedBodyReportsFailure() {
        BlockStore s = new BlockStore();
        for (int x = -1; x <= 1; x++)
            for (int y = -2; y <= 2; y++)
                for (int z = -1; z <= 1; z++) s.set(x, y, z, 5, 0);
        Vector3f d = new Vector3f();
        assertFalse(PushOut.resolve(body(0, 0.4f, 0), s, d));
        assertEquals(new Vector3f(), d);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=PushOutTest`
Expected: FAIL — `PushOut` does not exist.

- [ ] **Step 3: Implement `PushOut.resolve`**

Collect overlapping boxes with `Collision.collect`. If any has `minY <= body.minY + 1e-4f`, the candidate is a lift to the highest such `maxY`; take it when the lifted body is free. Otherwise build the four sideways candidates and the lift, each just far enough to clear every overlapping box along that axis, discard any whose resulting body still overlaps something, and take the smallest remaining distance.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=PushOutTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add voxelgame/src
git commit -m "feat: push the player out of blocks, lifting when a block is at the feet"
```

---

### Task 6: Exact raycast with faces

**Files:**
- Create: `src/main/java/voxelgame/core/RayHit.java`
- Create: `src/main/java/voxelgame/core/Ray.java`
- Test: `src/test/java/voxelgame/core/RayTest.java`

**Interfaces:**
- Consumes: `BlockStore`, `Models`, `BlockModel`, `Cells`, `Face`, `AABB`.
- Produces:
  - `record RayHit(int x, int y, int z, Face face, float distance)` with `int adjX()`, `int adjY()`, `int adjZ()` — the cell on the other side of the hit face (the hit cell itself when `face` is null, i.e. the ray began inside the shape).
  - `Ray.cast(BlockStore store, float ox, float oy, float oz, float dx, float dy, float dz, float maxDist) -> RayHit` (null when nothing is hit). Amanatides–Woo traversal in the centre-on-integer convention, slab-testing each cell's `Models.selection` boxes.

- [ ] **Step 1: Write the failing test**

```java
class RayTest {
    @Test void hitsTheFaceItIsAimedAt() {                    // scenario 3
        BlockStore s = new BlockStore();
        s.set(3, 0, 0, 5, 0);
        RayHit h = Ray.cast(s, 0, 0, 0, 1, 0, 0, 6);
        assertNotNull(h);
        assertEquals(3, h.x());
        assertEquals(Face.WEST, h.face());
        assertEquals(2.5f, h.distance(), 1e-4f);
        assertEquals(2, h.adjX());                            // placing never goes diagonal
        assertEquals(0, h.adjY());
        assertEquals(0, h.adjZ());
    }
    @Test void worksAtNegativeCoordinates() {                 // scenario 12
        BlockStore s = new BlockStore();
        s.set(-4, -2, -3, 0, 0);
        RayHit h = Ray.cast(s, -0.2f, -1.6f, -3.1f, -1, -0.1f, 0, 6);
        assertNotNull(h);
        assertEquals(-4, h.x());
        assertEquals(-2, h.y());
        assertEquals(-3, h.z());
    }
    @Test void stopsAtTheReachLimit() {
        BlockStore s = new BlockStore();
        s.set(7, 0, 0, 5, 0);
        assertNull(Ray.cast(s, 0, 0, 0, 1, 0, 0, 6));
    }
    @Test void missesTheGapBesideAThinTorch() {
        BlockStore s = new BlockStore();
        s.set(3, 0, 0, 8, Models.TORCH_FLOOR);                // 2/16 wide, centred
        assertNull(Ray.cast(s, 0, 0.35f, 0, 1, 0, 0, 6));     // above the 10/16 torch top
        assertNotNull(Ray.cast(s, 0, -0.2f, 0, 1, 0, 0, 6));  // through the torch body
    }
    @Test void aimsPastTheOpenSideOfADoor() {
        BlockStore s = new BlockStore();
        s.set(3, 0, 0, 9, 2 << 2);                            // closed: panel on the -z edge
        assertNotNull(Ray.cast(s, 3, 0, -3, 0, 0, 1, 6));
        s.set(3, 0, 0, 9, (2 << 2) | Models.DOOR_OPEN);       // open: panel swung to the +x edge
        assertNull(Ray.cast(s, 3, 0, -3, 0, 0, 1, 6), "through the empty middle of the cell");
        assertNotNull(Ray.cast(s, 3.45f, 0, -3, 0, 0, 1, 6), "along the open panel");
    }
    @Test void doesNotSkipBlockCornersOnDiagonalRays() {
        BlockStore s = new BlockStore();
        s.set(1, 1, 0, 5, 0);
        assertNotNull(Ray.cast(s, 0, 0, 0, 0.7071f, 0.7071f, 0, 6));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=RayTest`
Expected: FAIL — `Ray` does not exist.

- [ ] **Step 3: Implement `Ray.cast` and `RayHit`**

Port the traversal from `voxelgame.world.Raycast` but convert to this project's convention: the starting cell is `Cells.cellOf(o)` and a cell's bounds are `cell ± 0.5`, so the first boundary distances use `Cells.minOf(cell)` rather than `floor(o)`. Slab-test the cell's `Models.selection` boxes via `BlockModel.worldBox`, returning the nearest face hit.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=RayTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add voxelgame/src
git commit -m "feat: exact grid raycast returning the hit face and block shape"
```

---

### Task 7: Placement and breaking rules

**Files:**
- Modify: `src/main/java/VoxelEngine.java`
- Create: `src/main/java/voxelgame/core/Placement.java`
- Test: `src/test/java/voxelgame/core/PlacementTest.java`

**Interfaces:**
- Consumes: `BlockStore`, `Models`, `PushOut`, `Collision`, `Ray`, `RayHit`, `AABB`.
- Produces: `Placement.tryPlace(BlockStore store, int id, int meta, int cx, int cy, int cz, AABB body, org.joml.Vector3f outPush) -> boolean` — refuses when the cell is occupied; places and writes any required player displacement into `outPush` otherwise; returns false without touching the store when the block cannot be placed. Non-solid blocks skip the body check.

`VoxelEngine` consumes it: right-click places at `hit.adjX/Y/Z()`, left-click breaks at `hit.x/y/z()`, the item is consumed **only** when `tryPlace` returns true, `PushOut.resolve` also runs once per frame before movement, and the window title uses `Cells.cellOf` instead of `(int)` casts.

- [ ] **Step 1: Write the failing test**

```java
class PlacementTest {
    private static AABB body(float x, float eyeY, float z) {
        return new AABB(x - 0.3f, eyeY - 1.8f, z - 0.3f, x + 0.3f, eyeY, z + 0.3f);
    }
    @Test void refusesToStackIntoAnOccupiedCell() {           // scenario 4
        BlockStore s = new BlockStore();
        s.set(2, 0, 0, 5, 0);
        assertFalse(Placement.tryPlace(s, 3, 0, 2, 0, 0, body(0, 0.4f, 0), new Vector3f()));
        assertEquals(5, s.id(2, 0, 0), "the existing block is untouched");
    }
    @Test void placingAtTheFeetPlacesAndLiftsThePlayer() {    // scenario 2
        BlockStore s = new BlockStore();
        Vector3f push = new Vector3f();
        assertTrue(Placement.tryPlace(s, 5, 0, 0, -1, 0, body(0, 0.4f, 0), push));
        assertEquals(5, s.id(0, -1, 0));
        assertEquals(0.9f, push.y, 1e-5f);
    }
    @Test void refusesAndPlacesNothingWhenThePlayerCannotBeFreed() {  // Review Focus 1
        BlockStore s = new BlockStore();
        // A 1-wide shaft around the player: wall ring at x,z = +-1 for y -2..0, ceiling over 3x3 at y = 1.
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            s.set(x, 1, z, 5, 0);
            if (x != 0 || z != 0) for (int y = -2; y <= 0; y++) s.set(x, y, z, 5, 0);
        }
        s.remove(0, -1, 0);                                    // target cell stays empty
        Vector3f push = new Vector3f();
        assertFalse(Placement.tryPlace(s, 5, 0, 0, -1, 0, body(0, 0.4f, 0), push));
        assertTrue(s.isAir(0, -1, 0), "a refused placement must not change the world");
        assertEquals(new Vector3f(), push);
    }
    @Test void nonSolidBlocksIgnoreThePlayerEntirely() {
        BlockStore s = new BlockStore();
        Vector3f push = new Vector3f();
        assertTrue(Placement.tryPlace(s, 8, Models.TORCH_FLOOR, 0, 0, 0, body(0, 0.4f, 0), push));
        assertEquals(new Vector3f(), push);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=PlacementTest`
Expected: FAIL — `Placement` does not exist.

- [ ] **Step 3: Implement `Placement.tryPlace`**

Check occupancy first. For solid blocks, write the block, test the body against the new world, and if it overlaps, run `PushOut.resolve`; on failure remove the block again and return false, so a refusal leaves the store exactly as it was.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=PlacementTest`
Expected: PASS.

- [ ] **Step 5: Wire `VoxelEngine` to the new raycast, placement and breaking**

Replace the stepped `raycast` method and both mouse handlers: one `Ray.cast` per click, place at the adjacent cell, break at the hit cell, drop the broken block as an `ItemEntity` at the cell centre, apply `outPush` to `camera.position` and zero `camera.verticalVelocity` when the push is upward, and call `PushOut.resolve` once per frame before `camera.update`. Delete `doorStates` and the old `toggleDoor`; door behaviour arrives in Task 9.

- [ ] **Step 6: Verify the module compiles and all tests pass**

Run: `mvn -q test`
Expected: BUILD SUCCESS.

- [ ] **Step 7: Commit**

```bash
git add voxelgame/src
git commit -m "feat: place against the clicked face, refuse occupied cells, never leave the player stuck"
```

---

### Task 8: Torches

**Files:**
- Modify: `src/main/java/VoxelEngine.java`
- Create: `src/main/java/voxelgame/core/Torches.java`
- Test: `src/test/java/voxelgame/core/TorchesTest.java`

**Interfaces:**
- Consumes: `BlockStore`, `Models`, `Face`, `BlockData`.
- Produces:
  - `Torches.metaFor(Face clickedFace) -> int` — `TORCH_FLOOR` for `UP`, the matching wall meta for the four sides, `-1` for `DOWN` (no ceiling torches).
  - `Torches.canAttach(BlockStore store, int sx, int sy, int sz) -> boolean` — true only for opaque full blocks (ids 0–5); false for glass, leaves, doors, torches and air.
  - `Torches.supportCell(int cx, int cy, int cz, int meta, int[] out3)` — the cell a torch of this meta hangs on.
  - `Torches.collectDependents(BlockStore store, int cx, int cy, int cz, java.util.List<Cell> out)` — every torch cell supported by the block at `(cx,cy,cz)`.

- [ ] **Step 1: Write the failing test**

```java
class TorchesTest {
    @Test void clickedFaceChoosesFloorOrWallMeta() {          // scenario 8
        assertEquals(Models.TORCH_FLOOR, Torches.metaFor(Face.UP));
        assertEquals(Models.TORCH_WALL_EAST, Torches.metaFor(Face.EAST));
        assertEquals(Models.TORCH_WALL_NORTH, Torches.metaFor(Face.NORTH));
        assertEquals(-1, Torches.metaFor(Face.DOWN));
    }
    @Test void torchesAttachOnlyToOpaqueFullBlocks() {        // Review Focus (spec 8.3)
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);                                  // stone
        s.set(1, 0, 0, 7, 0);                                  // glass
        s.set(2, 0, 0, 6, 0);                                  // leaves
        s.set(3, 0, 0, 9, 0);                                  // door
        s.set(4, 0, 0, 8, Models.TORCH_FLOOR);                 // torch
        assertTrue(Torches.canAttach(s, 0, 0, 0));
        assertFalse(Torches.canAttach(s, 1, 0, 0));
        assertFalse(Torches.canAttach(s, 2, 0, 0));
        assertFalse(Torches.canAttach(s, 3, 0, 0));
        assertFalse(Torches.canAttach(s, 4, 0, 0));
        assertFalse(Torches.canAttach(s, 5, 0, 0));            // air
    }
    @Test void supportCellIsBelowAFloorTorchAndBehindAWallTorch() {
        int[] out = new int[3];
        Torches.supportCell(2, 3, 4, Models.TORCH_FLOOR, out);
        assertArrayEquals(new int[]{2, 2, 4}, out);
        Torches.supportCell(2, 3, 4, Models.TORCH_WALL_EAST, out);
        assertArrayEquals(new int[]{1, 3, 4}, out);            // wall on the -x side
    }
    @Test void breakingOneBlockCollectsEveryTorchItSupports() {   // Review Focus 2
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        s.set(0, 1, 0, 8, Models.TORCH_FLOOR);
        s.set(1, 0, 0, 8, Models.TORCH_WALL_EAST);
        s.set(-1, 0, 0, 8, Models.TORCH_WALL_WEST);
        s.set(0, 0, 1, 8, Models.TORCH_WALL_SOUTH);
        s.set(0, 0, -1, 8, Models.TORCH_WALL_NORTH);
        List<Cell> out = new ArrayList<>();
        Torches.collectDependents(s, 0, 0, 0, out);
        assertEquals(5, out.size());
    }
    @Test void aTorchOnAnotherBlockIsNotCollected() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 5, 0);
        s.set(5, 1, 0, 8, Models.TORCH_FLOOR);
        List<Cell> out = new ArrayList<>();
        Torches.collectDependents(s, 0, 0, 0, out);
        assertTrue(out.isEmpty());
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=TorchesTest`
Expected: FAIL — `Torches` does not exist.

- [ ] **Step 3: Implement `Torches`**

`canAttach` returns false for air first (`BlockData.get(-1)` falls back to Grass), then reads `BlockData.get(id)` and requires `isSolid && !isTransparent`, which excludes glass, leaves, torch and door as registered today.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=TorchesTest`
Expected: PASS.

- [ ] **Step 5: Wire torch placement and support-breaking into `VoxelEngine`**

When the held item is id 8: compute `Torches.metaFor(hit.face())`, refuse without consuming the item if it is `-1` or `!Torches.canAttach(...)` on the hit cell, otherwise place at the adjacent cell. When breaking any block, call `Torches.collectDependents` first and remove each dependent torch, dropping one torch item per torch.

- [ ] **Step 6: Verify the module compiles and all tests pass**

Run: `mvn -q test`
Expected: BUILD SUCCESS.

- [ ] **Step 7: Commit**

```bash
git add voxelgame/src
git commit -m "feat: floor and wall torches that break with their support block"
```

---

### Task 9: Doors

**Files:**
- Modify: `src/main/java/VoxelEngine.java`
- Create: `src/main/java/voxelgame/core/Doors.java`
- Test: `src/test/java/voxelgame/core/DoorsTest.java`

**Interfaces:**
- Consumes: `BlockStore`, `Models`, `Placement`, `AABB`.
- Produces:
  - `Doors.facingFromYaw(float yaw) -> int` — 0 N, 1 E, 2 S, 3 W, snapped to the nearest of four, matching `Camera`'s yaw convention (`front.x = cos(yaw)`, `front.z = sin(yaw)`).
  - `Doors.tryPlace(BlockStore store, int cx, int cy, int cz, float yaw, AABB body) -> boolean` — both cells must be air and clear of the body; places lower and upper halves or nothing at all.
  - `Doors.toggle(BlockStore store, int cx, int cy, int cz)` — flips both halves.
  - `Doors.breakBoth(BlockStore store, int cx, int cy, int cz)` — removes both halves.
  - `Doors.otherHalfY(int cy, int meta) -> int`.

- [ ] **Step 1: Write the failing test**

```java
class DoorsTest {
    private static AABB body(float x, float eyeY, float z) {
        return new AABB(x - 0.3f, eyeY - 1.8f, z - 0.3f, x + 0.3f, eyeY, z + 0.3f);
    }
    @Test void yawSnapsToFourFacings() {
        assertEquals(1, Doors.facingFromYaw(0f));      // looking +x
        assertEquals(2, Doors.facingFromYaw(90f));     // looking +z
        assertEquals(3, Doors.facingFromYaw(180f));    // looking -x
        assertEquals(0, Doors.facingFromYaw(-90f));    // looking -z
        assertEquals(1, Doors.facingFromYaw(40f));
    }
    @Test void placingMakesTwoHalvesFacingThePlayer() {   // scenario 10
        BlockStore s = new BlockStore();
        assertTrue(Doors.tryPlace(s, 4, 0, 4, 90f, body(0, 0.4f, 0)));
        assertEquals(9, s.id(4, 0, 4));
        assertEquals(9, s.id(4, 1, 4));
        assertEquals(2, Models.doorFacing(s.meta(4, 0, 4)));
        assertFalse(Models.doorUpper(s.meta(4, 0, 4)));
        assertTrue(Models.doorUpper(s.meta(4, 1, 4)));
    }
    @Test void blockedUpperCellPlacesNothing() {          // Review Focus 4
        BlockStore s = new BlockStore();
        s.set(4, 1, 4, 5, 0);
        assertFalse(Doors.tryPlace(s, 4, 0, 4, 90f, body(0, 0.4f, 0)));
        assertTrue(s.isAir(4, 0, 4), "no half may be placed when the top cell is blocked");
    }
    @Test void aDoorOverlappingThePlayerIsRefused() {
        BlockStore s = new BlockStore();
        // yaw 180 -> facing W -> panel on the +x edge (x 0.3125..0.5); a body spanning x -0.1..0.5 overlaps it
        assertFalse(Doors.tryPlace(s, 0, 0, 0, 180f, body(0.2f, 0.4f, 0)));
        assertTrue(s.isAir(0, 0, 0));
        assertTrue(s.isAir(0, 1, 0));
    }
    @Test void toggleFlipsBothHalvesFromEitherOne() {
        BlockStore s = new BlockStore();
        Doors.tryPlace(s, 4, 0, 4, 90f, body(0, 0.4f, 0));
        Doors.toggle(s, 4, 1, 4);                        // clicked the upper half
        assertTrue(Models.doorOpen(s.meta(4, 0, 4)));
        assertTrue(Models.doorOpen(s.meta(4, 1, 4)));
        Doors.toggle(s, 4, 0, 4);
        assertFalse(Models.doorOpen(s.meta(4, 0, 4)));
        assertFalse(Models.doorOpen(s.meta(4, 1, 4)));
    }
    @Test void breakingEitherHalfRemovesBoth() {
        BlockStore s = new BlockStore();
        Doors.tryPlace(s, 4, 0, 4, 90f, body(0, 0.4f, 0));
        Doors.breakBoth(s, 4, 1, 4);
        assertTrue(s.isAir(4, 0, 4));
        assertTrue(s.isAir(4, 1, 4));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=DoorsTest`
Expected: FAIL — `Doors` does not exist.

- [ ] **Step 3: Implement `Doors`**

`tryPlace` checks both cells for air and for body overlap against `Models.collision(9, meta)` before writing either half, so a refusal writes nothing. Doors need no support block below.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=DoorsTest`
Expected: PASS.

- [ ] **Step 5: Wire doors into `VoxelEngine`**

Right-click on a door calls `Doors.toggle` and consumes the click (no placement that frame). Right-click holding id 9 calls `Doors.tryPlace` with `camera.getYaw()`, consuming the item only on success. Breaking either half calls `Doors.breakBoth` and drops exactly one door item.

- [ ] **Step 6: Verify the module compiles and all tests pass**

Run: `mvn -q test`
Expected: BUILD SUCCESS.

- [ ] **Step 7: Commit**

```bash
git add voxelgame/src
git commit -m "feat: two-tall doors that face the placer and open from either half"
```

---

### Task 10: Light flood fill

**Files:**
- Create: `src/main/java/voxelgame/core/LightGrid.java`
- Test: `src/test/java/voxelgame/core/LightGridTest.java`

**Interfaces:**
- Consumes: `BlockStore`, `BlockData`.
- Produces: `LightGrid` with
  `void rebuild(BlockStore store)`,
  `int level(int cx, int cy, int cz)` (0 outside the grid),
  `int originX() / originY() / originZ()`, `int sizeX() / sizeY() / sizeZ()`,
  `byte[] data()` (one byte per cell, `round(level * 255 / 9)`, indexed `(y*sizeZ + z)*sizeX + x` in grid-local coordinates),
  `static boolean blocksLight(int blockId)`,
  `float[] brightness(int level)` — the `0.7 + 0.45 × ease(level/9) × warm` tint, for geometry the shader does not light.

- [ ] **Step 1: Write the failing test**

```java
class LightGridTest {
    @Test void lightReachesEightCellsAndStopsAtNine() {        // scenario 6
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(9, g.level(0, 0, 0));
        assertEquals(8, g.level(1, 0, 0));
        assertEquals(1, g.level(8, 0, 0));
        assertEquals(0, g.level(9, 0, 0));
    }
    @Test void lightBendsAroundACornerLosingStrengthAlongThePath() {   // scenario 6
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        s.set(1, 0, 0, 5, 0);                                   // stone directly in the way
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(0, g.level(1, 0, 0));                      // the stone itself is unlit
        assertEquals(5, g.level(2, 0, 0));                      // (0,1,0) (1,1,0) (2,1,0) (2,0,0) = 4 steps, not 1
    }
    @Test void aSingleBlockWallStopsTheLight() {                // scenario 7, anti-goal 1
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        for (int y = -4; y <= 4; y++) for (int z = -4; z <= 4; z++) s.set(1, y, z, 5, 0);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(0, g.level(1, 0, 0), "the wall cell itself is unlit");
        assertEquals(0, g.level(2, 0, 0), "and nothing leaks past it");
    }
    @Test void seeThroughBlocksDoNotStopLight() {
        assertFalse(LightGrid.blocksLight(7));                  // glass
        assertFalse(LightGrid.blocksLight(6));                  // leaves
        assertFalse(LightGrid.blocksLight(9));                  // door
        assertFalse(LightGrid.blocksLight(8));                  // torch
        assertTrue(LightGrid.blocksLight(5));                   // stone
        assertTrue(LightGrid.blocksLight(0));                   // grass
        assertFalse(LightGrid.blocksLight(BlockStore.AIR));     // air must not fall back to Grass
    }
    @Test void overlappingTorchesTakeTheMaximumNotTheSum() {
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        s.set(2, 0, 0, 8, Models.TORCH_FLOOR);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        assertEquals(8, g.level(1, 0, 0));                      // not 8 + 8
    }
    @Test void buildingOutsideTheGridGrowsIt() {                // Review Focus 3
        BlockStore s = new BlockStore();
        s.set(0, 0, 0, 8, Models.TORCH_FLOOR);
        LightGrid g = new LightGrid();
        g.rebuild(s);
        s.set(60, 40, -70, 8, Models.TORCH_FLOOR);
        g.rebuild(s);                                           // must not throw
        assertEquals(9, g.level(60, 40, -70));
        assertEquals(9, g.level(0, 0, 0));
    }
    @Test void anEmptyWorldIsEntirelyUnlit() {
        LightGrid g = new LightGrid();
        g.rebuild(new BlockStore());
        assertEquals(0, g.level(0, 0, 0));
    }
    @Test void brightnessStartsAtTheAmbientBaseAndAddsWarmLight() {
        assertArrayEquals(new float[]{0.7f, 0.7f, 0.7f}, g().brightness(0), 1e-5f);
        float[] lit = g().brightness(9);
        assertEquals(0.7f + 0.45f, lit[0], 1e-5f);
        assertEquals(0.7f + 0.45f * 0.82f, lit[1], 1e-5f);
        assertEquals(0.7f + 0.45f * 0.55f, lit[2], 1e-5f);
        float[] mid = g().brightness(3);                        // ease(1/3) = 1/9
        assertEquals(0.7f + 0.45f * (1 / 9f), mid[0], 1e-5f);
    }
    private static LightGrid g() { LightGrid g = new LightGrid(); g.rebuild(new BlockStore()); return g; }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=LightGridTest`
Expected: FAIL — `LightGrid` does not exist.

- [ ] **Step 3: Implement `LightGrid`**

`rebuild` sizes the grid from the store's bounds plus a 9-cell margin on every side (reallocating the backing array when the size changes), then runs one breadth-first fill seeded with every light-source cell at level 9, stepping into the 6 neighbours, refusing to enter cells where `blocksLight` holds, and keeping the maximum level per cell. `blocksLight` is `!isTransparent` from `BlockData` — which is exactly the opaque full blocks. Cells outside the grid report level 0.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=LightGridTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add voxelgame/src
git commit -m "feat: flood-filled torch light that fades over 8 blocks and stops at walls"
```

---

### Task 11: Mesh building with baked atlas UVs

**Files:**
- Create: `src/main/java/voxelgame/core/MeshBuilder.java`
- Create: `src/main/java/voxelgame/core/Atlas.java`
- Modify: `src/main/java/Texture.java`
- Modify: `src/main/java/voxelgame/core/BlockData.java`
- Test: `src/test/java/voxelgame/core/MeshBuilderTest.java`

**Interfaces:**
- Consumes: `BlockModel`, `BlockBox`, `PixelRect`, `Face`.
- Produces:
  - `MeshBuilder.FLOATS_PER_VERTEX = 9` — `x, y, z, u, v, face, nx, ny, nz`, with `u, v` already in atlas space (0–1) and positions already in cell-local space measured from the cell centre.
  - `MeshBuilder.build(BlockModel model, int texSide, int texTop, int texBottom) -> float[]`.
  - `voxelgame.core.Atlas` with `SLOT_PX = 16`, `SLOTS = 16`, `WIDTH_PX = 256`, `SLOT_HUD = 10`, `SLOT_DOOR = 11`, `SLOT_LEAVES = 12` (slot 10 stays the HUD's placeholder). `Texture` reads its sizes and file list positions from `Atlas`.

The per-face UV orientation must reproduce the corrected cube table currently at `VoxelEngine.java:128-141` (v = 0 at a side face's top edge, u running left-to-right as seen from outside), so the earlier texture fix survives. Build each face by taking that table's canonical `u, v ∈ {0,1}` as weights into the box's crop rectangle, then normalising: `U = (slot * 16 + u_px) / 256`, `V = v_px / 16`.

A box without an explicit crop derives one from its own extent so a small box shows a small, unstretched part of the texture: side faces take `u` from the box's horizontal extent and `v` from `16 - (oy + h)` to `16 - oy`; top and bottom faces take `u` from the x extent and `v` from the z extent.

- [ ] **Step 1: Write the failing test**

```java
class MeshBuilderTest {
    @Test void aFullCubeHasSixQuadsOfNineFloatVertices() {
        float[] v = MeshBuilder.build(Models.draw(5, 0), 6, 6, 6);
        assertEquals(36 * MeshBuilder.FLOATS_PER_VERTEX, v.length);
    }
    @Test void cubeCornersSpanTheCellAndUvsCoverTheWholeSlot() {  // scenario 11
        float[] v = MeshBuilder.build(Models.draw(5, 0), 6, 6, 6);
        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX) {
            assertEquals(0.5f, Math.abs(v[i]), 1e-6f);
            assertEquals(0.5f, Math.abs(v[i + 1]), 1e-6f);
            assertEquals(0.5f, Math.abs(v[i + 2]), 1e-6f);
            assertTrue(v[i + 3] >= 6 * 16 / 256f - 1e-6f && v[i + 3] <= 7 * 16 / 256f + 1e-6f);
            assertTrue(v[i + 4] >= -1e-6f && v[i + 4] <= 1 + 1e-6f);
        }
    }
    @Test void sideFacesKeepTheCorrectedOrientation() {           // guards the earlier texture fix
        float[] v = MeshBuilder.build(Models.draw(5, 0), 6, 6, 6);
        // The +Z (front) face's first vertex is its bottom-left as seen from outside:
        // position (-0.5,-0.5,+0.5), u at the slot's left edge, v at the texture's bottom.
        int f = faceStart(v, Face.SOUTH);
        assertEquals(-0.5f, v[f], 1e-6f);
        assertEquals(-0.5f, v[f + 1], 1e-6f);
        assertEquals(0.5f, v[f + 2], 1e-6f);
        assertEquals(6 * 16 / 256f, v[f + 3], 1e-6f);
        assertEquals(1f, v[f + 4], 1e-6f);
    }
    @Test void everyVertexCarriesItsFaceNormal() {
        float[] v = MeshBuilder.build(Models.draw(5, 0), 6, 6, 6);
        int f = faceStart(v, Face.UP);
        assertEquals(0f, v[f + 6], 1e-6f);
        assertEquals(1f, v[f + 7], 1e-6f);
        assertEquals(0f, v[f + 8], 1e-6f);
    }
    @Test void torchMapsItsCropOneToOneWithNoStretching() {       // scenario 11, anti-goal 4
        float[] v = MeshBuilder.build(Models.draw(8, Models.TORCH_FLOOR), 9, 9, 9);
        int f = faceStart(v, Face.SOUTH);
        // 2/16 wide, 10/16 tall box showing torch.png cols 7-8, rows 4-13 from slot 9
        assertEquals((9 * 16 + 7) / 256f, v[f + 3], 1e-6f);
        assertEquals(14 / 16f, v[f + 4], 1e-6f);
        assertEquals(-1 / 16f, v[f], 1e-6f);                      // centred: 7/16 - 0.5
        assertEquals(-0.5f, v[f + 1], 1e-6f);                     // standing on the cell floor
    }
    @Test void doorAndLeavesGetTheirOwnAtlasSlotsAndSlotTenStaysTheHudsPlaceholder() {
        assertEquals(11, Atlas.SLOT_DOOR);
        assertEquals(12, Atlas.SLOT_LEAVES);
        assertEquals(11, BlockData.get(9).texSide);
        assertEquals(12, BlockData.get(6).texSide);
        for (BlockData.Block b : BlockData.blocks.values()) {
            assertNotEquals(10, b.texSide, b.name);             // slot 10 is the HUD's, no block may use it
            assertNotEquals(10, b.texTop, b.name);
            assertNotEquals(10, b.texBottom, b.name);
        }
    }
    /** Float index of the first vertex whose normal equals {@code face}'s; fails the test if none. */
    private static int faceStart(float[] v, Face face) {
        for (int i = 0; i < v.length; i += MeshBuilder.FLOATS_PER_VERTEX)
            if (v[i + 6] == face.dx && v[i + 7] == face.dy && v[i + 8] == face.dz) return i;
        throw new AssertionError("no vertex with normal " + face);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q test -Dtest=MeshBuilderTest`
Expected: FAIL — `MeshBuilder` does not exist.

- [ ] **Step 3: Implement `MeshBuilder`, add the atlas slots, repoint the block textures**

Add `Atlas`, then add `door.png` at index 11 and `leaves.png` at index 12 to `Texture`'s file list, leaving index 10 as `placeholder.png`. In `BlockData`, change Leaves (id 6) to textures `12, 12, 12` and Door (id 9) to `11, 11, 11`.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test -Dtest=MeshBuilderTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add voxelgame/src
git commit -m "feat: build model meshes with baked atlas UVs, load door and leaves textures"
```

---

### Task 12: Render the models, light the world

**Files:**
- Create: `src/main/java/ModelMesh.java`
- Create: `src/main/java/Meshes.java`
- Create: `src/main/java/LightTexture.java`
- Modify: `src/main/java/Shader.java`
- Modify: `src/main/java/VoxelEngine.java`
- Modify: `src/main/java/HUD.java`

**Interfaces:**
- Consumes: `MeshBuilder`, `Models`, `LightGrid`, `BlockStore`, `Shader`.
- Produces:
  - `ModelMesh(float[] vertices)`, `void bind()`, `void draw()` — a VAO with the 9-float layout, attributes 0 (pos), 1 (uv), 2 (face), 3 (normal).
  - `Meshes.get(int blockId, int meta) -> ModelMesh`, built lazily and cached per id+meta.
  - `LightTexture.upload(LightGrid grid)`, `void bind(int unit)` — `GL_TEXTURE_3D`, `GL_R8`, `GL_LINEAR`, `GL_CLAMP_TO_EDGE`.
  - `Shader.setUniform(String name, int value)`, plus uniforms `uvRaw`, `lit`, `lightTex`, `lightOrigin`, `lightSize`.

- [ ] **Step 1: Extend the shader**

Vertex shader gains `layout (location = 3) in vec3 aNormal;` and outputs `WorldPos = vec3(model * vec4(aPos, 1.0))` and `Normal = normalize(mat3(model) * aNormal)`. `TexCoord` becomes `uvRaw > 0.5 ? aTexCoord : vec2((aTexCoord.x + index) * 0.0625, aTexCoord.y)`, so the HUD and `PlayerRenderer` keep the existing slot-indexed path unchanged.

Fragment shader, when `lit > 0.5`, samples the light at the air cell in front of the face — `(WorldPos + Normal * 0.5 - lightOrigin + vec3(0.5)) / lightSize` — and multiplies the texture by `0.7 + 0.45 * e * e * warm` where `e` is the sampled red channel (already `level / 9`) and `warm = vec3(1.0, 0.82, 0.55)`. Pushing out half a block from a face lands exactly on the neighbouring cell's centre, which is what keeps a one-block wall from leaking. When `lit <= 0.5` it uses `colorTint` as today.

Keep the GLSL curve and `LightGrid.brightness` in step; if the falloff looks too tight in play, `e * e` and the Java `ease` are the single place to change (the spec marks the curve tunable and suggests quadratic).

- [ ] **Step 2: Implement `ModelMesh`, `Meshes` and `LightTexture`**

Bind the atlas to texture unit 0 and the light texture to unit 1, setting the `ourTexture` and `lightTex` samplers explicitly — the old code relied on the default unit 0 and a second sampler breaks that.

- [ ] **Step 3: Rewrite the `VoxelEngine` draw loop**

Keep the existing 6-float cube VAO for `PlayerRenderer` only. For each cell in the store: bind `Meshes.get(id, meta)`, set `model` from the cell centre with `Models.applyTransform` applied, `uvRaw = 1`, `lit = 1`, `colorTint = white`, and draw. Dropped items, the held item and the third-person player draw with `lit = 0` and `colorTint = LightGrid.brightness(level at their position)`; dropped and held items use `Meshes.get(type, 0)` rather than a cube. The HUD draws with `lit = 0` and `uvRaw = 0`. Delete the per-frame O(n²) brightness loop and the `id == 8` / `id == 9` scale hacks. Rebuild the light grid and re-upload the light texture only when a block changed that frame.

- [ ] **Step 4: Verify the build and the whole test suite**

Run: `mvn -q test`
Expected: BUILD SUCCESS, every test green.

- [ ] **Step 5: Commit**

```bash
git add voxelgame/src
git commit -m "feat: draw blocks from their models and light them from the light grid"
```

- [ ] **Step 6: Run the acceptance scenarios on macOS**

This cannot be done in the cloud container — it has no display and the pom carries only `natives-macos-arm64`. Hand over to the project owner: `mvn compile`, then their usual launcher with `-XstartOnFirstThread` (the pom has no exec plugin), and the spec's scenario list (§10, scenarios 1–13). Report which scenarios they confirmed and which failed; do not mark this task complete on a clean compile alone.

- [ ] **Step 7: Commit any fixes the run-through turns up**

```bash
git add voxelgame/src
git commit -m "fix: address findings from the acceptance run-through"
```
