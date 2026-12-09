package dev.obsidian.client.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.keyframe.interpolation.SidedInterpolationType;
import dev.obsidian.client.curve.CurveEditing;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.curve.CurveGraphView;
import dev.obsidian.curve.EasePreset;
import dev.obsidian.curve.StartingCurve;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiCond;
import imgui.moulberry90.flag.ImGuiFocusedFlags;
import imgui.moulberry90.flag.ImGuiMouseCursor;
import imgui.moulberry90.flag.ImGuiStyleVar;
import imgui.moulberry90.flag.ImGuiWindowFlags;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.function.DoubleUnaryOperator;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * "Curve Editor" window: edits the timing curve of the selected keyframes' outgoing segments (PR C of
 * {@code docs/curves-plan.md}), like a curve-library panel. Floats by default and can be docked anywhere. Left: the
 * curve with two draggable handles (Shift = fine) and a slim strip with the values and a reset; right of a draggable
 * divider: preset curve tiles. Opened from the keyframe popup's "Edit curve".
 */
public final class CurveEditorWindow {

    public static final String TITLE = "Curve Editor###ObsidianCurveEditor";

    /** Material Icons Round "replay" glyph (added to Flashback's icon font by Obsidian). */
    public static final String ICON_RESET = "";

    /** Presets shown as tiles: linear plus the "in" and "out" variants (in-out comes later, done differently). */
    private static final EasePreset[] TILE_PRESETS = {
        EasePreset.LINEAR,
        EasePreset.SINE_IN, EasePreset.SINE_OUT,
        EasePreset.CUBIC_IN, EasePreset.CUBIC_OUT,
        EasePreset.QUINT_IN, EasePreset.QUINT_OUT,
        EasePreset.EXPO_IN, EasePreset.EXPO_OUT,
        EasePreset.BACK_IN, EasePreset.BACK_OUT,
    };

    private static boolean focusRequested;
    private static final imgui.moulberry90.type.ImBoolean OPEN = new imgui.moulberry90.type.ImBoolean(false);

    /** Fraction of the editor width taken by the graph (the rest holds the presets); dragged with the divider. */
    private static float split = 0.6f;

    // Handle drag session; the whole drag is one undo step, on a view that stays frozen for the drag.
    private static int dragHandle;
    private static CubicBezierEase dragCurve;
    private static double dragStartX;
    private static double dragStartY;
    private static float dragMouseX;
    private static float dragMouseY;
    private static boolean dragMoved;
    private static CurveGraphView frozenView;

    // The graph's vertical range only grows while the same segments are edited, so it never jumps after a drag;
    // it resets when the selection changes or a preset/reset is applied.
    private static CurveGraphView stickyView;
    private static String stickyKey;

    private CurveEditorWindow() {
    }

    /** Opens (if closed) and focuses the window on the next frame. */
    public static void requestFocus() {
        OPEN.set(true);
        focusRequested = true;
    }

    public static void render() {
        if (!OPEN.get()) {
            if (dragHandle != 0) {
                endDrag();
            }
            return;
        }
        // First use: float above the timeline at a comfortable size; afterwards ImGui remembers where it was put.
        float s = ReplayUI.getUiScale();
        ImGui.setNextWindowSize(820 * s, 300 * s, ImGuiCond.FirstUseEver);
        ImGui.setNextWindowPos(ImGui.getMainViewport().getWorkPosX() + 200 * s,
            ImGui.getMainViewport().getWorkPosY() + ImGui.getMainViewport().getWorkSizeY() * 0.35f, ImGuiCond.FirstUseEver);
        if (focusRequested) {
            ImGui.setNextWindowFocus();
            focusRequested = false;
        }
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0, 0);
        boolean visible = ImGui.begin(TITLE, OPEN, ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoScrollWithMouse);
        ImGui.popStyleVar();
        if (visible) {
            handleShortcuts();
            drawEditor();
        } else if (dragHandle != 0) {
            endDrag(); // collapsed or hidden mid-drag: keep what was dragged
        }
        ImGui.end();
    }

    /** Ctrl+Z / Ctrl+Y (Cmd on macOS) while this tab is focused; Flashback only listens while the Timeline is drawn. */
    private static void handleShortcuts() {
        if (dragHandle != 0 || !ImGui.isWindowFocused(ImGuiFocusedFlags.RootAndChildWindows)
            || ReplayUI.getIO().getWantTextInput() || !ReplayUI.isCtrlOrCmdDown()) {
            return;
        }
        if (ImGui.isKeyPressed(GLFW.GLFW_KEY_Z, false)) {
            CurveEditing.undo();
        } else if (ImGui.isKeyPressed(GLFW.GLFW_KEY_Y, false)) {
            CurveEditing.redo();
        }
    }

    // ------------------------------------------------------------------ layout

    private static void drawEditor() {
        float s = ReplayUI.getUiScale();
        float pad = 10 * s;
        float top = ImGui.getCursorScreenPosY();
        float windowX = ImGui.getWindowPosX();
        float windowW = ImGui.getWindowWidth();
        float windowH = ImGui.getWindowPosY() + ImGui.getWindowHeight() - top;
        float innerW = windowW - pad * 2;
        float innerH = windowH - pad * 2;
        if (innerW < 120 * s || innerH < 80 * s) {
            return;
        }

        float dividerW = 8 * s;
        float gx = windowX + pad;
        float gy = top + pad;
        float gw = innerW * split - dividerW / 2f;
        float stripH = ImGui.getFrameHeight();
        float gh = innerH - stripH - 6 * s;
        float presetsX = gx + gw + dividerW;
        float presetsW = windowX + windowW - pad - presetsX;

        ImDrawList draw = ImGui.getWindowDrawList();
        draw.addRectFilled(gx, gy, gx + gw, gy + gh, abgr(Palette.BG_BASE), 6 * s);
        divider(draw, gx + gw, gy, dividerW, innerH, windowX + pad, innerW, s);

        CurveEditing.Selection selection = CurveEditing.selection();
        if (selection.isEmpty()) {
            if (dragHandle != 0) {
                endDrag();
            }
            String message = selection.selectedKeyframes() == 0
                ? "Select a keyframe in the Timeline to edit the curve to its next keyframe."
                : !selection.anyInterpolating()
                    ? "These keyframes don't blend between values, so they have no curve."
                    : "Select a keyframe that has another keyframe after it on its track.";
            centeredText(draw, message, gx + gw / 2f, gy + gh / 2f, Palette.TEXT_MUTED);
            presetTiles(presetsX, gy, presetsW, innerH, List.of(), null);
            return;
        }

        List<CurveEditing.Target> targets = selection.targets();
        CurveEditing.Target primary = targets.get(0);
        CubicBezierEase custom = dragCurve != null ? dragCurve : primary.ease();
        CubicBezierEase starting = StartingCurve.fromSides(primary.startRightSide(), primary.endLeftSide());

        float inset = 14 * s;
        String key = primary.trackIndex() + ":" + primary.tick() + ":" + targets.size();
        CurveGraphView fitted = CurveGraphView.fitWithHeadroom(gx + inset, gy + inset, gw - inset * 2, gh - inset * 2, custom);
        if (!key.equals(stickyKey) || stickyView == null) {
            stickyKey = key;
            stickyView = fitted;
        } else {
            // Same segments: keep the larger range, but follow the current rectangle (resizes, divider).
            stickyView = fitted.including(stickyView);
        }
        CurveGraphView view = frozenView != null ? frozenView : stickyView;

        draw.pushClipRect(gx, gy, gx + gw, gy + gh, true);
        drawGrid(draw, view, gx, gy, gw, gh, s);
        DoubleUnaryOperator shown;
        if (custom != null) {
            shown = custom::apply;
            drawCurve(draw, view, shown, Palette.ACCENT, 2.2f * s, false);
        } else {
            shown = flashbackCurve(primary);
            drawCurve(draw, view, shown, Palette.TEXT_MUTED, 1.6f * s, true);
            String note = isSpline(primary.startRightSide()) || isSpline(primary.endLeftSide())
                ? "Flashback " + primary.presetName() + " (approximate)"
                : "Flashback " + primary.presetName();
            draw.addText(gx + gw - ImGui.calcTextSize(note).x - 10 * s, gy + 8 * s, abgr(Palette.TEXT_MUTED), note);
        }
        drawPreview(draw, view, shown, s);
        if (selection.anySeparate()) {
            String note = "Separate values: applies to values keyed here without their own curve";
            draw.addText(gx + 10 * s, gy + gh - ImGui.getFontSize() - 8 * s, abgr(Palette.TEXT_MUTED), note);
        }
        draw.popClipRect();
        drawHandles(draw, view, custom != null ? custom : starting, custom == null, targets, s);

        strip(gx, gy + gh + 6 * s, gw, stripH, targets, custom, s);
        presetTiles(presetsX, gy, presetsW, innerH, targets, custom);
    }

    /** Draggable divider between the graph and the presets. */
    private static void divider(ImDrawList draw, float x, float y, float w, float h, float areaX, float areaW, float s) {
        ImGui.setCursorScreenPos(x, y);
        ImGui.invisibleButton("##obsidianCurveDivider", w, h);
        boolean hot = ImGui.isItemHovered() || ImGui.isItemActive();
        if (hot) {
            ImGui.setMouseCursor(ImGuiMouseCursor.ResizeEW);
        }
        if (ImGui.isItemActive()) {
            split = CurveGraphView.clampSplit((ImGui.getMousePosX() - areaX) / areaW);
        }
        float cx = x + w / 2f;
        draw.addRectFilled(cx - 1 * s, y + h * 0.35f, cx + 1 * s, y + h * 0.65f,
            abgr(hot ? Palette.ACCENT : Palette.LINE_GRID_STRONG), s);
    }

    // ------------------------------------------------------------------ graph

    private static void drawGrid(ImDrawList draw, CurveGraphView view, float gx, float gy, float gw, float gh, float s) {
        int minor = abgr(Palette.LINE_GRID);
        int strong = abgr(Palette.LINE_GRID_STRONG);
        for (int i = 0; i <= 4; i++) {
            float sx = view.screenX(i / 4.0);
            draw.addLine(sx, gy, sx, gy + gh, i == 0 || i == 4 ? strong : minor);
        }
        double start = Math.ceil(view.minY() * 4) / 4;
        for (double y = start; y <= view.maxY(); y += 0.25) {
            boolean edge = Math.abs(y) < 1e-9 || Math.abs(y - 1) < 1e-9;
            float sy = view.screenY(y);
            draw.addLine(gx, sy, gx + gw, sy, edge ? strong : minor);
        }
        draw.addText(view.screenX(0) + 4 * s, view.screenY(0) - ImGui.getFontSize() - 2 * s, abgr(Palette.TEXT_MUTED), "0%");
        draw.addText(view.screenX(0) + 4 * s, view.screenY(1) + 2 * s, abgr(Palette.TEXT_MUTED), "100%");
    }

    private static void drawCurve(ImDrawList draw, CurveGraphView view, DoubleUnaryOperator curve, int color,
                                  float thickness, boolean dashed) {
        int steps = 96;
        float px = view.screenX(0);
        float py = view.screenY(curve.applyAsDouble(0));
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            float x = view.screenX(t);
            float y = view.screenY(curve.applyAsDouble(t));
            if (!dashed || (i / 3) % 2 == 0) {
                draw.addLine(px, py, x, y, abgr(color), thickness);
            }
            px = x;
            py = y;
        }
    }

    private static void drawPreview(ImDrawList draw, CurveGraphView view, DoubleUnaryOperator curve, float s) {
        double cycle = ImGui.getTime() % 2.2;
        double t = Math.min(1, cycle / 1.6); // move for 1.6 s, rest at the end for 0.6 s
        float x = view.screenX(t);
        float y = view.screenY(curve.applyAsDouble(t));
        float axisX = view.screenX(1) + 10 * s;
        draw.addLine(x, y, axisX, y, abgr(Palette.ACCENT, 0x60), Math.max(1, s));
        draw.addCircleFilled(axisX, y, 3.5f * s, abgr(Palette.ACCENT_HOVER), 16);
        draw.addCircleFilled(x, y, 4.5f * s, abgr(Palette.ACCENT_HOVER), 16);
    }

    private static void drawHandles(ImDrawList draw, CurveGraphView view, CubicBezierEase curve, boolean ghost,
                                    List<CurveEditing.Target> targets, float s) {
        int lineColor = abgr(Palette.TEXT_MUTED, ghost ? 0x70 : 0xFF);
        float ax0 = view.screenX(0);
        float ay0 = view.screenY(0);
        float ax1 = view.screenX(1);
        float ay1 = view.screenY(1);
        float h1x = view.screenX(curve.x1());
        float h1y = view.screenY(curve.y1());
        float h2x = view.screenX(curve.x2());
        float h2y = view.screenY(curve.y2());
        draw.addLine(ax0, ay0, h1x, h1y, lineColor, Math.max(1, s));
        draw.addLine(ax1, ay1, h2x, h2y, lineColor, Math.max(1, s));
        draw.addCircleFilled(ax0, ay0, 3.5f * s, abgr(Palette.TEXT_BODY), 16);
        draw.addCircleFilled(ax1, ay1, 3.5f * s, abgr(Palette.TEXT_BODY), 16);
        handle(draw, view, curve, 1, h1x, h1y, 6 * s, ghost, targets);
        handle(draw, view, curve, 2, h2x, h2y, 6 * s, ghost, targets);
    }

    private static void handle(ImDrawList draw, CurveGraphView view, CubicBezierEase curve, int index, float hx, float hy,
                               float r, boolean ghost, List<CurveEditing.Target> targets) {
        ImGui.setCursorScreenPos(hx - r * 1.6f, hy - r * 1.6f);
        ImGui.invisibleButton("##obsidianCurveHandle" + index, r * 3.2f, r * 3.2f);
        boolean hovered = ImGui.isItemHovered();
        boolean active = ImGui.isItemActive();
        if (ImGui.isItemActivated()) {
            dragHandle = index;
            dragCurve = curve;
            dragStartX = index == 1 ? curve.x1() : curve.x2();
            dragStartY = index == 1 ? curve.y1() : curve.y2();
            dragMouseX = ImGui.getMousePosX();
            dragMouseY = ImGui.getMousePosY();
            dragMoved = false;
            frozenView = view; // the scale must not change under the cursor while dragging
            CurveEditing.beginDrag(targets);
        }
        if (active && dragHandle == index && ImGui.isMouseDragging(0, 1)) {
            boolean fine = ImGui.isKeyDown(GLFW.GLFW_KEY_LEFT_SHIFT) || ImGui.isKeyDown(GLFW.GLFW_KEY_RIGHT_SHIFT);
            if (fine != dragFine) {
                // Re-anchor when Shift changes so the handle doesn't jump.
                dragStartX = index == 1 ? dragCurve.x1() : dragCurve.x2();
                dragStartY = index == 1 ? dragCurve.y1() : dragCurve.y2();
                dragMouseX = ImGui.getMousePosX();
                dragMouseY = ImGui.getMousePosY();
                dragFine = fine;
            }
            double[] p = frozenView.dragged(dragStartX, dragStartY, ImGui.getMousePosX() - dragMouseX,
                ImGui.getMousePosY() - dragMouseY, fine ? 0.25 : 1);
            CubicBezierEase next = dragCurve.withHandle(index, p[0], p[1]);
            if (!next.equals(dragCurve)) {
                dragCurve = next;
                dragMoved = true;
                CurveEditing.dragTo(next);
            }
        }
        if (ImGui.isItemDeactivated() && dragHandle == index) {
            endDrag();
        }
        if (hovered && dragHandle == 0) {
            ImGui.setTooltip("Drag to shape the curve. Hold Shift for fine control.");
        }
        int fill = ghost && !hovered && !active ? Palette.TEXT_MUTED : Palette.TEXT_PRIMARY;
        draw.addCircleFilled(hx, hy, r, abgr(fill), 20);
        if (hovered || active) {
            draw.addCircle(hx, hy, r + 2.5f, abgr(Palette.ACCENT), 20, 2);
        }
    }

    private static boolean dragFine;

    private static void endDrag() {
        CurveEditing.endDrag(dragCurve, dragMoved, "Changed curve");
        dragHandle = 0;
        dragCurve = null;
        dragMoved = false;
        dragFine = false;
        frozenView = null;
    }

    // ------------------------------------------------------------------ strip under the graph

    /** Values (read-only), selection count, overshoot warning and reset, in one line. */
    private static void strip(float x, float y, float w, float h, List<CurveEditing.Target> targets, CubicBezierEase custom, float s) {
        ImDrawList draw = ImGui.getWindowDrawList();
        CubicBezierEase shown = custom != null ? custom : null;
        float textY = y + (h - ImGui.getFontSize()) / 2f;
        String values = shown == null ? "Flashback preset"
            : String.format(Locale.ROOT, "%.2f, %.2f, %.2f, %.2f", shown.x1(), shown.y1(), shown.x2(), shown.y2());
        draw.addText(x + 4 * s, textY, abgr(shown == null ? Palette.TEXT_MUTED : Palette.TEXT_BODY), values);

        float right = x + w;
        boolean anyCustom = false;
        boolean sensitive = false;
        for (CurveEditing.Target target : targets) {
            anyCustom |= target.ease() != null;
            sensitive |= target.overshootSensitive();
        }
        if (anyCustom) {
            right -= h;
            ImGui.setCursorScreenPos(right, y);
            if (ImGui.button(ICON_RESET + "##obsidianCurveReset", h, h)) {
                CurveEditing.apply(targets, null, "Removed custom curve");
                stickyView = null;
            }
            if (ImGui.isItemHovered()) {
                ImGui.setTooltip("Use the Flashback preset again");
            }
        }
        if (sensitive && custom != null && custom.overshoots()) {
            String warning = "⚠";
            right -= ImGui.calcTextSize(warning).x + 10 * s;
            draw.addText(right, textY, abgr(Palette.TEXT_BODY), warning);
            if (ImGui.isMouseHoveringRect(right - 4 * s, y, right + 16 * s, y + h)) {
                ImGui.setTooltip("This curve overshoots: time of day and speed will briefly pass the next keyframe's value.");
            }
        }
        if (targets.size() > 1) {
            String count = targets.size() + " segments";
            right -= ImGui.calcTextSize(count).x + 10 * s;
            draw.addText(right, textY, abgr(Palette.TEXT_MUTED), count);
        }
    }

    // ------------------------------------------------------------------ preset tiles

    /** Presets as tiles that draw their actual curve, like a curve library. */
    private static void presetTiles(float x, float y, float w, float h, List<CurveEditing.Target> targets, CubicBezierEase custom) {
        float s = ReplayUI.getUiScale();
        ImGui.setCursorScreenPos(x, y);
        ImGui.beginChild("##obsidianCurvePresets", w, h, false);
        EasePreset active = custom == null ? null : EasePreset.match(custom);
        float spacing = 8 * s;
        float labelH = ImGui.getFontSize() + 4 * s;
        float minTile = 64 * s;
        float avail = ImGui.getContentRegionAvailX();
        int columns = Math.max(1, (int) ((avail + spacing) / (minTile + spacing)));
        float tile = (avail - spacing * (columns - 1)) / columns;
        boolean enabled = !targets.isEmpty();

        ImDrawList draw = ImGui.getWindowDrawList();
        float startX = ImGui.getCursorScreenPosX();
        float rowY = ImGui.getCursorScreenPosY();
        for (int i = 0; i < TILE_PRESETS.length; i++) {
            int col = i % columns;
            if (i > 0 && col == 0) {
                rowY += tile + labelH + spacing;
            }
            float tx = startX + col * (tile + spacing);
            EasePreset preset = TILE_PRESETS[i];
            ImGui.setCursorScreenPos(tx, rowY);
            boolean clicked = ImGui.invisibleButton("##obsidianPreset" + preset.name(), tile, tile + labelH);
            boolean hovered = ImGui.isItemHovered() && enabled;
            boolean selected = preset == active;
            int bg = selected ? Palette.ACCENT_DIM : hovered ? Palette.CONTROL_HOVER : Palette.CONTROL;
            draw.addRectFilled(tx, rowY, tx + tile, rowY + tile, abgr(bg, enabled ? 0xFF : 0x80), 5 * s);
            float m = tile * 0.16f;
            CurveGraphView view = CurveGraphView.fit(tx + m, rowY + m, tile - m * 2, tile - m * 2, preset.curve());
            drawCurve(draw, view, preset.curve()::apply, selected || hovered ? Palette.TEXT_PRIMARY : Palette.TEXT_BODY,
                Math.max(1.5f, 1.8f * s), false);
            String label = preset.label();
            float lw = ImGui.calcTextSize(label).x;
            draw.addText(tx + (tile - lw) / 2f, rowY + tile + 2 * s, abgr(selected ? Palette.TEXT_PRIMARY : Palette.TEXT_MUTED), label);
            if (clicked && enabled && !selected) {
                CurveEditing.apply(targets, preset.curve(), "Set curve to " + preset.label());
                stickyView = null;
            }
        }
        // Reserve the grid's height so the child can scroll on a short timeline.
        ImGui.setCursorScreenPos(startX, rowY + tile + labelH);
        ImGui.dummy(0, 0);
        ImGui.endChild();
    }

    // ------------------------------------------------------------------ helpers

    /** What Flashback currently does on the segment (its timing presets; splines are approximated). */
    private static DoubleUnaryOperator flashbackCurve(CurveEditing.Target target) {
        try {
            SidedInterpolationType left = SidedInterpolationType.valueOf(target.startRightSide());
            SidedInterpolationType right = SidedInterpolationType.valueOf(target.endLeftSide());
            if (left == SidedInterpolationType.HOLD) {
                return t -> t >= 1 ? 1 : 0;
            }
            return t -> SidedInterpolationType.interpolate(left, right, (float) t);
        } catch (RuntimeException e) {
            return t -> t;
        }
    }

    private static boolean isSpline(String side) {
        return "SMOOTH".equals(side) || "HERMITE".equals(side);
    }

    private static void centeredText(ImDrawList draw, String text, float cx, float cy, int color) {
        float w = ImGui.calcTextSize(text).x;
        draw.addText(cx - w / 2f, cy - ImGui.getFontSize() / 2f, abgr(color), text);
    }
}
