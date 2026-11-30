# Custom curves plan

How Flashback 0.39.9 handles keyframe curves, why it has no custom graph, and how Obsidian adds one using the
Graph Editor tab. Decisions confirmed with the user are marked **Decided**.

## How Flashback does it today

- **One preset per keyframe.** `Keyframe.interpolationType` is one of 7 presets: Smooth, Linear, Ease In,
  Ease Out, Ease In/Out, Hold, Hermite. Each is a pair of half-curves (`SidedInterpolationType`: SMOOTH, LINEAR,
  EASE, HOLD, HERMITE), one for the side going into the keyframe and one for the side going out. Saved as
  `"interpolation_type": "EASE_IN"`; edited only through the dropdown in the keyframe's right-click popup.
- **Two curve systems behind one dropdown**, both in `KeyframeTrack.createKeyframeChange(tick, realTimeMapping)`:
  - *Timing curves* (Linear, Ease *, Hold): take the two neighbouring keyframes, compute progress 0-1, reshape it
    with a hard-coded cubic formula (`SidedInterpolationType.interpolate`), then blend the two values by that
    amount (`KeyframeChange.interpolateSafe`).
  - *Splines* (Smooth = Catmull-Rom, Hermite): each keyframe type computes them itself from 3-4+ neighbouring
    keyframes (`createSmoothInterpolatedChange`, `createHermiteInterpolatedChange`, `spline/CatmullRom`,
    `spline/Hermite`). The shape depends on the neighbours, not on stored data.
- **Values are typed bundles.** A camera keyframe is position X/Y/Z + yaw/pitch/roll (angles wrap); FOV blends in
  focal-length space; orbit, time of day, speed, camera shake each have their own blending in `keyframe/change`.
  One progress value drives every channel of a keyframe.
- **Time can be warped.** Speed keyframes remap ticks to real time (`RealTimeMapping`) before curves are evaluated.
- **One evaluation path.** Playback, export and the in-world camera path preview all go through
  `EditorState.applyKeyframes` -> `KeyframeTrack.createKeyframeChange`.
- **Persistence.** Keyframes are saved with Gson (`Keyframe.TypeAdapter`), per replay, by `EditorStateManager`.
  Gson ignores unknown fields when loading, so extra fields don't break stock Flashback.
- **Copying is hand-written.** Each of the 11 keyframe classes builds its own `copy()`; undo, drag and paste all
  rely on it.

## Why there is probably no custom graph

Inferred from the code, not stated by Flashback's author:

1. Keyframes store only a preset name: custom curves need new saved data and a format that survives without the mod.
2. Values aren't scalars: a graph needs numeric channels, and every keyframe type has its own value maths.
3. Two curve systems that don't unify: pairwise eases suit handles; neighbour-based splines don't.
4. Hand-written `copy()` in 11 classes: any new field must be copied everywhere or it silently disappears.
5. Speed warping, and a timeline-only UI with no second editing surface.
6. The presets already cover most needs; a reasonable scope choice.

## Approach

Start with a **timing graph**: a custom curve is a cubic Bezier ease (like CSS `cubic-bezier(x1, y1, x2, y2)` or
After Effects' speed graph) attached to a keyframe and applied to its **outgoing segment**. It replaces only
Flashback's progress formula, so it works for every keyframe type and channel without touching value maths.
A value graph (real X/Y/FOV values with tangents) comes later, together with Channel Camera.

**Decided:**
- D/E (decided while building, defaults the user can revisit): value graph rather than speed graph; the segment
  timing editor stays a separate floating Curve Editor; tangent handles edit the shared per-track timing curve
  (independent per-channel tangents come with Channel Camera); graph point selection is the Graph Editor's own and
  doesn't change the Timeline selection, so the shown tracks stay put while editing.
- Timing graph first (A -> C), value graph later (D -> E).
- Overshooting presets (Back, elastic-style) are allowed; the UI warns on Time of Day and Speed tracks.
- Without Obsidian, a segment falls back to the keyframe's normal Flashback preset (the file still opens).
- A keyframe's custom curve always defines its outgoing segment, even if its preset is Hold, Smooth or Hermite; the
  preset only shapes the incoming segment and the without-Obsidian fallback. The fallback preset is only adjusted
  when the keyframe's incoming (left) side can stay exactly the same, so the previous segment never changes.

## Work

| PR | Scope | Size |
|---|---|---|
| **A: Curve math** | Pure `dev.obsidian.curve`: `CubicBezierEase` (time -> progress solver: Newton + bisection), validation, array/string encoding, polyline sampling for drawing, `EasePreset` (linear, CSS ease, sine/cubic/quint/expo in/out/in-out, back in/out/in-out). Unit tests. | S |
| **B: Data + evaluation** (done) | Transient mixin field on `Keyframe` (`EaseHolder`); copied by all 11 `copy()` methods; saved as `"obsidian_ease": [x1, y1, x2, y2]` by the base `Keyframe.TypeAdapter` **and** all 11 per-type adapters (Gson uses the runtime type's adapter for map values, e.g. editor states); hook at the head of `createKeyframeChange` so a keyframe with a curve shapes its outgoing segment (real-time warp applied). `CurveKeyframes.set` picks a fallback preset only when the keyframe's incoming side can stay identical (`FallbackPreset`). Verified at runtime by `DevCurveSelfTest`. Edits through Flashback's undo history are PR C's job. | M |
| **C: Graph Editor v1 (timing)** (done) | In the Graph Editor tab: the selected keyframe's outgoing curve on a 0-1 grid, two draggable handles, preset buttons, numeric fields, preview dot; "Apply to all selected" (works with master keyframes); "Custom" entry in Flashback's interpolation dropdown opening the tab; marker on keyframes with a custom curve; overshoot warning on Time of Day / Speed. | M-L |
| **D: Value graph (read-only)** (done) | Graph Editor tab next to the Timeline: actual values over time for selected tracks (FOV, time of day, camera X/Y/Z/yaw/pitch/roll, ...), sampled through `KeyframeTrack.createKeyframeChange` with playback's speed mapping (what `applyKeyframes` does), synced to timeline zoom and playhead; channel list with show/hide/solo, normalized or shared axis. The segment timing editor became the separate floating Curve Editor. | M |
| **E: Editable value curves** (done) | In the Graph Editor: select points (click, Shift, box) and drag values up/down or type them, one undo step each; tangent handles on selected points edit the segment's timing curve in value space (`SegmentHandles`). Values are per channel; timing stays shared per track until Channel Camera gives each channel its own track. Moving keyframes in time stays in the Timeline. | L |

## Risks

- A custom ease on a segment replaces Smooth/Hermite there (the segment becomes pairwise), as when mixing presets.
- Overshoot pushes values past their keyframes: fine for camera/FOV, odd for time of day and speed (hence the warning).
- B and C hook `createKeyframeChange`, `Keyframe.TypeAdapter`, every `copy()`, and the interpolation popup: safe with
  Flashback pinned to 0.39.9; re-check these first on any Flashback update.
