# Separate channels plan (Channel Camera)

Lets the values of a multi-value track (camera X/Y/Z/yaw/pitch/roll, orbit, camera shake, entity tracking) be
**linked** (today: one keyframe time and one curve for all values) or **separate** (each value has its own keyframe
times and its own curves), switched per track. This is After Effects' "Separate Dimensions", and it replaces the
earlier "Channel Camera" idea of extra tracks layered over camera tracks. Builds on the curves work
([`curves-plan.md`](curves-plan.md), PRs A-E: Curve Editor, value Graph Editor).

**Decided with the user:**
- Full scope: separate keyframe times per channel, not only separate curves.
- A per-track Linked / Separate toggle; new tracks start linked.
- Per-channel editing happens in the Graph Editor first; the Timeline only gets small markers (F3). Per-channel
  Timeline rows are a possible later step.

**Defaults (not asked, easy to change):** every channel can be separated on its own (no Position/Rotation groups);
single-value tracks (FOV, time of day, speed) have no toggle.

## Constraints from Flashback 0.39.9

- **No new track types.** `KeyframeRegistry.TypeAdapter` does `Objects.requireNonNull` on the type id, so a project
  with an unknown track type doesn't open in stock Flashback. Separate channels must live inside the normal track.
- **No new undo action types.** The undo history (`EditorScene.history`) is saved with the project and its actions
  are Gson-serialized, so a custom action risks the same break. Every edit must be `SetKeyframe` / remove / add on
  keyframes, the actions Flashback already has.
- **One keyframe holds the whole value bundle** (`CameraKeyframe` = position + yaw + pitch + roll), and
  `KeyframeTrack.createKeyframeChange` evaluates the bundle with one progress value. Playback, export and the camera
  path preview all go through it (and the hook Obsidian already has at its head).
- **Public spline helpers exist**: `spline/CatmullRom.value/degrees` and `spline/Hermite.value/degrees`, so separate
  channels can use Flashback's own Smooth and Hermite maths by calling them (not copying them).

## Design: a "keyed" mark on each keyframe

The track stays an ordinary Flashback track of its normal type. Each keyframe gets two extra, optional pieces of data
(transient mixin fields like the custom curve, copied by all 11 `copy()` methods, saved as extra JSON that stock
Flashback ignores):

- **Keyed channels** (`"obsidian_keyed": ["x", "yaw"]`): which channels have a real key at this keyframe. No mark means
  every channel is keyed, which is exactly today's behavior.
- **Per-channel curves** (`"obsidian_channel_eases": {"yaw": [x1, y1, x2, y2]}`): a channel's own timing curve for its
  outgoing segment, on top of the shared `obsidian_ease`.

Channel ids are stable lower-case names (`x`, `y`, `z`, `yaw`, `pitch`, `roll`, `center_x`, `distance`,
`frequency_x`, `yaw_offset`, ...), defined next to the Graph Editor's channels (`ValueChannels`).

**Mode lives on the keyframes, not the track.** A track is *separate* when any of its keyframes carries a keyed mark.
Switching modes is a `SetKeyframe` on every keyframe, so it is one normal undo step and needs no track field (a field
on `KeyframeTrack` would be saved, but its changes couldn't be undone through Flashback's history).

**Filled-in values.** When a channel is keyed at a tick where other channels are not, the keyframe there still stores
a full bundle: the unkeyed channels hold the value their own curve passes through at that tick. So:
- Stock Flashback opens and plays the project: every keyframe is a complete, exact pose at its tick; between keyframes
  it uses its own interpolation (close, not identical).
- Undo, copy, paste, delete, master keyframes and the Timeline keep working, because everything is keyframes.
- Dragging a keyframe in the Timeline moves every channel keyed there, like a master keyframe. Moving one channel's
  key in time happens in the Graph Editor.

### Evaluation (separate tracks only)

At the head of `createKeyframeChange` (where custom curves are already applied), for a separate track: evaluate
each channel on its own keyed keyframes only, then build the type's change record from the channel values
(`KeyframeChangeCameraPosition(position, yaw, pitch, roll)`, etc.).

- Between two keyed keyframes of a channel: the channel's own curve if it has one, else the shared custom curve, else
  the Flashback preset from the start key's right side and the end key's left side (Linear, Ease, Hold).
- Smooth / Hermite: Flashback's public spline helpers over that channel's keyed keyframes (degrees variants for
  angles), with the same real-time (speed) mapping as playback.
- Before the first / after the last keyed keyframe: the channel holds its value.
- Angles (yaw, roll) interpolate the way Flashback does for the type (camera uses degree wrapping, orbit plain values).
- Linked tracks don't change at all.

### Keeping filled-in values right

Filled-in values go stale when keyed values or times change, so they are recomputed (**rebaked**) after every edit to
a separate track, inside the same undo step:
- Obsidian's own edits (Graph Editor) rebake directly.
- Flashback's edits (Timeline drags, keyframe popup, paste, delete) are caught after `EditorScene.push` (Obsidian
  already hooks it): the rebake actions are appended to that history entry, so one Ctrl+Z still undoes everything.
- **Self-heal:** if a `SetKeyframe` from Flashback changes an *unkeyed* channel's value (e.g. typing yaw in Flashback's
  keyframe popup), that channel becomes keyed there instead of being overwritten. Pure time moves (remove + add with
  the same values) only rebake.
- On load, an unkeyed value that doesn't match its curve (edited in stock Flashback) is marked keyed rather than
  overwritten. Angle comparisons are wrap-aware with a small tolerance.

### Switching modes

- **Linked -> Separate:** every channel becomes keyed on every keyframe; the shared curve stays as the default for each
  channel. Nothing moves.
- **Separate -> Linked:** every channel becomes keyed on every keyframe (values are already exact there), keyed marks
  and per-channel curves are removed. Values stay exact at every keyframe; between keyframes the motion can change
  where channels had different timing. The toggle's tooltip says so; it's one undo step.

## Work (each its own PR, stacked on PR E)

| PR | Scope | Size |
|---|---|---|
| **F1: Data + evaluation** (done) | Keyed mark and per-channel curves on keyframes (fields, 11 `copy()`s, base and per-type JSON adapters, like PR B); channel ids; separate evaluation for camera, orbit, camera shake and entity tracking; rebake and self-heal (after Obsidian edits, after `EditorScene.push`, on load). Pure logic in `dev.obsidian.channel` (scalar key lists, segment evaluation with eases/hold/linear and an injected spline, rebake, mismatch detection, mask encoding) with unit tests; a `DevChannelSelfTest` runtime check like `DevCurveSelfTest`. No visible UI. Built as: each channel is evaluated by running Flashback's own `createKeyframeChange` on a scratch track holding only that channel's keyed keyframes (so presets, splines, speed warping and custom curves behave exactly as Flashback; per-channel curves are picked up through a thread-local in the curve hook); history entries are rewritten in a `@ModifyVariable` at the head of `EditorScene.push`; filled-in values are computed without speed warping. | L |
| **F2: Graph Editor** (done) | Linked / Separate chain toggle on each multi-value track in the channel list. Separate mode: points only where a channel is keyed; per-channel tangent handles (edit that channel's own curve); drag a point sideways to move that channel's key in time (whole ticks, can't land on another key of the same channel; creates/cleans up keyframes as needed); double-click a curve to add a key there; Delete removes the selected keys. Linked mode: sideways drag moves the whole keyframe. All one undo step each; Esc/selection as in PR E. Built as: `KeyMoves` (pure planning of key moves: per-tick masks, created/removed keyframes, where each value comes from) and `ChannelEditing` (move/add/delete as single history entries; ChannelHistory then rebakes filled-in values); the graph data carries keyed flags and per-channel segments; a channel's own curve is dragged through `ValueEditing.liveApply`. A drag across several tracks makes one undo step per track. A new key takes the interpolation type of the keyframe before it, so the curve keeps its value there but its shape nearby can change. | L |
| **F3: Timeline touches** (done) | Marker on keyframes where only some channels are keyed; keyframe right-click "Key all channels here"; Curve Editor note in separate mode ("Applies to channels without their own curve"). Built as: a hole in the keyframe's middle plus a hover tooltip (drawn from the existing `drawOnTimeline` wrap); "Key all values here" in Flashback's keyframe popup, pushed after its own `upgradeToSceneWrite`; keying keeps each value exact at the keyframe, but (as with any new key) the value's curve between keyframes can change shape. | S-M |
| *(later, optional)* | Expandable per-channel rows under a separate track in the Timeline. Deep `TimelineWindow` changes; decide after F2 is tested. | L |

## Risks and checks

- **Yaw across +/-180 degrees** when channels are evaluated separately; test against Flashback's own linked result
  (a separate track with every channel keyed everywhere must evaluate identically to the linked track).
- **Speed warping** must apply per channel exactly as Flashback does; same equivalence test.
- **Camera path preview** (`visuals/CameraPath`) segments the path by the track's keyframe ticks and evaluates through
  `createKeyframeChange`; filled-in keyframes should keep it correct, to verify in F1.
- **Rebake in `EditorScene.push`** must never loop (rebake pushes nothing itself) and must stay cheap on long tracks
  (only the affected channel spans).
- Copy/paste from a separate track into a linked one makes the target separate (the marks travel with keyframes);
  document it.
- Like PR B, F1 hooks `createKeyframeChange`, the keyframe adapters, every `copy()` and `EditorScene.push`: re-check
  these first on any Flashback update.
