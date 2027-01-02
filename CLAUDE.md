# Obsidian - Flashback Addon

Client-side Fabric addon that extends the Flashback replay mod via mixins. Mostly written by Claude Code; the user reviews PRs and tests in-game.

## Targets (change only deliberately, all together)

- Minecraft 1.21.4, Fabric Loader 0.16.12, Fabric API 0.119.4+1.21.4, Java 21
- Flashback **0.39.9 exactly**, its Minecraft 1.21.4 build (`flashback_version` in `gradle.properties`; Modrinth Maven
  by version id `flashback_modrinth_id`, since every Minecraft build of a release shares the version number)
- Mojang official mappings (same as Flashback)

## Commands

- `./gradlew build` — compile, test, produce `build/libs/obsidian-<ver>+mc1.21.4.jar`
- `./gradlew test` — JUnit 5 unit tests (no game)
- `./gradlew runClient` — dev client with Flashback; the user runs this for in-game checks

On Windows use `.\gradlew.bat`.

## Flashback source reference

Read-only clone at `../flashback-upstream` (branch `1.21.4`, checked out at commit `eac46746` = 0.39.9;
`git clone --branch 1.21.4 https://github.com/Moulberry/Flashback ../flashback-upstream && git -C ../flashback-upstream checkout eac46746`). Use it to find classes/methods to hook.

**License rule:** Flashback is "All rights reserved, do not redistribute". Never copy Flashback source into this repo, never commit its jar, never shade it. Write original code that calls or mixes into it.

## Architecture rules

- `dev.obsidian` — pure logic (math, curves, data models). No Minecraft/Flashback imports where avoidable, so it is unit-testable.
- `dev.obsidian.mixin.flashback` — mixins into Flashback classes. Always `@Mixin(value = X.class, remap = false)`. Keep them thin: delegate to logic classes.
- `dev.obsidian.mixin` (root) — mixins into Minecraft classes (normal remapping).
- Mixin method names prefixed `obsidian$` to avoid clashes.
- New keyframe types: register through Flashback's public `KeyframeRegistry.register(...)` before adding mixins.
- Prefer injecting at stable points (method HEAD/TAIL, return) over `@Redirect`/`@Overwrite`; those break other mods and Flashback updates.

## UI design

All UI work follows [`docs/design.md`](docs/design.md) (palette, spacing, components, wording). Obsidian
restyles Flashback's whole editor to this guide, not just its own windows. Layout comes from the screenshots
in `docs/design/reference/`; colors come only from the guide's obsidian purple/dark palette (never the
reference's red). Read it before building or changing any UI. Screenshot new UI with
`scripts/ui-screenshot.sh <out.png> [down-presses] [WxH] [gui-scale]` (prefix `SCREEN=editor` for the
Flashback editor; first run records `run/flashback/replays/obsidian-dev.zip`) (uses `DevHooks`, xvfb, xdotool,
ImageMagick) at GUI scale 2 and 3, and compare against the reference before opening the PR. Draw vanilla screens with
`client.ui.UiDraw` (rounded shapes, Sora font faces); ImGui with `client.editor.ObsidianWidgets` and
`ui.ImColors.abgr(...)` (ImGui colors are ABGR); colors always from `ui.Palette`.
Timeline-area editors (the value Graph Editor, future time-based tools) are ImGui windows docked as tabs next to
the Timeline: render after `TimelineWindow.render()` and dock with
`setNextWindowDockID(TimelineDock.dockId(), FirstUseEver)`. Tool panels that aren't time-based (the segment
Curve Editor) float by default and can be docked anywhere (`client.editor.CurveEditorWindow`). Editor screenshot
extras: `TRACKS=n`, `TAB=curve|graph|timeline`, `XDO="<xdotool steps>"`, `KEEP_MOUSE=1`, `CURVE_TEST=1`, `CHANNEL_TEST=1`.

## Workflow

- One feature per branch (`feat/...`, `fix/...`) and PR; `main` must always build.
- Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `build:`).
- Every feature: unit tests for its logic, a section in `docs/manual-test.md`, an entry under `[Unreleased]` in `CHANGELOG.md`.
- A change is not "done" until `./gradlew build` passes. Say plainly what was not verified in-game.

## Planned features (ported from an earlier discarded fork)

1. Custom curves — timing graph (cubic Bezier eases per keyframe segment) in the Graph Editor tab, then value
   curves. Full analysis, decisions and PR breakdown (A-E): [`docs/curves-plan.md`](docs/curves-plan.md). The
   earlier "FOV curve editor" idea is folded into this.
2. Separate channels (Channel Camera) — per-track Linked / Separate mode: each camera/orbit/shake/entity-tracking
   value gets its own keyframe times and curves, stored as a "keyed" mark on the normal track's keyframes so stock
   Flashback still opens the project. Decisions and PR breakdown (F1-F3): [`docs/channels-plan.md`](docs/channels-plan.md).
3. Null parenting — After Effects-style nulls: a camera track parented to a Null track (a marked, stock-disabled Camera
   track) keeps its own keyframes relative to the null, so the null carries it. Plan and PR breakdown (N1-N3):
   [`docs/null-parenting-plan.md`](docs/null-parenting-plan.md) (open decisions at the end).
