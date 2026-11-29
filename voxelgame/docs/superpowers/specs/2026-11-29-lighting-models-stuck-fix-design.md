# Torch lighting, shaped block models, and the stuck-in-block fix

Date: 2026-11-29
Project: `voxelgame` (Maven artifact `VoxelBase`), live code in the default package under `src/main/java`.

Calls marked **(user)** were decided by the project owner. Calls marked **(my call)** were filled in during design and can be overruled.

---

## 1. Intent

The player builds things in a small voxel world. Three things currently get in the way:

1. **Getting stuck.** If you pillar up (jump and place under yourself) or place blocks quickly near your body, you end up inside a block and can't move.
2. **Torches don't really light anything.** A block is either 0.7 bright or 1.0 bright if any torch is within 6 units, and light passes through walls.
3. **Every block is a cube.** Torches and doors are just squashed cubes, scaled in the renderer. There is no proper way to give a block a different shape, so torches are solid, doors look stretched, and wall torches don't exist.

After this work, building should feel solid and fair (you never get trapped), torches should make rooms glow with light that fades and stays inside walls, and blocks should be able to have their own shapes, starting with a real torch and a real door.

## 2. Current state (what the builder is changing)

- **World storage** (`VoxelEngine`): `List<Vector4f> blocks` with (x, y, z, type). Block centres are integer coordinates; each cube spans ±0.5. The starting floor is x,z ∈ [-8, 7] at y = -2. Each block is drawn with one draw call from a shared 36-vertex cube VAO.
- **Door state**: `Map<Vector3f, Boolean> doorStates`, keyed by float vectors (fragile).
- **Block definitions** (`BlockData.register(id, name, isTransparent, isSolid, isLightSource, texSide, texTop, texBottom)`):
  0 Grass, 1 Dirt, 2 Oak Log, 3 Oak Planks, 4 Cobblestone, 5 Stone, 6 Leaves (tex 10), 7 Glass, 8 Torch (non-solid, light source, tex 9), 9 Door (solid, tex 10).
- **Texture atlas** (`Texture`): 16 slots of 16 px laid out horizontally (256×16). Loaded: 0 grass-top, 1 grass-side, 2 dirt, 3 log-side, 4 log-top, 5 planks, 6 stone, 7 cobblestone, 8 glass, 9 torch, 10 placeholder. `door.png` and `leaves.png` exist in resources but are not loaded. **Slot 10 is used by the HUD** for slot backgrounds and the crosshair, so it must not be overwritten.
- **Shader** (`Shader`, inline GLSL 330): vertex layout x,y,z,u,v,face (face 0 side, 1 top, 2 bottom), stride 6 floats. `TexCoord = vec2((u + index) * 0.0625, v)`, v = 0 is the top of the texture. Uniforms: model, view, projection, texSide/texTop/texBottom, colorTint. Fragment discards alpha < 0.1, outputs `tex * colorTint`.
- **Camera / player** (`Camera`): position is the eye; the body is an AABB with half-width 0.3 and height 1.8 below the eye. Movement moves X, reverts on collision, then Z, then Y. `checkCollision` loops over **every** block as a full cube, including torches. Jump is allowed after any Y collision, including hitting a ceiling.
- **Placing** (`VoxelEngine`, right-click): `raycast` steps 0.05 along the view up to 6.0, rounding each sample. In placing mode it returns the rounded previous sample, which can be a diagonal neighbour rather than the face you clicked. A loose distance check (`|dx| < 0.7 && |dz| < 0.7 && y in range`) is the only guard against placing into the player. There is no check that the target cell is empty.
- **Breaking**: matches blocks with `(int)` casts, which round toward zero and break at negative coordinates.
- **Brightness**: an O(n²) loop per frame: 1.0 if within 6 of any torch, else 0.7.
- **Torch / door drawing**: torch is `scale(0.2, 0.8, 0.2)`, door is `scale(0.15, 1, 1)`, with open doors rotated 90° about Y.
- **No test suite**: no `src/test`, no JUnit in the pom.
- An unused `voxelgame/` sub-package contains ideas worth borrowing (a chunked `World`, `AABB`, `Raycast`, `DoorBlock` metadata, `TorchBlock`). It is not wired in.

### Why the player gets stuck (root causes)

1. The placement guard is a rough distance check, not an AABB overlap test, so blocks can be placed partly inside the player.
2. The stepped raycast can choose a diagonal cell, so a block can appear where the player didn't aim (often right at their feet or head).
3. There's no occupancy check, so blocks can stack in the same cell.
4. Once inside a block, per-axis "move then revert" collision can never get out: every move still overlaps, so every move is reverted.
5. Every block, torches included, collides as a full cube.
6. Cell maths mixes `(int)` casts and `Math.round`, so the same position maps to different cells in different places, especially for negative coordinates.

## 3. Goals

1. The player can never stay stuck inside a block, however they place blocks.
2. Torches cast light that fades with distance, reaching at most 8 blocks from the torch, and walls block it.
3. Blocks can have their own shapes, defined in code as a list of boxes whose sizes are adjustable.
4. A new torch model, standing on floors and slanted on walls.
5. A new door model: flat, two blocks tall, opens and closes.

## 4. Non-goals

- Sunlight, sky light, day/night cycle.
- Coloured light per torch (one warm tint for all torches).
- Ceiling torches.
- Rewriting rendering into chunk meshes (may come later; not needed here).
- Saving and loading worlds.
- A model editor or model files on disk.

## 5. Anti-goals (would count as failure even if it "works")

- Light leaking through a solid wall onto the other side.
- Any way left for the player to get stuck inside a block.
- Torches blocking the player's movement.
- Stretched or smeared textures on the new shapes.
- A lower frame rate than today in normal play (for example 20 torches in a small build).

## 6. Constraints

- Java 17, Maven, LWJGL 3.3.3, JOML, OpenGL 3.3 core. macOS needs `-XstartOnFirstThread`.
- Keep the live default-package renderer and its structure. The `voxelgame/` sub-package can be read for ideas but this work does not switch to it.
- Keep the HUD working: it shares the shader and the 6-float vertex layout, and uses atlas slot 10.
- The world is small (a 16×16 floor plus whatever the player builds), so full recomputes on each block change are acceptable.

## 7. Approaches considered

### Lighting

| | Approach | Trade-off | Outcome |
|---|---|---|---|
| A | Distance-only glow: brightness from straight-line distance to the nearest torch, ignoring walls | Simplest, but light goes through walls | Rejected **(user)**: walls must block light |
| B | Flood fill: spread light outward from each torch through open cells, one step at a time, stopping at solid blocks; store a level per cell; sample it smoothly when drawing | Light bends around corners and stops at walls, gives soft shadows, no limit on torch count; needs recomputing when blocks change | **Chosen (user)** |
| C | Shadow-mapped per-pixel point lights | Sharp, accurate shadows; heavy, and practical only for a few lights | Rejected: too heavy for this engine, and limits torch count |

### Shaped models

| | Approach | Outcome |
|---|---|---|
| 1 | Each block's definition in code holds a list of boxes (size and offset in 1/16 units) | **Chosen (user)**: "in the code, by setting each block's model size" |
| 2 | Models read from a config/JSON file | Not chosen |
| 3 | An in-game model editor | Not chosen |

### Stuck fix

| | Approach | Outcome |
|---|---|---|
| 1 | Push the player and camera out of any block they overlap, after placement and as a per-frame safety net, combined with correct placement targeting | **Chosen (user)**: "push the hitbox and camera away if it collides with an inside of a block" |
| 2 | Only refuse placements that would overlap the player | Kept as a fallback when push-out has nowhere to go **(my call)**, not the main fix |

## 8. Design

### 8.1 World storage

- Replace `List<Vector4f> blocks` with a map from **integer cell** (x, y, z as ints, e.g. a small record or a packed `long`) to a block state: block id plus a small metadata value. **(my call)**
- Door state (open/closed, upper/lower half, facing, hinge side) and torch placement (floor, or which wall it's on) live in the metadata. `doorStates` is removed. **(my call)**
- One helper converts world positions to cells: `cell = floor(pos + 0.5)` (block centres are on integers). Every place that turns a position into a cell uses it; no `(int)` casts. **(my call)**
- Keep a way to iterate all blocks for rendering.

### 8.2 Block model system

- Each block definition gets a **model**: a list of boxes. Each box has a size (w, h, d) and an offset (x, y, z) in 1/16-block units, measured from the cell's bottom-left-back corner. A full cube is one box `size (16,16,16), offset (0,0,0)`. **(user: "setting each block's model size")**
- Each box can optionally give its own texture region per face (an atlas slot plus a sub-rectangle in pixels). Without an override, a face shows the matching crop of the block's normal texture for that face, so a small box shows a small part of the texture, **not a squashed whole texture**. **(my call; needed because torch.png's flame sits in rows 4–7, so a plain crop would cut it off)**
- Each box can be marked as collision or not; by default, the **hitbox follows the model** (the collision shape is the union of the boxes). Non-solid blocks (torch) have no collision regardless. **(my call)**
- From each model the engine builds one mesh (a VAO) once at startup. Rotations and offsets that depend on metadata (door facing/open, wall torch tilt) are applied with the model matrix at draw time. **(my call)**
- Held items and dropped items use the block's model, not a cube. **(my call)**
- `door.png` and `leaves.png` are loaded into new atlas slots (for example 11 and 12), leaving slot 10 for the HUD. Door and leaves definitions point at them. **(my call)**

### 8.3 Torch model and placement

- Model: one box about **2/16 wide × 10/16 tall × 2/16 deep**, centred in the cell horizontally. **(user: "shorter and much thinner"; exact numbers my call, tunable)**
- Texture: side faces use torch.png's columns 7–8, rows 4–13. That keeps the whole flame (rows 4–7) and crops the bottom two rows of the stick, so the 2×10 box maps 1:1 to pixels with no stretching. The top face shows flame pixels; the bottom shows stick. **(my call)**
- Non-solid: the player walks through it. It can still be targeted by the raycast so it can be broken. **(my call)**
- **Floor torch**: clicking the top face of a block places an upright torch on top of it.
- **Wall torch**: clicking a side face places a torch in the air cell in front of that face. **(user)**
  - Local frame: +z points along the clicked face's normal (away from the wall).
  - The torch tilts **25°** about local X so its top leans out away from the wall, pivoting at its base. **(user)**
  - It is then moved back along local **-z** so its base touches the wall. **(user: "go back a bit in the -z axis in its model pivot orientation")**
  - Its base sits about 3–3.5/16 above the bottom of the cell. **(my call, tunable)**
  - Works the same on all four wall directions, by rotating the local frame about Y.
- Clicking the bottom face of a block does nothing (no ceiling torches). **(my call)**
- Torches attach only to full, opaque blocks (not glass, leaves, doors or other torches). **(my call)**
- Each torch stores which face it is attached to (floor, or one of the four wall directions) in its metadata. When the block it hangs on is broken, the torch breaks too, drops one torch item, and its light is removed. So no floating torches. **(my call)**

### 8.4 Door model and behaviour

- Model: a flat panel **3/16 thick**, a full block wide, **two blocks tall** (a lower and an upper cell). **(user: "flat and two blocks tall"; thickness my call)**
- Texture: door.png covers the whole two-block door. The lower half shows the bottom half of the texture and the upper half shows the top half (so it's stretched 2× vertically, since door.png is 16×16). **(my call)**
- Placement: both the clicked-against cell and the one above must be empty and not overlap the player; otherwise nothing is placed and the item isn't used. **(my call)**
- Facing: the door faces the player's look direction (snapped to the nearest of 4) when placed. The panel sits on the cell edge nearest the player. **(my call: user asked for facing; edge choice mine)**
- Hinge on the placer's left; it swings 90° away from the player when opened. **(my call)**
- Right-clicking either half toggles both halves. Breaking either half removes both and drops one door item. **(my call)**
- No support block is required below. **(my call)**
- Collision is the thin panel only, in both open and closed positions (the open panel lies along the hinge side). **(my call)**
- Light passes through doors (they don't count as opaque full blocks). **(my call — easy to flip if the user wants closed doors to block light)**

### 8.5 Lighting

- A 3D grid of light levels covers the world bounds plus a 9-cell margin on every side, growing when the player builds outside it. **(my call)**
- **Spreading**: breadth-first flood fill from every torch cell. Each step into a neighbouring cell (6 directions) costs 1. A cell's level is `max(0, 9 - steps)`, so the torch's own cell is 9 and the light ends 8 steps away. **(user: "farthest point… 8 blocks further than the placed block")** Distance is counted along the path light can travel, so light bends round corners but loses strength doing it. **(user chose flood fill; path distance follows from it)**
- Only **opaque full blocks** stop light. Glass, leaves, torches and doors let it through. **(my call)**
- Where torches overlap, a cell takes the **maximum** level, not the sum. **(my call)**
- Recompute the whole grid whenever any block is placed or broken. **(my call; the world is small enough)**
- Upload the grid to the GPU as a single-channel 3D texture (`GL_R8`) with linear filtering, so light blends smoothly between cells (soft shadows). **(my call)**
- **Sampling on block faces**: a face samples the light at its own position pushed out half a block along its normal, so it takes the light of the air cell in front of it. This makes lit walls glow on the room side and stay dark on the outside, and stops light leaking through one-block walls. Getting the normal (a new vertex attribute, or derived in the fragment shader) is left to the builder.
- **Brightness**: `0.7 + 0.45 × ease(level / 9) × warm`, where `ease` is a curve that falls off gently near the torch and faster near the edge (for example quadratic), and `warm ≈ (1.0, 0.82, 0.55)`. The world keeps its current 0.7 base everywhere; torches only add. **(my call; all numbers tunable)**
- The HUD is not lit (a flag uniform turns lighting off). Dropped items and the third-person player sample light at their position; the held item uses the light at the camera. **(my call)**
- The old O(n²) brightness loop is removed.

### 8.6 Raycast (aiming)

- Replace the stepped raycast with an exact grid walk (Amanatides & Woo DDA), max reach 6 blocks. It returns the hit cell **and which face was hit**. **(my call)**
- For blocks with shaped models, test the ray against their boxes, so you can aim at a torch or past the open side of a door. **(my call)**
- Placing always goes into the cell on the other side of the hit face — never a diagonal.

### 8.7 Placement rules

1. The target cell (both cells for a door) must be empty (air). Otherwise nothing happens and the item isn't used.
2. If the new block's collision shape would overlap the player's body, try the push-out (8.8) as if the block were there. If there's a free spot, place the block and move the player there. If not, refuse the placement and don't use the item. **(push-out: user; refusal fallback: my call)**
3. Non-solid blocks (torches) skip rule 2.

### 8.8 Push-out (the stuck fix)

- **When the player's body overlaps a block's collision shape, move the player and camera together, by the shortest distance, to the nearest spot where they don't overlap anything.** **(user)**
- **Block at the feet → always lift up.** If an overlapping block's bottom is at or below the player's feet (the player is standing in or sinking into it, as when pillaring or placing at your feet while standing still), push the player straight up onto its top, even when a sideways move would be shorter. This also applies when standing on the ground, so placing at your feet lifts you a full block. **(user)**
- Otherwise, candidate moves are along +x, -x, +z, -z and +y, each just far enough to clear the overlapping boxes. Choose the shortest move that leads to a fully free position. **(user: shortest distance)**
- If the lift-up spot isn't free (a block overhead), fall back to the shortest free sideways move; if none, placement rule 2 refuses the placement. **(my call)**
- No downward push, so the player isn't pushed through the floor. **(my call)**
- After a push, any downward vertical speed is set to zero. **(my call)**
- Runs right after each placement, and also **every frame** as a safety net, before normal movement. **(my call)**
- If nothing nearby is free (fully enclosed), leave the player where they are; placement rule 2 prevents this case arising from placement.

### 8.9 Collision changes

- Collision uses each block's real shape (its collision boxes), not a full cube. Torches have none.
- Only check the cells near the player (the cells their body box covers, plus one around), not every block in the world. **(my call)**
- "On the ground" (allowed to jump) is set only when a downward move is blocked, so bumping a ceiling no longer gives a free jump. **(my call)**

## 9. Left to the builder

- Exact class layout and names (for example `BlockModel`, `Box`, `LightGrid`, `Raycast`, `World`), and whether to borrow code from the unused `voxelgame/` package.
- How the shader gets the face normal (extra vertex attribute or derivatives), as long as the HUD still works.
- Grid sizing and how it grows.
- Exact tunables: torch size, wall-torch height and push-back, brightness curve and tint.
- Whether to add JUnit and unit tests. Recommended targets, since they're pure logic: light flood fill, DDA raycast, push-out, cell conversion.
- Whether the window title keeps showing the position (use floor, not `(int)`).

## 10. Acceptance scenarios

1. **Pillaring**: standing on the floor, look straight down, hold jump and spam right-click for 20 blocks. The player rises on top of each block, is never shoved sideways off the pillar, and is never stuck. Also: standing still on the ground and placing a block at your feet lifts you on top of it.
2. **Feet placement**: look at the floor right next to your feet so the target cell overlaps your body. Either you're pushed up/out cleanly or nothing is placed and the item stays in the hotbar.
3. **Aiming**: aiming at a block's side face always places on that face, never diagonally.
4. **No stacking**: you can't place a block into an occupied cell.
5. **Lit room**: build a closed 5×5 stone room with a torch inside. Inner walls glow and fade with distance; the grass outside stays at the 0.7 base.
6. **Reach**: in a straight 1-wide corridor, light reaches 8 cells from the torch and is gone at 9. Around a corner it reaches 8 steps along the path.
7. **No leaks**: a torch on one side of a single-block wall doesn't light the other side.
8. **Wall torches**: a torch placed on each of the four sides of a block leans 25° away from that wall with its base touching it. Floor torches stand upright.
9. **Torch passability**: you can walk through torches, and still break them by aiming at them. Breaking the block a torch hangs on (floor or wall) also breaks the torch, drops one torch, and removes its light.
10. **Doors**: placing a door makes a two-tall thin door facing you. Right-clicking either half opens/closes both. Breaking either half removes both and drops one door. You collide with the panel, not the full cell.
11. **Textures**: torch shows flame on top and stick below, not stretched; the door shows door.png across both halves; leaves use leaves.png. The HUD slot backgrounds and crosshair still look the same.
12. **Negative coordinates**: placing and breaking works the same at x/z < 0 as at > 0.
13. **Performance**: with 20 torches in a small build, the frame rate is no worse than today.
