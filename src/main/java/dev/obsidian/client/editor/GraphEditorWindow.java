package dev.obsidian.client.editor;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import dev.obsidian.client.curve.CurveEditing;
import dev.obsidian.client.graph.ValueChannels;
import dev.obsidian.client.graph.ValueGraphData;
import dev.obsidian.graph.GridSteps;
import dev.obsidian.graph.ValueGraphView;
import dev.obsidian.graph.ValueRange;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiCond;
import imgui.moulberry90.flag.ImGuiFocusedFlags;
import imgui.moulberry90.flag.ImGuiStyleVar;
import imgui.moulberry90.flag.ImGuiWindowFlags;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * "Graph Editor" tab next to the Timeline (PR D of {@code docs/curves-plan.md}): an After Effects-style value graph.
 * It plots the actual values over time (camera X/Y/Z/yaw/pitch/roll, FOV, time of day, speed, ...) of every track
 * with a selected keyframe, sampled exactly as playback evaluates them, on the Timeline's zoom range with its
 * playhead. Left: the channel list (click to show or hide, Ctrl-click to show only one, values at the playhead).
 * The wheel zooms time like the Timeline (Shift pans); the ruler scrubs the playhead. Read-only in this version.
 */
public final class GraphEditorWindow {

    public static final String TITLE = "Graph Editor###ObsidianGraphEditor";

    private static final Set<String> HIDDEN = new HashSet<>();
    private static boolean normalize = true;

    private static boolean focusRequested;
    private static boolean scrubbing;
    private static int scrubTick;

    private GraphEditorWindow() {
    }

    /** Selects this tab on the next frame. */
    public static void requestFocus() {
        focusRequested = true;
    }

    public static void render() {
        if (TimelineDock.dockId() != 0) {
            ImGui.setNextWindowDockID(TimelineDock.dockId(), ImGuiCond.FirstUseEver);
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
            draw();
        } else {
            endScrub();
        }
        ImGui.end();
    }

    /** Ctrl+Z / Ctrl+Y while this tab is focused; Flashback only listens while the Timeline is drawn. */
    private static void handleShortcuts() {
        if (!ImGui.isWindowFocused(ImGuiFocusedFlags.RootAndChildWindows) || ReplayUI.getIO().getWantTextInput()
            || !ReplayUI.isCtrlOrCmdDown()) {
            return;
        }
        if (ImGui.isKeyPressed(GLFW.GLFW_KEY_Z, false)) {
            CurveEditing.undo();
        } else if (ImGui.isKeyPressed(GLFW.GLFW_KEY_Y, false)) {
            CurveEditing.redo();
        }
    }

    // ------------------------------------------------------------------ layout

    private static void draw() {
        ReplayServer server = Flashback.getReplayServer();
        EditorState state = EditorStateManager.getCurrent();
        if (server == null || state == null) {
            return;
        }
        float s = ReplayUI.getUiScale();
        float pad = 8 * s;
        float top = ImGui.getCursorScreenPosY();
        float windowX = ImGui.getWindowPosX();
        float windowW = ImGui.getWindowWidth();
        float innerH = ImGui.getWindowPosY() + ImGui.getWindowHeight() - top - pad * 2;
        float listW = Math.min(200 * s, windowW * 0.35f);
        if (innerH < 60 * s || windowW < 200 * s) {
            return;
        }

        float gx = windowX + listW + pad;
        float gy = top + pad;
        float gw = windowX + windowW - pad - gx;
        float gh = innerH;
        ImDrawList draw = ImGui.getWindowDrawList();
        draw.addRectFilled(gx, gy, gx + gw, gy + gh, abgr(Palette.BG_BASE), 6 * s);

        int totalTicks = Math.max(1, server.getTotalReplayTicks());
        double minTick = state.zoomMin * totalTicks;
        double maxTick = state.zoomMax * totalTicks;
        int playhead = scrubbing ? scrubTick : server.jumpToTick() >= 0 ? server.jumpToTick() : server.getReplayTick();

        int[] tracks = ValueGraphData.selectedTracks();
        int samples = (int) Math.max(24, Math.min(400, gw / (3 * s)));
        List<ValueGraphData.TrackGraph> graphs = ValueGraphData.build(state, tracks, minTick, maxTick, samples, playhead);

        channelList(windowX + pad, gy, listW - pad, gh, graphs, s);

        float rulerH = ImGui.getFrameHeight();
        float plotY = gy + rulerH;
        float plotH = gh - rulerH;
        float inset = 10 * s;
        ValueGraphView view = viewFor(graphs, gx, plotY + inset, gw, plotH - inset * 2, minTick, maxTick);

        draw.pushClipRect(gx, gy, gx + gw, gy + gh, true);
        drawTimeGrid(draw, view, gx, gy, gw, gh, rulerH, s);
        drawValueGrid(draw, view, gx, plotY, gw, plotH, s);
        drawCurves(draw, view, graphs, gx, gx + gw, s);
        drawPlayhead(draw, view, playhead, gy, gh, rulerH, s);
        if (graphs.isEmpty()) {
            centeredText(draw, "Select keyframes in the Timeline to see their values over time.",
                gx + gw / 2f, plotY + plotH / 2f);
        } else if (!anyVisibleChannel(graphs)) {
            centeredText(draw, hasAnyValues(graphs) ? "Show a channel on the left to see its curve."
                : "These tracks have no values to graph.", gx + gw / 2f, plotY + plotH / 2f);
        }
        draw.popClipRect();

        ruler(view, gx, gy, gw, rulerH, totalTicks, server);
        plotInput(state, view, gx, plotY, gw, plotH, totalTicks);
        hoverPoint(view, graphs, s);
    }

    // ------------------------------------------------------------------ channel list

    private static void channelList(float x, float y, float w, float h, List<ValueGraphData.TrackGraph> graphs, float s) {
        ImGui.setCursorScreenPos(x, y);
        ImGui.beginChild("##obsidianGraphChannels", w, h, false);
        if (ObsidianWidgets.toggle("Normalize##obsidianGraphNormalize", normalize)) {
            normalize = !normalize;
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Scale every channel to the same height, so values with different units can be compared.");
        }
        ImDrawList draw = ImGui.getWindowDrawList();
        float rowH = ImGui.getFrameHeight();
        int colorIndex = 0;
        for (ValueGraphData.TrackGraph graph : graphs) {
            ImGui.dummy(0, 4 * s);
            float hx = ImGui.getCursorScreenPosX();
            float hy = ImGui.getCursorScreenPosY();
            draw.addText(hx, hy + (rowH - ImGui.getFontSize()) / 2f, abgr(Palette.TEXT_PRIMARY), graph.name());
            ImGui.dummy(0, rowH);
            if (!graph.hasValues()) {
                float ty = ImGui.getCursorScreenPosY();
                draw.addText(hx + 10 * s, ty, abgr(Palette.TEXT_MUTED), "No values to graph");
                ImGui.dummy(0, ImGui.getFontSize() + 2 * s);
                continue;
            }
            for (int c = 0; c < graph.channels().size(); c++) {
                channelRow(draw, graph, c, Palette.graphChannel(colorIndex++), rowH, s);
            }
        }
        ImGui.endChild();
    }

    private static void channelRow(ImDrawList draw, ValueGraphData.TrackGraph graph, int c, int color, float rowH, float s) {
        ValueChannels.Channel channel = graph.channels().get(c);
        String key = key(graph, channel);
        boolean shown = !HIDDEN.contains(key);
        float x = ImGui.getCursorScreenPosX();
        float y = ImGui.getCursorScreenPosY();
        float w = Math.max(1, ImGui.getContentRegionAvailX());
        boolean clicked = ImGui.invisibleButton("##obsidianGraphChannel" + key, w, rowH);
        boolean hovered = ImGui.isItemHovered();
        if (hovered) {
            draw.addRectFilled(x, y, x + w, y + rowH, abgr(Palette.BG_RAISED), 4 * s);
            ImGui.setTooltip("Click to show or hide. Ctrl-click to show only this channel.");
        }
        float cy = y + rowH / 2f;
        float sx = x + 14 * s;
        if (shown) {
            draw.addCircleFilled(sx, cy, 4 * s, abgr(color), 16);
        } else {
            draw.addCircle(sx, cy, 4 * s, abgr(color, 0x90), 16, Math.max(1, 1.2f * s));
        }
        float textY = y + (rowH - ImGui.getFontSize()) / 2f;
        draw.addText(sx + 10 * s, textY, abgr(shown ? Palette.TEXT_BODY : Palette.TEXT_MUTED), channel.name());
        String value = format(graph.valuesAtTick()[c], channel);
        float vw = ImGui.calcTextSize(value).x;
        draw.addText(x + w - vw - 6 * s, textY, abgr(Palette.TEXT_MUTED), value);
        if (clicked) {
            if (ReplayUI.isCtrlOrCmdDown()) {
                solo(graph, key);
            } else if (shown) {
                HIDDEN.add(key);
            } else {
                HIDDEN.remove(key);
            }
        }
    }

    /** Shows only {@code key} among the listed channels (or, if it already is the only one, shows them all). */
    private static void solo(ValueGraphData.TrackGraph clicked, String key) {
        List<ValueGraphData.TrackGraph> graphs = lastGraphs;
        boolean alreadySolo = !HIDDEN.contains(key);
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (ValueChannels.Channel channel : graph.channels()) {
                String other = key(graph, channel);
                if (!other.equals(key) && !HIDDEN.contains(other)) {
                    alreadySolo = false;
                }
            }
        }
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (ValueChannels.Channel channel : graph.channels()) {
                String other = key(graph, channel);
                if (alreadySolo || other.equals(key)) {
                    HIDDEN.remove(other);
                } else {
                    HIDDEN.add(other);
                }
            }
        }
    }

    private static List<ValueGraphData.TrackGraph> lastGraphs = List.of();

    // ------------------------------------------------------------------ graph

    /** Value axis: 0-1 when normalized, else the visible channels' combined range. */
    private static ValueGraphView viewFor(List<ValueGraphData.TrackGraph> graphs, float x, float y, float w, float h,
                                          double minTick, double maxTick) {
        lastGraphs = graphs;
        if (normalize) {
            return new ValueGraphView(x, y, w, h, minTick, maxTick, 0, 1);
        }
        ValueRange range = ValueRange.EMPTY;
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (int c = 0; c < graph.channels().size(); c++) {
                if (!HIDDEN.contains(key(graph, graph.channels().get(c)))) {
                    range = range.union(graph.ranges()[c]);
                }
            }
        }
        return range.isEmpty()
            ? new ValueGraphView(x, y, w, h, minTick, maxTick, 0, 1)
            : ValueGraphView.fit(x, y, w, h, minTick, maxTick, range.min(), range.max());
    }

    private static void drawTimeGrid(ImDrawList draw, ValueGraphView view, float gx, float gy, float gw, float gh,
                                     float rulerH, float s) {
        draw.addRectFilled(gx, gy, gx + gw, gy + rulerH, abgr(Palette.BG_TOOLBAR), 6 * s);
        draw.addLine(gx, gy + rulerH, gx + gw, gy + rulerH, abgr(Palette.LINE_GRID_STRONG));
        int step = GridSteps.ticks(view.maxTick() - view.minTick(), Math.max(2, (int) (gw / (90 * s))));
        int first = (int) Math.ceil(view.minTick() / step) * step;
        for (int tick = first; tick <= view.maxTick(); tick += step) {
            float x = view.screenX(tick);
            draw.addLine(x, gy + rulerH, x, gy + gh, abgr(Palette.LINE_GRID));
            draw.addLine(x, gy + rulerH - 5 * s, x, gy + rulerH, abgr(Palette.TEXT_MUTED));
            draw.addText(x + 3 * s, gy + (rulerH - ImGui.getFontSize()) / 2f - 1 * s, abgr(Palette.TEXT_MUTED),
                GridSteps.timeLabel(tick));
        }
    }

    private static void drawValueGrid(ImDrawList draw, ValueGraphView view, float gx, float plotY, float gw, float plotH, float s) {
        int muted = abgr(Palette.TEXT_MUTED);
        if (normalize) {
            for (int i = 0; i <= 4; i++) {
                float y = view.screenY(i / 4.0);
                draw.addLine(gx, y, gx + gw, y, abgr(i == 0 || i == 4 ? Palette.LINE_GRID_STRONG : Palette.LINE_GRID));
            }
            draw.addText(gx + 6 * s, view.screenY(1) + 2 * s, muted, "Max");
            draw.addText(gx + 6 * s, view.screenY(0) - ImGui.getFontSize() - 2 * s, muted, "Min");
            return;
        }
        double step = GridSteps.nice(view.maxValue() - view.minValue(), Math.max(2, (int) (plotH / (36 * s))));
        int decimals = GridSteps.decimals(step);
        double first = Math.ceil(view.minValue() / step) * step;
        for (double v = first; v <= view.maxValue(); v += step) {
            float y = view.screenY(v);
            if (y < plotY || y > plotY + plotH) {
                continue;
            }
            draw.addLine(gx, y, gx + gw, y, abgr(Math.abs(v) < step * 1e-6 ? Palette.LINE_GRID_STRONG : Palette.LINE_GRID));
            draw.addText(gx + 6 * s, y - ImGui.getFontSize() - 1 * s, muted,
                String.format(Locale.ROOT, "%." + decimals + "f", v));
        }
    }

    private static void drawCurves(ImDrawList draw, ValueGraphView view, List<ValueGraphData.TrackGraph> graphs,
                                   float left, float right, float s) {
        int colorIndex = 0;
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (int c = 0; c < graph.channels().size(); c++) {
                int color = Palette.graphChannel(colorIndex++);
                if (HIDDEN.contains(key(graph, graph.channels().get(c))) || graph.keyTicks().length == 0) {
                    continue;
                }
                ValueRange range = graph.ranges()[c];
                double[] keys = graph.keyValues()[c];
                // Before the first and after the last keyframe the value holds: dashed, dimmed.
                float firstX = view.screenX(graph.keyTicks()[0]);
                float lastX = view.screenX(graph.keyTicks()[graph.keyTicks().length - 1]);
                dashed(draw, left, firstX, view.screenY(plotted(keys[0], range)), abgr(color, 0x70), s);
                dashed(draw, lastX, right, view.screenY(plotted(keys[keys.length - 1], range)), abgr(color, 0x70), s);

                double[] ticks = graph.sampleTicks();
                double[] values = graph.samples()[c];
                float px = Float.NaN;
                float py = Float.NaN;
                for (int i = 0; i < ticks.length; i++) {
                    if (!Double.isFinite(values[i])) {
                        px = Float.NaN;
                        continue;
                    }
                    float x = view.screenX(ticks[i]);
                    float y = view.screenY(plotted(values[i], range));
                    if (!Float.isNaN(px)) {
                        draw.addLine(px, py, x, y, abgr(color), 1.8f * s);
                    }
                    px = x;
                    py = y;
                }
                for (int k = 0; k < graph.keyTicks().length; k++) {
                    if (!Double.isFinite(keys[k])) {
                        continue;
                    }
                    float x = view.screenX(graph.keyTicks()[k]);
                    if (x < left - 8 * s || x > right + 8 * s) {
                        continue;
                    }
                    point(draw, x, view.screenY(plotted(keys[k], range)), color, graph.keySelected()[k], s);
                }
            }
        }
    }

    private static void point(ImDrawList draw, float x, float y, int color, boolean selected, float s) {
        float r = 3.5f * s;
        if (selected) {
            draw.addRectFilled(x - r - 1.5f * s, y - r - 1.5f * s, x + r + 1.5f * s, y + r + 1.5f * s, abgr(Palette.ACCENT), 2 * s);
            draw.addRectFilled(x - r, y - r, x + r, y + r, abgr(Palette.TEXT_PRIMARY), 1.5f * s);
        } else {
            draw.addRectFilled(x - r, y - r, x + r, y + r, abgr(color), 1.5f * s);
        }
    }

    private static void dashed(ImDrawList draw, float x0, float x1, float y, int color, float s) {
        float dash = 4 * s;
        for (float x = x0; x < x1; x += dash * 2) {
            draw.addLine(x, y, Math.min(x1, x + dash), y, color, Math.max(1, 1.2f * s));
        }
    }

    private static void drawPlayhead(ImDrawList draw, ValueGraphView view, int tick, float gy, float gh, float rulerH, float s) {
        float x = view.screenX(tick);
        draw.addLine(x, gy + rulerH, x, gy + gh, abgr(Palette.ACCENT_DIM), Math.max(1, 1.5f * s));
        float m = 5 * s;
        draw.addTriangleFilled(x - m, gy + rulerH - m * 1.4f, x + m, gy + rulerH - m * 1.4f, x, gy + rulerH, abgr(Palette.ACCENT));
    }

    // ------------------------------------------------------------------ input

    /** Click or drag on the ruler moves the playhead (pausing playback, like the Timeline's ruler). */
    private static void ruler(ValueGraphView view, float x, float y, float w, float h, int totalTicks, ReplayServer server) {
        ImGui.setCursorScreenPos(x, y);
        ImGui.invisibleButton("##obsidianGraphRuler", w, h);
        if (ImGui.isItemActive()) {
            int target = (int) Math.round(Math.max(0, Math.min(totalTicks, view.tickAt(ImGui.getMousePosX()))));
            if (!scrubbing || target != scrubTick) {
                if (target > server.getReplayTick()) {
                    server.goToReplayTick(target); // forward seeks are cheap; backward ones wait for release
                }
                scrubTick = target;
            }
            scrubbing = true;
            server.replayPaused = true;
        } else if (scrubbing) {
            server.goToReplayTick(scrubTick);
            scrubbing = false;
        }
        if (ImGui.isItemHovered() && !scrubbing) {
            ImGui.setTooltip("Click or drag to move the playhead.");
        }
    }

    private static void endScrub() {
        if (scrubbing) {
            ReplayServer server = Flashback.getReplayServer();
            if (server != null) {
                server.goToReplayTick(scrubTick);
            }
            scrubbing = false;
        }
    }

    /** Wheel over the graph zooms time around the cursor (Shift: pans), sharing the Timeline's zoom. */
    private static void plotInput(EditorState state, ValueGraphView view, float x, float y, float w, float h, int totalTicks) {
        if (!ImGui.isWindowHovered() || !ImGui.isMouseHoveringRect(x, y, x + w, y + h)) {
            return;
        }
        float wheel = ImGui.getIO().getMouseWheel();
        if (wheel == 0) {
            return;
        }
        double min = state.zoomMin;
        double max = state.zoomMax;
        double span = max - min;
        boolean shift = ImGui.isKeyDown(GLFW.GLFW_KEY_LEFT_SHIFT) || ImGui.isKeyDown(GLFW.GLFW_KEY_RIGHT_SHIFT);
        if (shift) {
            double shiftBy = -wheel * span * 0.1;
            shiftBy = Math.max(-min, Math.min(1 - max, shiftBy));
            min += shiftBy;
            max += shiftBy;
        } else {
            double focus = view.tickAt(ImGui.getMousePosX()) / totalTicks;
            double nextSpan = Math.max(Math.min(1, 20.0 / totalTicks), Math.min(1, span * (wheel > 0 ? 0.85 : 1 / 0.85)));
            double fraction = span > 0 ? (focus - min) / span : 0.5;
            min = focus - fraction * nextSpan;
            min = Math.max(0, Math.min(1 - nextSpan, min));
            max = min + nextSpan;
        }
        state.zoomMin = min;
        state.zoomMax = max;
        state.markDirty();
    }

    /** Tooltip with the exact value of the keyframe point under the cursor. */
    private static void hoverPoint(ValueGraphView view, List<ValueGraphData.TrackGraph> graphs, float s) {
        if (!ImGui.isWindowHovered() || scrubbing) {
            return;
        }
        float mx = ImGui.getMousePosX();
        float my = ImGui.getMousePosY();
        if (mx < view.x() || mx > view.x() + view.w() || my < view.y() - 10 * s || my > view.y() + view.h() + 10 * s) {
            return;
        }
        float best = 7 * s;
        String text = null;
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (int c = 0; c < graph.channels().size(); c++) {
                ValueChannels.Channel channel = graph.channels().get(c);
                if (HIDDEN.contains(key(graph, channel))) {
                    continue;
                }
                for (int k = 0; k < graph.keyTicks().length; k++) {
                    double v = graph.keyValues()[c][k];
                    if (!Double.isFinite(v)) {
                        continue;
                    }
                    float d = Math.max(Math.abs(view.screenX(graph.keyTicks()[k]) - mx),
                        Math.abs(view.screenY(plotted(v, graph.ranges()[c])) - my));
                    if (d < best) {
                        best = d;
                        text = graph.name() + " " + channel.name() + ": " + format(v, channel) + " at "
                            + GridSteps.timeLabel(graph.keyTicks()[k]);
                    }
                }
            }
        }
        if (text != null) {
            ImGui.setTooltip(text);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static double plotted(double value, ValueRange range) {
        return normalize ? range.normalize(value) : value;
    }

    private static boolean anyVisibleChannel(List<ValueGraphData.TrackGraph> graphs) {
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (ValueChannels.Channel channel : graph.channels()) {
                if (!HIDDEN.contains(key(graph, channel))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasAnyValues(List<ValueGraphData.TrackGraph> graphs) {
        for (ValueGraphData.TrackGraph graph : graphs) {
            if (graph.hasValues()) {
                return true;
            }
        }
        return false;
    }

    private static String key(ValueGraphData.TrackGraph graph, ValueChannels.Channel channel) {
        return graph.trackIndex() + ":" + channel.name();
    }

    static String format(double value, ValueChannels.Channel channel) {
        if (!Double.isFinite(value)) {
            return "-";
        }
        return String.format(Locale.ROOT, "%." + channel.decimals() + "f", value) + channel.suffix();
    }

    private static void centeredText(ImDrawList draw, String text, float cx, float cy) {
        float w = ImGui.calcTextSize(text).x;
        draw.addText(cx - w / 2f, cy - ImGui.getFontSize() / 2f, abgr(Palette.TEXT_MUTED), text);
    }
}
