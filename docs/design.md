# Obsidian UI style guide

All Obsidian UI follows this guide. It is drawn from the reference screenshots in
[`design/reference/`](design/reference/) (a third-party replay editor the user picked as the target look).
We borrow the **style** (palette, spacing, component shapes, layout patterns), never its name, logo,
icons or other assets.

Obsidian's UI is drawn with Dear ImGui inside Flashback's editor, so every value below is meant to map
onto `ImGuiStyle` colors/vars or `ImDrawList` calls. Values marked *(verify)* are estimates from the
screenshots and get confirmed the first time they're built.

## Look in one sentence

Warm charcoal surfaces with a faint red-brown tint, one hot red accent used only for "on / active /
primary", soft rounded shapes, and calm, compact rows of label-left / control-right settings.

## Colors

Sampled from the reference screenshots.

| Token | Hex | Used for |
|---|---|---|
| `bg.base` | `#231F20` | Outermost background, behind panels |
| `bg.toolbar` | `#241F21` | Timeline toolbar strip, divider lines between areas |
| `bg.surface` | `#312A2C` | Panels, windows, menu bar, timeline, input fields |
| `bg.raised` | `#4B3639` | Section cards, inactive tabs, scrollbar track |
| `bg.raised.hover` | `#5B4649` | Hover on raised elements, scrollbar thumb |
| `line.grid` | `#444041` | Timeline gridlines, subtle separators |
| `accent` | `#FF2840` | Active tab, toggle on, selected track, primary button, active tool |
| `accent.dim` | `#8D4148` | Playhead line, accent at rest on dark backgrounds *(verify)* |
| `toggle.off` | `#A7757C` | Toggle track when off |
| `text.primary` | `#DFDFDF` | Headings, labels on accent, toggle knob, icons |
| `text.body` | `#D4D0D0` | Setting labels, normal text |
| `text.muted` | `#7D797A` | Placeholders ("Search elements…"), status bar, empty-state text |

Rules:
- **Accent means state.** Red marks only what is on, selected, active or the primary action. Never use it
  for decoration, warnings, or large fills beyond a single selected row.
- No gradients, no drop shadows, no pure black UI surfaces (the black around the game viewport is the
  viewport letterbox, not a UI color).
- Errors use `accent` text plus a clear message; there is no separate warning palette.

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

- One family: a geometric sans close to **Space Grotesk** *(verify the exact face; Space Grotesk is
  OFL-licensed, so it can be bundled)*. Loading a custom font into Flashback's ImGui context is untested;
  until it is, use ImGui's default font with the sizes and weights below.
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
button visible per area. **Secondary action**: plain `text.body` label, no fill (e.g. "Exit").

**Tool button (toolbar).** Icon only, transparent at rest; when active, `accent` filled rounded square
behind a `text.primary` icon. Tooltip on hover names the action.

**Text field.** `bg.surface` fill (one step lighter than `bg.toolbar`), `text.muted` placeholder ending in
"…", no border.

**Timeline.**
- Toolbar strip on `bg.toolbar`: transport and tool icons left, view controls right.
- Track list on the left: selected track is a full `accent` row with an eye toggle on the left and
  keyframe navigation (◁ ◇ ▷) on the right.
- Ruler with time labels in `text.muted`, gridlines in `line.grid`.
- Playhead: thin `accent.dim` line with an `accent` marker at the ruler.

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
- Obsidian's own windows (for example the FOV curve editor) use the same surfaces, cards and rows, so
  they read as part of one app.

## Writing

- Name things by what the user does or sees: "Override FOV", not "fovOverrideEnabled".
- Buttons say exactly what happens ("Add keyframe", "Reset curve"), and the result uses the same verb.
- Empty and error states tell the user what to do next, in one sentence.

## Don't

- Use red for anything that isn't on / selected / active / primary.
- Add outlines or borders around cards, tabs or fields.
- Use gradients, shadows, glow, or blur.
- Use all-caps labels, eyebrow labels, or `→` on buttons.
- Copy the reference product's name, logo, icons or other assets.

## Changing this guide

Update this file in its own small PR (`docs: ...`), and add new reference images to `design/reference/`.
