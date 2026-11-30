# Changelog

All notable changes are listed here. Versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- Project scaffold: Fabric 1.21.1 build against Flashback 0.39.9, smoke-test mixin into Flashback's client init, JUnit 5 tests, GitHub Actions build.
- Redesigned replay browser replacing Flashback's "Select Replay" screen: Obsidian purple/dark theme, thumbnails, details panel, live search, sort by date/name/world/length/size, keyboard navigation, folders, clear empty and incompatible-version states.
- Bundled Sora font (SIL Open Font License) for Obsidian UI, rasterized per GUI scale.
- Obsidian theme for the whole Flashback editor: obsidian palette and rounded shapes for every ImGui panel, menu, popup, tab and control; Sora as the editor font (Inter kept for Cyrillic, Greek and Vietnamese); Visuals panel as section cards with pill toggles; timeline accents, ruler, playhead and viewport focus outline recolored. Buttons, text fields, checkboxes and dropdowns get a dedicated `control` fill so they read as clickable on panels, cards and popups (editor and replay browser).
- Timeline track list: the scene dropdown and add-element button are pinned to the top of the track list (they stay visible while tracks scroll); "Add Element" is now an accent "+" button on the right and the scene dropdown stretches up to it.
- Timeline tabs: the timeline area now hosts tabs next to "Timeline"; a placeholder "Graph Editor" tab is the first (groundwork for curve/graph editors).
- Master keyframes: a purple "M" handle in the timeline header above every tick that has keyframes (on any track, including disabled/hidden ones). Click selects every keyframe at that tick, drag moves them all, right-click offers Delete all / Copy all (with icons). Muted grey-violet until selected or hovered; no tooltip. Masters are derived live from the keyframes, so they follow drags and split or merge automatically (moving only some keyframes off a tick keeps the old master and creates a new one). Uses Flashback's own selection, drag, undo, delete and copy.
- Custom curves groundwork (PR A of `docs/curves-plan.md`): cubic Bezier timing-curve math with a robust time solver, validation, encoding, drawing points, Flashback-preset fallback shape, and 17 easing presets (linear, CSS ease, sine/cubic/quint/expo/back in, out and in-out). Not visible in-game yet.
- Custom curves on keyframes (PR B): a keyframe can carry a timing curve that shapes its outgoing segment in playback, export and the camera path preview; it is copied with the keyframe (undo, drag, copy/paste) and saved as an extra `obsidian_ease` property that stock Flashback ignores. No editor UI yet (PR C). `OBSIDIAN_DEV_CURVE_TEST=1` runs a runtime self-test.
- Curve Editor (PR C of `docs/curves-plan.md`, a floating window that can be docked anywhere): edits the timing curve of the selected keyframes' outgoing segments. Resizable curve graph (divider) with two draggable handles (live in the viewport, one undo step per drag, Shift for fine control, frozen scale with headroom for overshoot), preset tiles that draw their curve (linear plus sine/cubic/quint/expo/back in and out), a slim strip with the values, a reset to the Flashback preset and an overshoot warning on time-of-day and speed tracks; shows Flashback's current preset when there's no custom curve. Edits apply to every selected segment (works with master keyframes). Ctrl+Z / Ctrl+Y work inside it. Timeline: keyframes with a custom curve show a tiny preview of it; the keyframe popup gains "Edit curve" (opens the Curve Editor); picking a Flashback preset there removes the custom curve.
- Ctrl+X (Cmd+X on macOS) cuts the selected timeline keyframes: copies them to the clipboard and deletes them in one undo step.
- `scripts/ui-screenshot.sh` to screenshot UI from a headless dev client (Linux); `SCREEN=editor` records a test replay and screenshots the editor; `TRACKS`, `TAB` and `XDO` add test tracks, pick a tab and script mouse input.

### Fixed
- Clicking a tab above the timeline cleared the keyframe selection; clicks above the timeline content are now ignored.
- Pasting keyframes into several tracks needed one Ctrl+Z per track; a paste is now a single undo step ("Pasted N keyframe(s)").
- Clicking the empty strip above the keyframes (next to the scene dropdown) was treated as a click on the first track; that strip now belongs to master keyframes.
- Timeline track list could not scroll when tracks only slightly overflowed: Flashback still sized the list for the old "Add Element" row instead of the taller pinned header, so no scrollbar appeared. The mouse wheel over the track names now scrolls the list too (over keyframes it still zooms).
- Bundled font license was ignored by Minecraft (resource names must be lower case); renamed to `sora-ofl.txt`.
- `runClient` crashed on startup (`ClassNotFoundException: BobbyConfig`): Loom dropped Flashback's bundled libraries (mixinconstraints, mixinsquared, lattice) from the dev client. They are now extracted from the Flashback jar and added to the dev runtime only.
