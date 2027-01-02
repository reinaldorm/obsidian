# Obsidian UI style guide

All Obsidian UI follows this guide, **including Flashback's own editor**: Obsidian restyles the whole
Flashback editor (menu bar, side panels, timeline, popups) so everything reads as one app.

Layout and component shapes come from the reference screenshots in [`design/reference/`](design/reference/)
(a third-party replay editor the user picked). We borrow its **layout and shapes only**. Its red-brown
palette is replaced by Obsidian's own purple/dark palette below, and we never use its name, logo, icons or
other assets.

Flashback's editor is drawn with Dear ImGui, so every value below maps onto `ImGuiStyle` colors/vars or
`ImDrawList` calls. Values marked *(verify)* are estimates and get confirmed the first time they're built.

![Palette preview](design/palette-preview.png)

## Look in one sentence

Volcanic-glass near-blacks with a cold violet tint, one crying-obsidian purple accent used only for
"on / active / primary", soft rounded shapes, and calm, compact rows of label-left / control-right settings.

## Colors

![Swatches](design/palette-swatches.png)

| Token | Hex | Used for |
|---|---|---|
| `bg.base` | `#0E0B14` | Outermost background, behind panels |
| `bg.toolbar` | `#120E19` | Timeline toolbar strip, divider lines between areas |
| `bg.surface` | `#19141F` | Panels, windows, menu bar, timeline, input fields |
| `bg.raised` | `#251D30` | Section cards, inactive tabs, scrollbar track |
| `bg.raised.hover` | `#342844` | Hover on raised elements, scrollbar thumb |
| `control` | `#3D3053` | Buttons, text fields, checkboxes, dropdowns at rest (one step above every surface) |
| `control.hover` | `#4A3B62` | Same controls when hovered |
| `line.grid` | `#2C2438` | Timeline gridlines, subtle separators |
| `line.strong` | `#3D3350` | Structural dividers that must stay visible (timeline track divider, ruler baseline) |
| `accent` | `#7C3AED` | Active tab, toggle on, selected track, primary button, active tool |
| `accent.hover` | `#8B52F0` | Hover on accent-filled buttons |
| `accent.dim` | `#4C2A85` | Playhead line, accent at rest on dark backgrounds |
| `toggle.off` | `#4A3D5F` | Toggle track when off |
| `text.primary` | `#F1EEF7` | Headings, labels on accent, toggle knob, icons |
| `text.body` | `#CBC3D8` | Setting labels, normal text |
| `text.muted` | `#8D84A1` | Placeholders ("Search elements…"), status bar, empty-state text |

Contrast (WCAG): `text.primary` on `accent` 4.97:1, `text.body` on `bg.raised` 9.5:1,
`text.muted` on `bg.surface` 5.1:1 and on `bg.raised` 4.6:1. Keep any new pair at 4.5:1 or above for text.

Rules:
- **Accent means state.** Purple marks only what is on, selected, active or the primary action. Never use
  it for decoration or large fills beyond a single selected row.
- **No red anywhere** except a destructive-action confirmation, if one is ever needed.
- No gradients, no drop shadows, no glow. Surfaces stay violet-tinted near-blacks, never neutral grey or
  pure black (the black around the game viewport is the letterbox, not a UI color).
- Errors use `text.primary` on `bg.raised` with a clear message; there is no separate warning palette.

## Shape and spacing *(verify against first build; screenshots are at 75% UI scale)*

| Token | Value | Notes |
|---|---|---|
| Corner radius, cards / windows | 6 px | Section cards, panels |
| Corner radius, buttons / tabs | 4 px | Tabs, tool buttons, Export button |
| Corner radius, toggles | full (pill) | |
| Card gap | 6 px | Vertical space between section cards |
| Card padding | 10 px horizontal, 8 px vertical | |
| Row height | 28 px | One setting per row |
| Tab gap | 6 px | |
| Border width | 0 | Separation comes from surface color steps, not outlines |

## Typography

- One family: **Sora** (Regular 400 and Bold 700), SIL Open Font License, bundled in
  `assets/obsidian/font/`. Chosen for Obsidian specifically; do not use the reference product's font
  (Space Grotesk). Vanilla-rendered screens use it through `UiDraw` (one variant per GUI scale, body 9 px,
  title 13 px). Loading it into Flashback's ImGui context is untested; until it is, ImGui windows use
  ImGui's default font with the sizes and weights below.
- Sizes: section heading ≈ 1.15× body, bold; body/labels 1×; status bar and empty states ≈ 0.85×.
- Labels for settings, tabs and section headings use **Title Case** short nouns ("Rule of Thirds",
  "Override FOV"), matching the reference. Sentences (hints, empty states, errors) use sentence case.
- No all-caps labels, no eyebrow text above headings.

## Components

**Tabs.** Row of small filled pills at the top of a panel. Active: `accent` fill, `text.primary`.
Inactive: `bg.raised` fill, `text.body`. No underline, no border.

**Section card.** Collapsible block on `bg.raised`. Header: bold heading text on the left with a short
2 px `accent` underline the width of the word, chevron (▼ open / ▶ closed) on the right. Body: setting rows.

**Setting row.** Label left in `text.body`, control right-aligned to the card's padding edge. One setting
per row, no descriptions inline (use a tooltip on hover if needed).

**Toggle.** Pill switch. On: `accent` track, knob right. Off: `toggle.off` track, knob left. Knob is
`text.primary`.

**Primary button.** `accent` fill, `text.primary` label, 4 px radius (e.g. "Export"). Only one primary
button visible per area. **Secondary button**: `control` fill, `text.body` label, `control.hover` on hover
(e.g. "Edit", "Back", "Look At"). Every clickable control has a visible fill at rest, whatever its label says;
nothing clickable is styled as plain text.

**Tool button (toolbar).** Icon only, transparent at rest; when active, `accent` filled rounded square
behind a `text.primary` icon. Tooltip on hover names the action.

**Text field.** `control` fill, `text.muted` placeholder ending in "…", no border. Checkbox frames and
dropdowns use the same `control` fill.

**Timeline.**
- Toolbar strip on `bg.toolbar`: transport and tool icons left, view controls right.
- Track list on the left: selected track is a full `accent` row with an eye toggle on the left and
  keyframe navigation (◁ ◇ ▷) on the right.
- Ruler with time labels in `text.muted`, gridlines in `line.grid`.
- Playhead: thin `accent.dim` line with an `accent` marker at the ruler.

**Timeline tabs.** The top strip of the timeline area is a tab bar (ImGui dock tabs): "Timeline" first, then
editor tabs such as "Graph Editor". Selected tab: `accent`; others: `bg.raised`. New timeline-area editors are
added as tabs here, not as floating windows.

**Track list header.** Pinned to the top of the track column and never scrolls: scene dropdown on the left
stretching to the add button, square "+" add button on the right in `accent` (the one accent control in the
column, so adding stands out), `bg.surface` behind it with a `line.grid` hairline below. Tracks scroll underneath
and are clipped at its bottom edge.

**Master keyframe.** In the track list header strip, right of the scene dropdown and "+", above the keyframe area:
a circle with an "M", centered on its tick. At rest it is muted (`toggle.off` grey-violet fill, `text.body` "M"), not a
darker purple, so the strip stays calm; selected (every keyframe at its tick is selected) or hovered it turns full `accent` (same purple as
"+"), with a faint accent guide line down through the tracks on hover (not while dragging). No tooltip.
Right-click menu: "Delete all" and "Copy all" only, each with its icon on the right (trash, copy). One master per
tick that holds any keyframe; never shown for empty ticks.

**Curve Editor.** Floating tool window (dockable anywhere), opened from "Edit curve". Left (about 60% by default, resizable with a divider between 30% and 85%):
graph well (`bg.base`, 6 px radius) with `line.grid` quarter lines, `line.strong` 0%/100% and 0/1 edges, headroom
above 100% and below 0% for overshoot, the curve in `accent` (custom) or dashed `text.muted` (Flashback's preset),
handle lines in `text.muted`, handles as white dots with an accent ring on hover/drag (grey "ghost" handles before
customizing), and a looping `accent.hover` preview dot. The scale freezes during a drag and only grows while the
same segments are edited. Under the graph: one slim strip with the values (read-only), the selection count, an
overshoot warning icon when relevant and a reset icon button; no other details. Right: preset tiles (`control`
squares drawing their curve, label underneath, active tile `accent.dim`), linear plus in and out variants only.

**Graph Editor (value graph).** Timeline tab, After Effects-style. Left: channel list on `bg.surface` (a
"Normalize" toggle, then per track its name in `text.primary` and one row per channel: colored dot, name in
`text.body`, value at the playhead right-aligned in `text.muted`; hidden channels get a hollow dot and muted name;
row hover `bg.raised`). Right: graph well (`bg.base`, 6 px radius) with a ruler band on `bg.toolbar` (time labels
`text.muted`, `line.strong` baseline), `line.grid` time and value lines, value labels inside the left edge (Min/Max
when normalized). Curves 1.8 px in the channel colors below; keyframe points are small rounded squares in the channel
color, selected ones `text.primary` with an `accent` ring; held values before/after the keyframes dashed at ~45%
alpha. Playhead as on the Timeline (`accent.dim` line, `accent` marker). Selected points: `text.primary` with an `accent`
ring; tangent handles as in the Curve Editor (`text.muted` line, white dot, grey ghost before customizing, accent ring
on hover/drag); box selection a thin `accent` outline over a faint `accent` fill. Under the graph, one slim strip: the
selected point's name and a value field, a count for several, or a one-line hint in `text.muted`.
Linked/Separate: a square chain icon button at the right of a multi-value track's name row (Material "link" in
`text.body`, hover `bg.raised`; Separate: "link_off" in `text.primary` on an `accent` fill). Separate tracks draw a
channel's points only where it is keyed. Sideways drag preview: a thin `text.muted` guide from the old point to the
new one drawn selected; a target that isn't allowed is a hollow `text.muted` square and the strip says why.
Timeline: a keyframe with only some values keyed gets a small round hole (`bg.base`) in its middle, any shape.

**Graph channel colors.** Only for value-graph lines and their legend dots, in channel order (X, Y, Z, yaw, pitch,
roll, then repeat): lavender `#B794F6`, teal `#5EEAD4`, sky `#60A5FA`, orchid `#F0ABFC`, amber `#FCD34D`, lime
`#A3E635`. Light, cool hues readable on `bg.base`; still no red. The null marker in the world reuses the first three
for its X/Y/Z axes.

**Null tracks (null parenting).** In the track list a null shows Material "filter_center_focus" instead of the camera
icon and an unnamed one reads "Null" (new ones are "Null 1", "Null 2", ...); a parented camera shows
"subdirectory_arrow_right". A null is drawn like an enabled track (name and keyframes at full strength) although
Flashback keeps it disabled; its enable toggle is inactive, in `text.muted`, with a tooltip saying why. Hovering the
name says what the null moves, or which null carries the camera. Track menu: after a separator, "Make null" (or
"Make camera" on a null), "Parent to" with a submenu of nulls (the current one checked and disabled) and "Unparent";
disabled items explain themselves in a tooltip. "Null" is the last entry of Add Element. In the world (camera path
on): a small box at the null's center in `text.body`, its three axes in the graph channel colors, and a `text.muted`
line to each camera parented to it.

**Status bar.** Bottom strip on `bg.surface`. Left: a one-line contextual hint in `text.muted`
("Camera 1 track: click to select or drag its name to reorder."). Right: small metrics.

**Empty state.** One centered sentence in `text.muted` that says what to do next
("Select or add a keyframe to edit its properties."). No icon, no illustration.

**Scrollbar.** Thin, `bg.raised` track with `bg.raised.hover` thumb, inside the panel's right edge.

## Layout

```
┌ menu bar ─────────────────────────────────────────────── [Export]  Exit ┐
│ ┌ viewport ─────────────────────────────┐ ┌ side panel ───────────────┐ │
│ │                                       │ │ [Tab] [Tab] [Tab]          │ │
│ │                                       │ │ ┌ Section ─────────── ▼ ┐  │ │
│ │                                       │ │ │ Label          (toggle)│  │ │
│ │                                       │ │ └────────────────────────┘ │ │
│ └───────────────────────────────────────┘ └────────────────────────────┘ │
│ ▶ ⟲ 00:00:00.00 1x [tools]                         [view controls] 100%  │
│ Search…  [+] │ 0.00s   0.50s   1.00s   1.50s …                          │
│ ▌Track 1 ◁◇▷ │ │                                                        │
│ hint text                                                   metrics     │
└──────────────────────────────────────────────────────────────────────────┘
```

- Everything is left-aligned except controls in setting rows (right) and empty states (centered).
- Flashback's existing windows are restyled to these tokens, and Obsidian's own windows (for example the
  FOV curve editor) use the same surfaces, cards and rows, so it all reads as one app.
- Restyling Flashback happens through a theme applied at Flashback's ImGui style setup (one thin mixin
  delegating to a theme class), not by patching each window. Implementation: `client.editor.ObsidianTheme`
  (all `ImGuiCol` colors and style sizes, scaled by Flashback's UI scale), `client.editor.ObsidianWidgets`
  (section cards, pill toggles), `client.editor.EditorFonts` (Sora in ImGui). Hard-coded Flashback colors
  (timeline accents, ruler, playhead, viewport focus outline) are swapped one by one in their mixins.
- In ImGui, setting rows inside a section card leave ~40% of the card for the label of sliders and dropdowns;
  toggles keep the label left and the switch on the card's right padding edge.

## Writing

- Name things by what the user does or sees: "Override FOV", not "fovOverrideEnabled".
- Buttons say exactly what happens ("Add keyframe", "Reset curve"), and the result uses the same verb.
- Empty and error states tell the user what to do next, in one sentence.

## Don't

- Use the accent for anything that isn't on / selected / active / primary.
- Add outlines or borders around cards, tabs or fields.
- Leave a clickable control without a visible fill at rest, or give a control the same color as the surface
  it sits on (panels, cards and popups all differ from `control`).
- Use gradients, shadows, glow, or blur.
- Use all-caps labels, eyebrow labels, or `→` on buttons.
- Copy the reference product's name, logo, icons, assets or its red palette.
- Use red, or any color outside the palette table (and the graph channel colors, for graph lines only).

## Changing this guide

Update this file in its own small PR (`docs: ...`), and add new reference images to `design/reference/`.
