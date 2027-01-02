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

- **Marks live on keyframes, not tracks** (changed while building N1). Flashback's undo restores deleted tracks from
  their keyframes but recreates the track itself empty (no name, no extra fields), so anything stored on the track would
  be lost by delete + undo. A track's role is read from its keyframes, and the sync stamps every keyframe of a track
  (new captures included) with the same mark.
- **Null track:** a Camera track whose keyframes carry `"obsidian_null": "<id>"` (a short random id; tracks have no
  stable id of their own). It is kept **disabled** (after every change, undo, redo and load), so stock Flashback and
  Flashback's own playback loop never use the null as the camera; Obsidian also refuses to apply it if it gets enabled.
  A null needs at least one keyframe (a new null starts with one at the current view).
- **Child track:** a Camera track whose keyframes carry
  `"obsidian_parent": {"id": "<null id>", "local": [x, y, z, yaw, pitch, roll], "world": [...]}`.
- **Child keyframes hold two versions of their value** (the same idea as separate channels' filled-in values):
  - the **normal fields** hold the **world** camera (what Flashback captures, shows in its popup and draws in the path
    preview, and what stock Flashback plays);
  - `local` holds the value **relative to the null** (position in the null's axes, rotation relative to the null's
    rotation). This is what Obsidian interpolates. `world` is what Obsidian last wrote into the normal fields, so an
    edit made outside the sync (a new capture, a typed value, stock Flashback) shows up as a difference.
- World and local are kept in step automatically, inside the same undo step (like F1's rebake; `ParentSync` simulates
  each history entry on a scratch copy of the scene, track adds and removes included):
  - when a child keyframe's world values were edited (captured, typed in the popup, changed in stock Flashback), its
    local values are recomputed from them and the null's pose at that tick. Position and rotation are decided
    separately, so typing a new height keeps the rotation relative to the null. On a separate-channels child, editing a
    world position keys all three local position values there (likewise rotation), since the null's rotation mixes
    them;
  - then every child keyframe's world values are recomputed from its local values and the null (moving a keyframe in
    time keeps its local values, like After Effects);
  - unchanged scenes produce no fixes, so the history only changes when something moved.
- Pasted keyframes come without their null or parent mark and take their pasted (world) values, then the sync stamps
  them with the role of the track they land on.

### Evaluation

- **Obsidian (playback, scrubbing, export):** at each tick, evaluate the null (its own keyframes, curves and separate
  channels all work), evaluate the child's local values, and compose:
  `world position = null position + null rotation × local position`,
  `world rotation = null rotation × local rotation` (quaternions, back to yaw/pitch/roll).
  Rotating the null swings the camera around the null's position, like After Effects.
- **Stock Flashback:** plays the child's world keyframes. That is exact at every keyframe and close in between; it only
  differs where the null moves differently from the camera between two keys.
- **Camera path preview:** shows the real, composed path (sampled), not just lines between the world keyframes.
- A child plays over the span of its own keyframes **and its null's**, holding its first / last local values outside
  its own keyframes, so a single keyframe is enough to ride along with a moving null (otherwise the common After Effects
  use, a static framing on an animated null, wouldn't work). The null holds its first / last pose outside its
  keyframes. Nothing plays outside both spans.
- A child whose null is gone (deleted, or turned back into a camera) keeps its link, so undo brings the parenting back,
  and plays its world values meanwhile.
- Export plays a JSON copy of the editor state, so the evaluation finds the null in the state being played (recorded
  at the head of `EditorState.applyKeyframes`), not in the open editor.

### Editing

- **Timeline track menu** (the track's "..." menu, also right-click on its name): *Make null* / *Make camera* on a
  Camera track; *Parent to ▸ (nulls)* and *Unparent* on a camera track. One undo step each. *Add Element > Null* adds a
  null with one keyframe at the current view and the playhead. As built (N2): the items are drawn at the end of
  Flashback's `##TrackPopup` (a wrap of its `endPopup`, anchored by a slice on the strings around it) and pushed inside
  Flashback's own write upgrade (`ParentEditing.*Entry`); making a null removes that track's parent link (no chains);
  track names aren't in Flashback's undo history, so a new null's default name ("Null 1", ...) is set directly.
  - Parenting **keeps the camera's world motion** at its keyframes (locals computed from the null), like After Effects.
  - Unparenting keeps the world keyframes, so the camera stays where it was at each keyframe.
- **Adding keyframes works as today:** fly the view and add a keyframe; it's stored in world space and converted to
  local automatically. For a null, the keyframe is the current view too (the null goes where you are).
- **Null tracks look different:** a null icon in the track list, and children show their parent's name. As built:
  children show a "parented" arrow icon and name their null in the tooltip over their name (a suffix would crowd
  Flashback's fixed-width name column); nulls are drawn like enabled tracks with an inactive enable toggle.
- **Viewport marker:** the null drawn in the world as small axes (X/Y/Z) with a line to its child cameras, so you can
  see what you're moving. As built: drawn with Flashback's camera path (same "Camera path" visual toggle), at the
  playhead, with a small box at the center; lines go to enabled parented cameras. The camera path preview treats a
  parented camera's keyframe ticks as its own plus its null's (the span it plays over), so the path shows where the
  null carries it before the camera's first or after its last keyframe.
- **Graph Editor:** a child track shows its local values (what its curves shape); the null shows its own.

### Stretch goals (later)

- Chains (a null parented to another null).
- Orbit tracks and entity-tracking parents.
- Parenting FOV or other values to a null (not meaningful at first).

## PR breakdown

| PR | Content | Size |
|---|---|---|
| **N1: Data + evaluation** (done) | Null id and parent link (with local and world values) on camera keyframes (fields, `copy()`, JSON, stripped on paste); pure transform maths in `dev.obsidian.parent` (compose, inverse, yaw/pitch/roll to quaternion and back, with unit tests); composed evaluation in playback and export; world/local sync at `EditorScene.push` and on load; nulls kept disabled; editing operations for N2 (`ParentEditing`: add null, make null / camera, parent, unparent); `DevParentSelfTest` runtime check. No UI. | L |
| **N2: Timeline + viewport** (done) | Track menu (make null, parent, unparent), null icon and parent name in the track list, composed camera path preview, null marker in the world. | M-L |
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
