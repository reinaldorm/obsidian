# Manual in-game test checklist

Claude Code can build and unit-test, but cannot play the game. Run these with `./gradlew runClient` before merging a PR. Each feature PR adds its own section.

## Baseline (every PR)

- [ ] Game launches to the title screen without errors.
- [ ] Log contains `Obsidian loaded` and `Hooked into Flashback client init`.
- [ ] Record a short clip, open it in Flashback's editor, scrub the timeline.
- [ ] Export a few seconds of video; file plays.
- [ ] No new warnings/errors from `obsidian` in `run/logs/latest.log`.

## Minecraft 1.21.4 port

Run the whole list once on 1.21.4. These are the spots most likely to differ from 1.21.1:

- [ ] `runClient` starts Minecraft 1.21.4 with Flashback 0.39.9 (title screen shows 1.21.4); the log has no mixin errors.
- [ ] Record a replay, open it: the editor, Visuals panel (including Override Fog Colour), Timeline, Graph Editor and Curve Editor work.
- [ ] Replay browser thumbnails draw sharp with rounded corners (they use 1.21.4's new textured drawing).
- [ ] Export a short video; it plays.

## Replay browser (redesigned "Select Replay" screen)

Open it from the title screen's Flashback replay button (and from the editor's menu: File → open replay list).

- [ ] The new purple/dark browser opens instead of Flashback's old list; no vanilla dirt/blur background.
- [ ] Replays show thumbnail, name, world, length and date; folders show first with their replay count.
- [ ] Click selects a replay; the right panel shows thumbnail, name, world and Details (recorded, length, size, version, file).
- [ ] Double-click or Enter opens the replay in the editor. "Open replay" button does the same.
- [ ] Typing filters by name, world or file name; Backspace / Ctrl+Backspace edit; Esc clears the search, a second Esc goes back.
- [ ] Up/Down/Page Up/Page Down move the selection and keep it in view; mouse wheel scrolls.
- [ ] "Sort: …" cycles Date → Name → World → Length → Size; the arrow flips the direction; the choice is remembered next time (shared with Flashback's setting).
- [ ] A replay from another Minecraft version is dimmed, says "Different Minecraft version", shows a tooltip, and "Can't open" is disabled.
- [ ] Edit opens Flashback's edit screen and returns to the browser; renamed replay shows its new name.
- [ ] Delete (button or Delete key) asks to confirm; confirming removes the file and the row.
- [ ] Double-clicking a folder opens it; its title shows the folder name; Back returns to the parent list.
- [ ] Empty replay folder shows "No replays yet" with a "Load replay file…" button.
- [ ] "Load replay file…" and "Flashback options" open Flashback's file picker / settings.
- [ ] Text is sharp at GUI scale 2, 3 and 4 (Options → Video Settings → GUI Scale) and nothing overlaps at the smallest window size.

## Editor theme (Obsidian restyle of Flashback's editor)

Open any replay in the editor.

- [ ] Panels, menu bar, popups and dialogs use the dark violet palette; no blue or orange left in standard widgets.
- [ ] Editor text uses Sora; switching Minecraft's language to Russian/Ukrainian keeps Flashback's Inter (no missing glyphs).
- [ ] Visuals panel: GUI / World / Overrides / Other are rounded cards with a purple underline under the heading.
- [ ] Every Visuals option is a pill toggle (purple = on); clicking anywhere on the row flips it and the game updates.
- [ ] Turn on Override FOV: the "+" button appears next to the label and is clickable (adds an FOV keyframe); the FOV slider fits inside the card.
- [ ] Override Fog / Fog Colour / Time / Camera Shake / Roll sliders and the Weather / Sizing / Aspect dropdowns fit inside their cards.
- [ ] Timeline: ruler ticks and lines are muted; playhead is purple; drag-select box, export range and zoom bar handles are purple.
- [ ] Clicking the game view shows a purple focus outline.
- [ ] Preferences → UI scale: changing it keeps spacing proportional (no squashed or huge padding).
- [ ] Every button has a visible fill before hovering, including in popups (click a player: Look At, Spectate, Copy UUID, Set Audio Source); text fields, checkbox boxes and dropdowns are visible too.
- [ ] Replay browser: search box, Edit, Delete, Load replay file…, Flashback options and Back all have a visible fill.
- [ ] Other windows (Player List, Movement, Render Filter, Export) look consistent and still work.

## Timeline header and tabs

- [ ] The scene dropdown and a purple "+" button sit at the top of the track list; the dropdown stretches up to the "+".
- [ ] "+" opens the Add Element menu (Camera, FOV, …); adding an element works as before; hovering "+" shows "Add Element".
- [ ] Add tracks until they just overflow the timeline (e.g. 6-7 at default size): a scrollbar appears and the last track can be reached.
- [ ] Mouse wheel over the track names scrolls the track list; mouse wheel over the keyframe area still zooms.
- [ ] With enough tracks to scroll, the header stays at the top; tracks scroll underneath without showing through, on both the name column and the keyframe area.
- [ ] Track names still line up with their keyframe rows; clicking, dragging and box-selecting keyframes hits the right track (including after scrolling).
- [ ] Scene dropdown still switches, creates, renames and deletes scenes.
- [ ] The timeline's top strip is a tab bar; extra timeline-area tabs (the value Graph Editor, PR D) dock there.
- [ ] Restarting the game keeps the tab layout (ImGui remembers it).

## Master keyframes

Add a few tracks (e.g. Camera, FOV, Time of day) with keyframes, some on the same tick.

- [ ] A purple "M" circle sits in the header strip above every tick that has at least one keyframe (a lone keyframe gets one too); none above empty ticks.
- [ ] Masters are a muted grey-violet at rest and turn full purple when selected or hovered; hovering shows a faint guide line down through the tracks (no tooltip).
- [ ] While dragging, only Flashback's own tick-offset tooltip shows (nothing from masters).
- [ ] Click a master: every keyframe at that tick is selected, on all tracks, including disabled/hidden ones; the master turns full purple.
- [ ] Drag a master: all its keyframes move together and the master follows; Ctrl+Z undoes the move.
- [ ] Click a master, then drag from one of its keyframes: all of them move (the whole selection), master follows.
- [ ] Select only some keyframes at a tick (click / Ctrl+click) and drag them away: the master stays above the ones left behind, and a new master appears above the moved ones. Moving them back merges into one master.
- [ ] Ctrl+click a master adds its keyframes to the current selection.
- [ ] Right-click a master: menu shows only "Delete all" (trash icon) and "Copy all" (copy icon). Delete all removes them (Ctrl+Z restores); Copy all shows "Copied N keyframe(s)" and Ctrl+V pastes them.
- [ ] After a master is selected, Delete / Ctrl+C / Ctrl+Z keys act on its keyframes.
- [ ] Clicking empty space in the master strip clears the selection and never selects keyframes on the first track.
- [ ] Dragging a box that starts in the master strip selects the keyframes inside it (Ctrl keeps the previous selection).
- [ ] Select two masters (click, Ctrl+click) and drag either master: every selected keyframe moves together. Ctrl+click a selected master deselects its column.
- [ ] Alt-drag (scale) and Shift-drag (snap) still work when started from a master.
- [ ] Masters behave when scrolled, zoomed in/out, and with the timeline at different heights.

## Custom curves

- PR B regression check: open an existing project made before this change; every track plays, scrubs and exports exactly as before (no keyframe has a custom curve yet, so nothing should change).
- PR B runtime self-test (Linux dev only): `SCREEN=editor CURVE_TEST=1 XDO="sleep 45" scripts/ui-screenshot.sh out.png`, then run again without the sleep; every `CURVE-TEST` line in `run/logs/latest.log` must say PASS.

### Curve editor (PR C)

- [ ] Select a keyframe that has a next keyframe, right-click it and choose Edit curve: the Curve Editor opens as a floating window (drag its title to dock it anywhere, e.g. next to the Timeline; close it with its X): Flashback's current preset shows as a dashed curve with grey handles; the strip under the graph says "Flashback preset".
- [ ] Click a preset tile (e.g. Back out): the curve updates, the tile turns purple, the strip shows the four values and a reset icon; playing the replay shows the new motion.
- [ ] Drag a handle: it stays under the cursor (also above 100% / below 0%), the viewport updates live; Shift gives finer movement; one Ctrl+Z (inside the Curve Editor) undoes the whole drag, Ctrl+Y redoes it.
- [ ] After releasing a handle the graph doesn't rescale or jump.
- [ ] Drag the divider between graph and presets: the graph resizes (between ~30% and 85% of the width); preset tiles reflow.
- [ ] Select several keyframes (or click a master): the strip says "N segments" and edits apply to all of them.
- [ ] The reset icon (tooltip "Use the Flashback preset again") removes the custom curve.
- [ ] Time of day or Speed track with an overshooting curve shows the warning icon with an explanation on hover.
- [ ] Timeline: keyframes with a custom curve show a small curve preview to their right.
- [ ] Right-click a keyframe: "Edit curve" opens (or reopens) the Curve Editor; with a custom curve the popup says so; choosing a different Type there removes the custom curve.
- [ ] Empty states: nothing selected / last keyframe on a track / non-blending keyframes (e.g. audio) each show a clear message.
- [ ] Export a short clip with a custom curve: the video matches the preview.
- [ ] The Curve Editor is closed when the editor opens; it only appears from "Edit curve".

### Value Graph Editor (PR D)

- [ ] A "Graph Editor" tab sits next to "Timeline" in the timeline's tab bar (on a fresh layout; an existing layout keeps where you put it).
- [ ] With nothing selected it says "Select keyframes in the Timeline to see their values over time."
- [ ] Select keyframes on a camera track and open the tab: the left list shows the track with X, Y, Z, Yaw, Pitch, Roll, each with a colored dot and its value at the playhead; the graph shows one colored curve per channel with square points at the keyframes (selected keyframes white with a purple ring).
- [ ] The curves match playback: Linear/Ease/Smooth/Hermite segments, a Hold step (flat, then a vertical jump), and a custom curve (e.g. Back out overshoot) all look like the camera moves. Before the first and after the last keyframe a dashed line shows the held value.
- [ ] FOV, Time of Day, Speed (shown as 1x, 2x...), Camera Shake, Orbit and Entity tracking tracks show their values; Audio/Freeze tracks say "No values to graph".
- [ ] Click a channel row: its curve hides (hollow dot); click again to show. Ctrl-click shows only that channel; Ctrl-click it again shows all.
- [ ] "Normalize" on: every channel fills the height (labels Min/Max). Off: one shared value axis with numbers.
- [ ] Hover a keyframe point: tooltip with track, channel, exact value and time.
- [ ] The time axis matches the Timeline's zoom; the mouse wheel over the graph zooms around the cursor (and the Timeline follows), Shift+wheel pans.
- [ ] Click or drag in the ruler at the top: the playhead moves there and the replay pauses; dragging backwards jumps on release.
- [ ] Play the replay: the playhead line moves and the values in the list update.
- [ ] Ctrl+Z / Ctrl+Y work while the Graph Editor tab is focused.

### Value Graph Editor editing (PR E)

- [ ] Click a keyframe point: it turns white with a purple ring; the strip under the graph shows "<track> <channel> at <time>" and a value field. Esc or a click on empty space clears the selection.
- [ ] Drag the point up/down: the value changes live (curve, viewport, list value); Shift gives finer movement; one Ctrl+Z (in the Graph Editor) undoes the whole drag, Ctrl+Y redoes it.
- [ ] Type a value in the field and press Enter: the keyframe gets exactly that value (one undo step).
- [ ] Shift-click adds/removes points; drag on empty space draws a box and selects the points inside (Shift adds). Dragging one selected point moves all of them by the same amount (in normalized mode, by the same fraction of each channel's height). The strip says "N keyframe values selected".
- [ ] Works with Normalize on and off; the scale doesn't change during a drag (it re-fits after release).
- [ ] Selected points on blending tracks show tangent handles (grey when the segment uses a Flashback preset, white once it has a custom curve; none on a Hold segment). Drag a handle: the segment's timing reshapes live for every channel of the track (the tooltip says so), the Curve Editor shows the same curve, the timeline shows the custom-curve marker; one Ctrl+Z undoes it.
- [ ] Edited values persist after saving and reopening the project; FOV stays within 0.1-179.9, Speed above 0, Time of Day whole numbers; Camera Shake X and Y stay linked unless "Split Y/X" is on.
- [ ] Editing values on a disabled (hidden) track works and the playback ignores it, as for Flashback's own edits.

### Separate channels data (PR F1)

No UI yet, so this is a regression check plus the dev self-test.

- [ ] Open an existing project (made before this change): every track plays, scrubs and exports exactly as before; the Graph Editor shows the same curves.
- [ ] Edit, drag, copy/paste, undo/redo keyframes on camera and FOV tracks as usual: nothing behaves differently (tracks are only separate once F2's toggle is used).
- Runtime self-test (Linux dev only): `SCREEN=editor CHANNEL_TEST=1 XDO="sleep 45" scripts/ui-screenshot.sh out.png`, then run again without the sleep; every `CHANNEL-TEST` line in `run/logs/latest.log` must say PASS (switching modes, exact equivalence when every channel is keyed, rebake, undo/redo, self-heal, channel curves, copy, JSON, persistence).

### Separate channels in the Graph Editor (PR F2)

- [ ] Select keyframes on a camera track: its name in the Graph Editor's channel list has a chain button. Hover: the tooltip explains Linked. Click: the button turns purple with a broken chain ("Separated channels", one Ctrl+Z); the curves don't move. Click again: linked, curves unchanged at every keyframe.
- [ ] FOV, time of day and other single-value tracks have no chain button.
- [ ] Separate: double-click the Pitch curve between two keyframes: a Pitch-only key appears there, selected (the timeline gets a keyframe at that tick); other values don't move. Known: the curve's *shape* next to the new key can change a little (the new key uses the interpolation of the keyframe before it), but it passes through the same value there.
- [ ] Separate: drag a Yaw point sideways: only Yaw's key moves (strip shows "Move +0.70s (14 ticks)"), other values keep their points at the old tick; release commits (one Ctrl+Z restores it). Dragging onto another Yaw key shows the target muted and the strip says it can't move there; releasing does nothing.
- [ ] Up/down drag still changes values (the first movement decides the axis); Shift is fine for both.
- [ ] Separate: a selected point's handles edit only that value's curve (white once customized; the tooltip says "this value's own curve"); the other values and the Curve Editor's shared curve are unchanged.
- [ ] Delete (or Backspace) with Graph Editor focus removes the selected keys: on a separate track just those values' keys (the keyframe stays while another value is keyed there), on a linked track the whole keyframes. Deleting every key of a value shows "Every value needs at least one key..." and changes nothing.
- [ ] Linked track: sideways drag moves whole keyframes (every value), double-click adds a whole keyframe on the curve.
- [ ] Save, reopen: separate mode, keys and per-value curves are kept. Open the project in stock Flashback (without Obsidian): the camera still plays the same path.
- Runtime self-test now also covers moving (value and curve travel with the key, collisions refused), adding and deleting keys.

### Separate channels in the Timeline and Curve Editor (PR F3)

- [ ] On a separate track, a keyframe where only some values are keyed (e.g. after moving one value's key in the Graph Editor) has a small hole in its middle; fully keyed keyframes and linked tracks look as before.
- [ ] Hover such a keyframe: the tooltip lists "Keyed here: ..." and "Not keyed: ..."; it doesn't show while a popup covers the keyframe or while dragging.
- [ ] Right-click it: the popup shows "Only some values are keyed here" and "Key all values here". Click it: the hole goes away, every value keeps its value at that keyframe (the curve between keyframes can change shape a little), one Ctrl+Z restores it. With several keyframes selected, it keys all partly keyed ones in one step. Fully keyed or linked keyframes don't show the button.
- [ ] Select a keyframe on a separate track and open the Curve Editor: a muted note at the bottom of the graph says the curve applies to values keyed there without their own curve. Linked tracks show no note.

### Null parenting data (PR N1)

A regression check plus the dev self-test; the editor UI is checked in the next section.

- [ ] Open an existing project (made before this change): every camera track plays, scrubs and exports exactly as before; keyframe edits, drags, copy/paste and undo/redo behave as before.
- [ ] Separate channels (Graph Editor chain button) and custom curves still work on camera tracks.
- Runtime self-test (Linux dev only): `SCREEN=editor PARENT_TEST=1 XDO="sleep 40" scripts/ui-screenshot.sh out.png`, then run again with `PARENT_TEST=1` and no sleep; every `PARENT-TEST` line in `run/logs/latest.log` must say PASS (adding a null, parenting keeps the world motion, moving and turning the null carries the camera, undo/redo, following the null past the camera's last keyframe, typed values and new captures, nulls never drive the camera, export of a copied state, JSON and copy, deleting the null and undoing it, unparenting, persistence).

### Null parenting in the Timeline (PR N2)

- [ ] Add Element > Null (last entry): a "Null 1" track appears with the null icon and one keyframe at the playhead, at the current view; a second one is "Null 2". One Ctrl+Z removes it.
- [ ] The null's name and keyframes look like an enabled track's; its eye toggle is greyed out, clicking it does nothing, and its tooltip says a null never drives the camera. Playing the replay, the null never moves the view.
- [ ] Record a camera track with a few keyframes, then its menu (the "..." button or right-click on its name) > Parent to > Null 1: the track gets the arrow icon, and hovering its name says "Parented to Null 1". Playback looks exactly as before.
- [ ] Fly somewhere else, put the playhead on the null's keyframe and press the null track's "+" (Add keyframe), which replaces it with the current view (or type a position in its keyframe popup): the camera's whole path moves with it; facing another direction before pressing "+" swings the camera around the null. Ctrl+Z / Ctrl+Y undo and redo each change.
- [ ] Give the null a second keyframe later than the camera's last one: after its own last keyframe the camera keeps riding along with the null until the null's last keyframe.
- [ ] Camera path on (Visuals): the null is drawn at the playhead as a small box with three colored axes and a grey line to the camera; the camera path also shows the part carried by the null after the camera's last keyframe.
- [ ] Menu > Unparent: the camera stays where it was at each keyframe; the icon goes back to the camera. Parent to is disabled (with a tooltip) when there is no null or the track has no keyframes.
- [ ] Make null on a camera track with keyframes: it becomes a null (icon, greyed-out toggle); if it was parented, the link is dropped. Make camera on a null: it becomes a normal (disabled) camera track, and cameras parented to it play their own keyframes again. Each is one Ctrl+Z.
- [ ] Rename a null (double-click or Rename): the name sticks; deleting the null and undoing it brings it back (named "Null" until renamed again, since Flashback's undo doesn't keep names).
- [ ] Open the project in stock Flashback 0.39.9 (Obsidian removed): it opens; the null is a disabled camera track and the parented camera plays right at its keyframes.
- Runtime self-test: as for N1 (`PARENT_TEST=1`); the N2 checks (icons, path preview ticks, Make null / Make camera on a spare track) also run on the persistence run. `SCREEN=editor PARENT_VIEW=1 scripts/ui-screenshot.sh out.png` shows the test null in the world with the camera path on.

## Timeline clipboard

- [ ] Select keyframes on several tracks (e.g. click a master), Ctrl+C, move the playhead, Ctrl+V: they paste at the playhead.
- [ ] One Ctrl+Z removes the whole paste (all tracks); Ctrl+Y brings it all back.
- [ ] Ctrl+X on a selection removes it and puts it on the clipboard; Ctrl+V pastes it back at the playhead; one Ctrl+Z restores a cut.
- [ ] Ctrl+X with nothing selected does nothing; Ctrl+X while typing in a text field (e.g. a track name) doesn't touch keyframes.
- [ ] Pasting into a single track still works and is one undo step, as before.

## Playback shortcut

- [ ] Ctrl+Space (also Ctrl on macOS) plays and pauses, whether the timeline, the Graph Editor or the game view has focus; the camera doesn't move up when pressing it.
- [ ] At the end of the replay, Ctrl+Space restarts from the beginning (Flashback's own behaviour).
- [ ] Space alone still flies the camera up; Ctrl+Space while typing in a text field doesn't toggle playback.
