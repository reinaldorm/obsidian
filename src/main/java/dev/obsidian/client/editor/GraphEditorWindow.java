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
import imgui.moulberry90.flag.ImGuiCol;
import imgui.moulberry90.flag.ImGuiCond;
import imgui.moulberry90.flag.ImGuiStyleVar;
import imgui.moulberry90.flag.ImGuiWindowFlags;

import java.util.List;
import java.util.function.DoubleUnaryOperator;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * "Graph Editor" tab docked next to Flashback's Timeline: edits the timing curve of the selected keyframes' outgoing
 * segments (PR C of {@code docs/curves-plan.md}). Left: the curve with two draggable handles and a preview dot.
 * Right: presets, exact values, reset, and an overshoot warning for time-of-day and speed tracks.
 */
public final class GraphEditorWindow {

    public static final String TITLE = "Graph Editor###ObsidianGraphEditor";

    private static int timelineDockId;
    private static boolean focusRequested;
    private static boolean timelineFocusRequested;

    // Drag session (a handle or a number field); the whole session is one undo step.
    private static String dragSource;
    private static CubicBezierEase dragCurve;
    private static boolean dragMoved;
    private static CurveGraphView frozenView;

    private GraphEditorWindow() {
    }

    /** Remembers which dock node the Timeline lives in, so new tabs can join it. */
    public static void setTimelineDockId(int dockId) {
        timelineDockId = dockId;
    }

    /** Selects this tab on the next frame. */
    public static void requestFocus() {
        focusRequested = true;
    }

    /** Selects the Timeline tab on the next frame (dev tooling). */
    public static void requestTimelineFocus() {
        timelineFocusRequested = true;
    }

    public static void render() {
        if (timelineFocusRequested) {
            ImGui.setWindowFocus("###Timeline");
            timelineFocusRequested = false;
        }
        if (timelineDockId != 0) {
            ImGui.setNextWindowDockID(timelineDockId, ImGuiCond.FirstUseEver);
        }
        if (focusRequested) {
            ImGui.setNextWindowFocus();
            focusRequested = false;
        }
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0, 0);
        boolean visible = ImGui.begin(TITLE, ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoScrollWithMouse);
        ImGui.popStyleVar();
        if (visible) {
            handleShortcuts();
            drawEditor();
        } else if (dragSource != null) {
            endSession(); // tab hidden mid-drag: keep what was dragged
        }
        ImGui.end();
    }

    /** Ctrl+Z / Ctrl+Y (Cmd on macOS) while this tab is focused; Flashback only listens while the Timeline is drawn. */
    private static void handleShortcuts() {
        if (dragSource != null || !ImGui.isWindowFocused(imgui.moulberry90.flag.ImGuiFocusedFlags.RootAndChildWindows)
            || ReplayUI.getIO().getWantTextInput() || !ReplayUI.isCtrlOrCmdDown()) {
            return;
        }
        if (ImGui.isKeyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_Z, false)) {
            CurveEditing.undo();
        } else if (ImGui.isKeyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_Y, false)) {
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
        float minPanelW = Math.min(300 * s, windowW * 0.45f);
        float gx = windowX + pad;
        float gy = top + pad;
        float gh = windowH - pad * 2;
        // Keep the graph from getting much wider than tall, so curve shapes read correctly; the panel takes the rest.
        float gw = Math.min(windowW - minPanelW - pad * 3, gh * 2.2f);
        float panelW = Math.min(640 * s, windowW - gw - pad * 3);
        if (gw < 60 * s || gh < 60 * s) {
            return;
        }

        ImDrawList draw = ImGui.getWindowDrawList();
        draw.addRectFilled(gx, gy, gx + gw, gy + gh, abgr(Palette.BG_BASE), 6 * s);
        float panelX = gx + gw + pad;

        CurveEditing.Selection selection = CurveEditing.selection();
        if (selection.isEmpty()) {
            if (dragSource != null) {
                endSession();
            }
            String message = selection.selectedKeyframes() == 0
                ? "Select a keyframe in the Timeline to edit the curve to its next keyframe."
                : !selection.anyInterpolating()
                    ? "These keyframes don't blend between values, so they have no curve."
                    : "Select a keyframe that has another keyframe after it on its track.";
            centeredText(draw, message, gx + gw / 2f, gy + gh / 2f, Palette.TEXT_MUTED);
            emptyPanel(panelX, gy, panelW, gh);
            return;
        }

        List<CurveEditing.Target> targets = selection.targets();
        CurveEditing.Target primary = targets.get(0);
        CubicBezierEase custom = dragCurve != null ? dragCurve : primary.ease();
        CubicBezierEase starting = StartingCurve.fromSides(primary.startRightSide(), primary.endLeftSide());

        float inset = 14 * s;
        CurveGraphView view = CurveGraphView.fit(gx + inset, gy + inset, gw - inset * 2, gh - inset * 2, custom);
        if (frozenView != null) {
            view = view.including(frozenView);
        }

        draw.pushClipRect(gx, gy, gx + gw, gy + gh, true);
        drawGrid(draw, view, gx, gy, gw, gh, s);
        DoubleUnaryOperator shown;
        if (custom != null) {
            shown = custom::apply;
            drawCurve(draw, view, shown, Palette.ACCENT, 2.2f * s, false);
        } else {
            shown = flashbackCurve(primary);
            drawCurve(draw, view, shown, Palette.TEXT_MUTED, 1.6f * s, true);
        }
        drawPreview(draw, view, shown, s);
        draw.popClipRect();

        drawHandles(draw, view, custom != null ? custom : starting, custom == null, targets, s);
        if (custom == null) {
            String note = isSpline(primary.startRightSide()) || isSpline(primary.endLeftSide())
                ? "Flashback " + primary.presetName() + " (spline, shown approximately)"
                : "Flashback " + primary.presetName();
            draw.addText(gx + gw - ImGui.calcTextSize(note).x - 10 * s, gy + 8 * s, abgr(Palette.TEXT_MUTED), note);
        }

        panel(panelX, gy, panelW, gh, targets, custom);
    }

    // ------------------------------------------------------------------ graph

    private static void drawGrid(ImDrawList draw, CurveGraphView view, float gx, float gy, float gw, float gh, float s) {
        int minor = abgr(Palette.LINE_GRID);
        int strong = abgr(Palette.LINE_GRID_STRONG);
        for (int i = 0; i <= 4; i++) {
            double x = i / 4.0;
            float sx = view.screenX(x);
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
        double y = curve.applyAsDouble(t);
        float x = view.screenX(t);
        float sy = view.screenY(y);
        // Guide from the dot to the value axis, plus a dot on the axis: how far between the two keyframe values.
        float axisX = view.screenX(1) + 10 * s;
        draw.addLine(x, sy, axisX, sy, abgr(Palette.ACCENT, 0x60), Math.max(1, s));
        draw.addCircleFilled(axisX, sy, 3.5f * s, abgr(Palette.ACCENT_HOVER), 16);
        draw.addCircleFilled(x, sy, 4.5f * s, abgr(Palette.ACCENT_HOVER), 16);
    }

    private static void drawHandles(ImDrawList draw, CurveGraphView view, CubicBezierEase curve, boolean ghost,
                                    List<CurveEditing.Target> targets, float s) {
        float r = 6 * s;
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

        handle(draw, view, curve, 1, h1x, h1y, r, ghost, targets);
        handle(draw, view, curve, 2, h2x, h2y, r, ghost, targets);
    }

    private static void handle(ImDrawList draw, CurveGraphView view, CubicBezierEase curve, int index, float hx, float hy,
                               float r, boolean ghost, List<CurveEditing.Target> targets) {
        String id = "handle" + index;
        ImGui.setCursorScreenPos(hx - r * 1.6f, hy - r * 1.6f);
        ImGui.invisibleButton("##obsidianCurve" + id, r * 3.2f, r * 3.2f);
        boolean hovered = ImGui.isItemHovered();
        boolean active = ImGui.isItemActive();
        if (ImGui.isItemActivated()) {
            beginSession(id, curve, view, targets);
        }
        if (active && id.equals(dragSource) && ImGui.isMouseDragging(0, 1)) {
            updateSession(dragCurve.withHandle(index, view.curveX(ImGui.getMousePosX()), view.curveY(ImGui.getMousePosY())));
        }
        if (ImGui.isItemDeactivated() && id.equals(dragSource)) {
            endSession();
        }
        int fill = ghost && !hovered && !active ? Palette.TEXT_MUTED : Palette.TEXT_PRIMARY;
        draw.addCircleFilled(hx, hy, r, abgr(fill), 20);
        if (hovered || active) {
            draw.addCircle(hx, hy, r + 2.5f, abgr(Palette.ACCENT), 20, 2);
        }
    }

    // ------------------------------------------------------------------ panel

    private static void panel(float x, float y, float w, float h, List<CurveEditing.Target> targets, CubicBezierEase custom) {
        float s = ReplayUI.getUiScale();
        if (w >= 520 * s) {
            // Wide: details on the left, presets on the right, so everything fits without scrolling.
            float gap = 12 * s;
            float leftW = (w - gap) * 0.45f;
            ImGui.setCursorScreenPos(x, y);
            ImGui.beginChild("##obsidianCurveDetails", leftW, h, false);
            details(targets, custom);
            ImGui.endChild();
            ImGui.setCursorScreenPos(x + leftW + gap, y);
            ImGui.beginChild("##obsidianCurvePresets", w - leftW - gap, h, false);
            presets(targets, custom);
            ImGui.endChild();
            return;
        }
        ImGui.setCursorScreenPos(x, y);
        ImGui.beginChild("##obsidianCurvePanel", w, h, false);
        details(targets, custom, true);
        ImGui.endChild();
    }

    private static void details(List<CurveEditing.Target> targets, CubicBezierEase custom) {
        details(targets, custom, false);
    }

    /** Title, status, (optionally the presets,) exact values, reset and warning. */
    private static void details(List<CurveEditing.Target> targets, CubicBezierEase custom, boolean withPresets) {

        CurveEditing.Target primary = targets.get(0);
        ImGui.text("Segment curve");
        if (targets.size() == 1) {
            ImGui.textDisabled(primary.trackName() + ", tick " + primary.tick() + " to " + primary.nextTick());
        } else {
            ImGui.pushStyleColor(ImGuiCol.Text, abgr(Palette.TEXT_MUTED));
            ImGui.textWrapped(targets.size() + " segments selected, edits apply to all");
            ImGui.popStyleColor();
        }
        ImGui.spacing();
        if (custom != null) {
            EasePreset match = EasePreset.match(custom);
            ImGui.text("Curve: " + (match != null ? match.label() : "Custom"));
        } else {
            ImGui.textWrapped("Uses Flashback's " + primary.presetName() + ". Pick a preset or drag a handle to customize.");
        }
        ImGui.spacing();

        if (withPresets) {
            presets(targets, custom);
            ImGui.spacing();
        }
        numbers(targets, custom != null ? custom : StartingCurve.fromSides(primary.startRightSide(), primary.endLeftSide()));
        ImGui.spacing();

        boolean anyCustom = false;
        boolean sensitive = false;
        for (CurveEditing.Target target : targets) {
            anyCustom |= target.ease() != null;
            sensitive |= target.overshootSensitive();
        }
        if (anyCustom && ImGui.button("Use Flashback preset", ImGui.getContentRegionAvailX(), 0)) {
            CurveEditing.apply(targets, null, "Removed custom curve");
        }
        if (sensitive && custom != null && custom.overshoots()) {
            ImGui.spacing();
            ImGui.pushStyleColor(ImGuiCol.Text, abgr(Palette.TEXT_BODY));
            ImGui.textWrapped("⚠ This curve overshoots: time of day and speed will briefly pass the next keyframe's value.");
            ImGui.popStyleColor();
        }
    }

    private static void presets(List<CurveEditing.Target> targets, CubicBezierEase custom) {
        EasePreset active = custom == null ? null : EasePreset.match(custom);
        float avail = ImGui.getContentRegionAvailX();
        float spacing = ImGui.getStyle().getItemSpacingX();
        float labelW = ImGui.calcTextSize("Quint").x + spacing * 2;

        presetButton(EasePreset.LINEAR, "Linear", (avail - spacing) / 2f, active, targets);
        ImGui.sameLine();
        presetButton(EasePreset.EASE, "Ease", (avail - spacing) / 2f, active, targets);

        float buttonW = (avail - labelW - spacing * 2) / 3f;
        EasePreset[][] rows = {
            {EasePreset.SINE_IN, EasePreset.SINE_OUT, EasePreset.SINE_IN_OUT},
            {EasePreset.CUBIC_IN, EasePreset.CUBIC_OUT, EasePreset.CUBIC_IN_OUT},
            {EasePreset.QUINT_IN, EasePreset.QUINT_OUT, EasePreset.QUINT_IN_OUT},
            {EasePreset.EXPO_IN, EasePreset.EXPO_OUT, EasePreset.EXPO_IN_OUT},
            {EasePreset.BACK_IN, EasePreset.BACK_OUT, EasePreset.BACK_IN_OUT},
        };
        String[] names = {"Sine", "Cubic", "Quint", "Expo", "Back"};
        String[] labels = {"In", "Out", "In-out"};
        for (int r = 0; r < rows.length; r++) {
            ImGui.alignTextToFramePadding();
            ImGui.textDisabled(names[r]);
            ImGui.sameLine(labelW);
            for (int c = 0; c < 3; c++) {
                if (c > 0) {
                    ImGui.sameLine();
                }
                presetButton(rows[r][c], labels[c], buttonW, active, targets);
            }
        }
    }

    private static void presetButton(EasePreset preset, String label, float width, EasePreset active, List<CurveEditing.Target> targets) {
        boolean selected = preset == active;
        if (selected) {
            ImGui.pushStyleColor(ImGuiCol.Button, abgr(Palette.ACCENT));
            ImGui.pushStyleColor(ImGuiCol.ButtonHovered, abgr(Palette.ACCENT_HOVER));
        }
        if (ImGui.button(label + "##preset" + preset.name(), width, 0) && !selected) {
            CurveEditing.apply(targets, preset.curve(), "Set curve to " + preset.label());
        }
        if (selected) {
            ImGui.popStyleColor(2);
        }
    }

    private static void numbers(List<CurveEditing.Target> targets, CubicBezierEase curve) {
        float avail = ImGui.getContentRegionAvailX();
        float spacing = ImGui.getStyle().getItemSpacingX();
        float half = (avail - spacing) / 2f;
        double[] values = curve.toArray();
        String[] names = {"x1", "y1", "x2", "y2"};
        for (int i = 0; i < 4; i++) {
            if (i % 2 == 1) {
                ImGui.sameLine();
            }
            float[] value = {(float) values[i]};
            boolean isX = i % 2 == 0;
            ImGui.setNextItemWidth(half - ImGui.calcTextSize("y2").x - ImGui.getStyle().getItemInnerSpacingX() - 6 * ReplayUI.getUiScale());
            String id = "field" + i;
            boolean changed = ImGui.dragFloat(names[i] + "##obsidianCurve" + id, value, 0.005f,
                isX ? 0f : (float) -CubicBezierEase.MAX_ABS_Y, isX ? 1f : (float) CubicBezierEase.MAX_ABS_Y, "%.2f");
            if (ImGui.isItemActivated()) {
                beginSession(id, curve, null, targets);
            }
            if (changed && id.equals(dragSource)) {
                double[] next = dragCurve.toArray();
                next[i] = value[0];
                int handle = i < 2 ? 1 : 2;
                updateSession(dragCurve.withHandle(handle, next[handle == 1 ? 0 : 2], next[handle == 1 ? 1 : 3]));
            }
            if (ImGui.isItemDeactivated() && id.equals(dragSource)) {
                endSession();
            }
        }
    }

    private static void emptyPanel(float x, float y, float w, float h) {
        ImGui.setCursorScreenPos(x, y);
        ImGui.beginChild("##obsidianCurvePanel", w, h, false);
        ImGui.text("Segment curve");
        ImGui.spacing();
        ImGui.textWrapped("Shapes how the motion speeds up and slows down between a keyframe and the next one.");
        ImGui.spacing();
        ImGui.pushStyleColor(ImGuiCol.Text, abgr(Palette.TEXT_MUTED));
        ImGui.textWrapped("Tip: right-click a keyframe and choose Edit curve.");
        ImGui.popStyleColor();
        ImGui.endChild();
    }

    // ------------------------------------------------------------------ drag sessions

    private static void beginSession(String source, CubicBezierEase start, CurveGraphView view, List<CurveEditing.Target> targets) {
        dragSource = source;
        dragCurve = start;
        dragMoved = false;
        frozenView = view;
        CurveEditing.beginDrag(targets);
    }

    private static void updateSession(CubicBezierEase curve) {
        if (curve.equals(dragCurve)) {
            return;
        }
        dragCurve = curve;
        dragMoved = true;
        CurveEditing.dragTo(curve);
    }

    private static void endSession() {
        CurveEditing.endDrag(dragCurve, dragMoved, "Changed curve");
        dragSource = null;
        dragCurve = null;
        dragMoved = false;
        frozenView = null;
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
