# Null parenting plan

After Effects-style **nulls** for the camera: a Null is an invisible object with its own position and rotation
keyframes, and a camera track can be **parented** to it. The camera keeps its own keyframes and movement, but they are
relative to the null, so moving or rotating the null carries the camera along (a dolly or crane you animate once and
then frame shots on, an orbit pivot, a shake or drift applied to a whole shot).

Builds on the separate-channels work ([`channels-plan.md`](channels-plan.md)), which solved the same kind of problem:
extra behavior stored inside normal tracks, with values kept correct for stock Flashback.

**Asked for by the user:** "like using nulls in After Effects: parent the camera so it has its own movements but can
be moved by a null object."

**Decided with the user:**
- Parenting a camera that already has keyframes **keeps its world motion** (locals computed from the null), like
  After Effects.
- **Camera tracks only** can be children at first; Orbit tracks and chains (a null parented to a null) come later.
- A new null **starts at the current view** (its first keyframe is where you're looking from).
- **Stay compatible with stock Flashback:** nulls are saved disabled and children keep world values in the normal
  fields.

## Constraints from Flashback 0.39.9

- **No new track types** (`KeyframeRegistry.TypeAdapter` rejects unknown type ids, so stock Flashback couldn't open the
  project). A Null is an ordinary **Camera** track with an Obsidian mark.
- **No new undo action types** (the history is saved with the project). Every edit is `SetKeyframe` / add / remove.
- **Only one camera track applies per tick** today (`EditorState.applyKeyframes`: the first enabled track that
  produces a camera change wins). A Null track must therefore never apply as a camera itself.
- **Capturing a keyframe stores the current view in world space** (`CameraKeyframeType` builds the keyframe from the
  camera entity), and the keyframe popup edits those same fields. The camera path preview (`visuals/CameraPath`) reads
  them too.

## Design

### Data

- **Track ids.** Tracks have no stable id (only their index, which changes when tracks are reordered), so every track
  that takes part gets an Obsidian id (extra JSON field, ignored by stock Flashback).
- **Null track:** a Camera track marked `"obsidian_role": "null"`. It is saved **disabled** for stock Flashback (so a
  project opened without Obsidian never uses the null as the camera), and Obsidian keeps its own "enabled" flag.
- **Child track:** a Camera track with `"obsidian_parent": "<null id>"`.
- **Child keyframes hold two versions of their value** (the same idea as separate channels' filled-in values):
  - the **normal fields** hold the **world** camera (what Flashback captures, shows in its popup and draws in the path
    preview, and what stock Flashback plays);
  - an extra `"obsidian_local"` field holds the value **relative to the null** (position in the null's axes, rotation
    relative to the null's rotation). This is what Obsidian interpolates.
- World and local are kept in step automatically, inside the same undo step (like F1's rebake):
  - when Flashback changes a child keyframe (captured a new one, typed a value in the popup, dragged it in time), the
    local value is recomputed from the new world value and the null's transform at that tick;
  - when the null's keyframes change, every child keyframe's world value is recomputed from its local value.

### Evaluation

- **Obsidian (playback, scrubbing, export):** at each tick, evaluate the null (its own keyframes, curves and separate
  channels all work), evaluate the child's local values, and compose:
  `world position = null position + null rotation × local position`,
  `world rotation = null rotation × local rotation` (quaternions, back to yaw/pitch/roll).
  Rotating the null swings the camera around the null's position, like After Effects.
- **Stock Flashback:** plays the child's world keyframes. That is exact at every keyframe and close in between; it only
  differs where the null moves differently from the camera between two keys.
- **Camera path preview:** shows the real, composed path (sampled), not just lines between the world keyframes.
- Before the null's first and after its last keyframe it holds its value, like any track. A child with no null (deleted,
  disabled) plays its world values.

### Editing

- **Timeline track menu** (the track's "..." menu): *Make null* / *Make camera* on a Camera track; *Parent to ▸ (nulls)*
  and *Unparent* on a camera track. One undo step each.
  - Parenting **keeps the camera's world motion** at its keyframes (locals computed from the null), like After Effects.
  - Unparenting keeps the world keyframes, so the camera stays where it was at each keyframe.
- **Adding keyframes works as today:** fly the view and add a keyframe; it's stored in world space and converted to
  local automatically. For a null, the keyframe is the current view too (the null goes where you are).
- **Null tracks look different:** a null icon in the track list, and children show their parent's name.
- **Viewport marker:** the null drawn in the world as small axes (X/Y/Z) with a line to its child cameras, so you can
  see what you're moving.
- **Graph Editor:** a child track shows its local values (what its curves shape); the null shows its own.

### Stretch goals (later)

- Chains (a null parented to another null).
- Orbit tracks and entity-tracking parents.
- Parenting FOV or other values to a null (not meaningful at first).

## PR breakdown

| PR | Content | Size |
|---|---|---|
| **N1: Data + evaluation** | Track ids, null role, parent link, `obsidian_local` on camera keyframes (fields, `copy()`, JSON); pure transform maths in `dev.obsidian.parent` (compose, inverse, yaw/pitch/roll to quaternion and back, with unit tests); composed evaluation in playback and export; world/local sync at `EditorScene.push` and on load; nulls saved disabled for stock Flashback; `DevParentSelfTest` runtime check. No UI. | L |
| **N2: Timeline + viewport** | Track menu (make null, parent, unparent), null icon and parent name in the track list, composed camera path preview, null marker in the world. | M-L |
| **N3: Graph Editor + polish** | Local values in the Graph Editor, tooltips and wording, docs. | S-M |

## Risks

- Yaw/pitch/roll ↔ quaternion conversions near straight up/down (pitch ±90°) can flip yaw; the maths must keep yaw
  continuous so interpolation doesn't spin the long way round.
- Smooth/Hermite splines interpolate the local values, so a child's world path is only as smooth as the null's motion
  combined with it (this is also true in After Effects).
- Hooks sit in the same places as PR B and F1 (`createKeyframeChange`, keyframe adapters, `copy()`, `EditorScene.push`)
  plus `EditorState.applyKeyframes`; re-check them on every Flashback update.

## Decisions

All four open questions were answered with the proposals (see the top): Camera tracks only; keep world motion when
parenting; a new null starts at the current view; stay compatible with stock Flashback.
