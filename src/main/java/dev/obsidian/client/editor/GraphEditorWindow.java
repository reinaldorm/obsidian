package dev.obsidian.client.editor;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import dev.obsidian.channel.KeyMoves;
import dev.obsidian.client.channel.ChannelEditing;
import dev.obsidian.client.channel.ChannelHistory;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.client.curve.CurveEditing;
import dev.obsidian.client.graph.ValueChannels;
import dev.obsidian.client.graph.ValueEditing;
import dev.obsidian.client.graph.ValueGraphData;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.curve.StartingCurve;
import dev.obsidian.graph.GraphEdit;
import dev.obsidian.graph.GridSteps;
import dev.obsidian.graph.SegmentHandles;
import dev.obsidian.graph.ValueGraphView;
import dev.obsidian.graph.ValueRange;
import dev.obsidian.mixin.flashback.TimelineWindowAccessor;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiCond;
import imgui.moulberry90.flag.ImGuiFocusedFlags;
import imgui.moulberry90.flag.ImGuiStyleVar;
import imgui.moulberry90.flag.ImGuiWindowFlags;
import imgui.moulberry90.type.ImDouble;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * "Graph Editor" tab next to the Timeline ({@code docs/curves-plan.md}, PRs D and E): an After Effects-style value
 * graph. It plots the actual values over time (camera X/Y/Z/yaw/pitch/roll, FOV, time of day, speed, ...) of every
 * track with a selected keyframe, sampled exactly as playback evaluates them, on the Timeline's zoom range with its
 * playhead.
 *
 * <p>Editing: click a keyframe point to select it (Shift adds, drag on empty space box-selects), drag selected points
 * up or down to change their values (Shift = fine), or type a value in the strip below the graph. Selected points on
 * blending tracks show tangent handles: dragging one reshapes that segment's timing curve (shared by all channels
 * of the track, the same curve the Curve Editor edits). Every drag is one undo step.
 *
 * <p>Separate channels ({@code docs/channels-plan.md}, PR F2): the chain button next to a multi-value track switches
 * it between Linked and Separate. Separate tracks show points only where a channel is keyed and handles per channel
 * (its own curve). Dragging points sideways moves keys in time (single channels on separate tracks, whole keyframes
 * on linked ones); double-clicking a curve adds a key; Delete removes the selected keys.
 *
 * <p>Left: the channel list (click to show or hide, Ctrl-click to show only one, values at the playhead). The wheel
 * zooms time like the Timeline (Shift pans); the ruler scrubs the playhead.
 */
public final class GraphEditorWindow {

    public static final String TITLE = "Graph Editor###ObsidianGraphEditor";

    /** Material Icons Round "link" / "link_off" glyphs (added to Flashback's icon font by Obsidian). */
    public static final String ICON_LINK = "\ue157";
    public static final String ICON_UNLINK = "\ue16f";

    private static final CubicBezierEase LINEAR_THIRDS = new CubicBezierEase(1 / 3.0, 1 / 3.0, 2 / 3.0, 2 / 3.0);

    private static final Set<String> HIDDEN = new HashSet<>();
    private static boolean normalize = true;
    private static boolean focusRequested;

    private static boolean scrubbing;
    private static int scrubTick;

    /** A keyframe point of one channel, selected in the graph. */
    private record PointKey(int trackIndex, int tick, String channel) {
    }

    private static final Set<PointKey> SELECTED = new LinkedHashSet<>();

    private enum Mode { NONE, POINTS, HANDLE, BOX, TIME }

    private static Mode mode = Mode.NONE;
    private static boolean dragMoved;
    private static ValueGraphView frozenView;
    private static Map<String, ValueRange> frozenRanges = Map.of();
    private static float pointerX;
    private static float pointerY;
    private static float pressX;
    private static float pressY;

    // Point drag: start values; the accumulated movement (in fine-adjusted pixels) is added to each.
    private record DragPoint(ValueEditing.KeyRef key, ValueChannels.Channel channel, double start, ValueRange range) {
    }

    private static List<DragPoint> dragPoints = List.of();
    private static double dragPixelsUp;
    @Nullable
    private static PointKey pressedPoint;
    private static boolean pressedWasSelected;

    // Handle drag.
    private record Handle(ValueGraphData.TrackGraph graph, ValueGraphData.Segment segment, int index, int channel,
                          float x, float y, CubicBezierEase ease, boolean ghost) {

        /** Key index the handle hangs from. */
        int anchor() {
            return this.index == 1 ? this.segment.startKey() : this.segment.endKey();
        }
    }

    @Nullable
    private static Handle dragHandle;
    private static CubicBezierEase dragEase;
    private static boolean dragOwnCurve; // separate track: the drag edits the channel's own curve

    // Time drag (sideways): the selected keys move by timeDelta ticks on release, if every track allows it.
    private static int timeDelta;
    private static int timePlannedDelta = Integer.MIN_VALUE;
    private static boolean timeValid = true;

    private static String message = "";
    private static long messageUntil;

    private static final ImDouble TYPED = new ImDouble();
    private static boolean typing;
    @Nullable
    private static ValueEditing.Write typedTarget; // the point the field was typed for (selection may change first)

    private static List<ValueGraphData.TrackGraph> lastGraphs = List.of();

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
            finishDrag();
        }
        ImGui.end();
    }

    /** Ctrl+Z / Ctrl+Y while this tab is focused; Flashback only listens while the Timeline is drawn. */
    private static void handleShortcuts() {
        if (mode != Mode.NONE || !ImGui.isWindowFocused(ImGuiFocusedFlags.RootAndChildWindows)
            || ReplayUI.getIO().getWantTextInput()) {
            return;
        }
        if (ImGui.isKeyPressed(GLFW.GLFW_KEY_ESCAPE, false)) {
            SELECTED.clear();
        }
        if (ImGui.isKeyPressed(GLFW.GLFW_KEY_DELETE, false) || ImGui.isKeyPressed(GLFW.GLFW_KEY_BACKSPACE, false)) {
            deleteSelected();
        }
        if (!ReplayUI.isCtrlOrCmdDown()) {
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
        if (innerH < 80 * s || windowW < 200 * s) {
            return;
        }

        float gx = windowX + listW + pad;
        float gy = top + pad;
        float gw = windowX + windowW - pad - gx;
        float stripH = ImGui.getFrameHeight();
        float gh = innerH - stripH - 6 * s;
        ImDrawList draw = ImGui.getWindowDrawList();
        draw.addRectFilled(gx, gy, gx + gw, gy + gh, abgr(Palette.BG_BASE), 6 * s);

        int totalTicks = Math.max(1, server.getTotalReplayTicks());
        double minTick = state.zoomMin * totalTicks;
        double maxTick = state.zoomMax * totalTicks;
        int playhead = scrubbing ? scrubTick : server.jumpToTick() >= 0 ? server.jumpToTick() : server.getReplayTick();

        int[] tracks = ValueGraphData.selectedTracks();
        int samples = (int) Math.max(24, Math.min(400, gw / (3 * s)));
        List<ValueGraphData.TrackGraph> graphs = ValueGraphData.build(state, tracks, minTick, maxTick, samples, playhead);
        lastGraphs = graphs;
        if (mode == Mode.NONE) {
            pruneSelection(graphs);
        }

        channelList(windowX + pad, gy, listW - pad, innerH, graphs, s);

        float rulerH = ImGui.getFrameHeight();
        float plotY = gy + rulerH;
        float plotH = gh - rulerH;
        float inset = 10 * s;
        ValueGraphView fitted = viewFor(graphs, gx, plotY + inset, gw, plotH - inset * 2, minTick, maxTick);
        ValueGraphView view = frozenView != null
            ? new ValueGraphView(fitted.x(), fitted.y(), fitted.w(), fitted.h(), minTick, maxTick,
                frozenView.minValue(), frozenView.maxValue())
            : fitted;

        List<Handle> handles = handlesFor(graphs, view, s);

        draw.pushClipRect(gx, gy, gx + gw, gy + gh, true);
        drawTimeGrid(draw, view, gx, gy, gw, gh, rulerH, s);
        drawValueGrid(draw, view, gx, plotY, gw, plotH, s);
        drawCurves(draw, view, graphs, gx, gx + gw, s);
        drawHandles(draw, view, handles, s);
        drawPlayhead(draw, view, playhead, gy, gh, rulerH, s);
        if (graphs.isEmpty()) {
            centeredText(draw, "Select keyframes in the Timeline to see their values over time.",
                gx + gw / 2f, plotY + plotH / 2f);
        } else if (!anyVisibleChannel(graphs)) {
            centeredText(draw, hasAnyValues(graphs) ? "Show a channel on the left to see its curve."
                : "These tracks have no values to graph.", gx + gw / 2f, plotY + plotH / 2f);
        }
        if (mode == Mode.BOX && dragMoved) {
            float x0 = Math.min(pressX, pointerX);
            float y0 = Math.min(pressY, pointerY);
            float x1 = Math.max(pressX, pointerX);
            float y1 = Math.max(pressY, pointerY);
            draw.addRectFilled(x0, y0, x1, y1, abgr(Palette.ACCENT, 0x30), 2 * s);
            draw.addRect(x0, y0, x1, y1, abgr(Palette.ACCENT, 0xB0), 2 * s, 0, Math.max(1, s));
        }
        draw.popClipRect();

        ruler(view, gx, gy, gw, rulerH, totalTicks, server);
        plotInput(state, view, graphs, handles, gx, plotY, gw, plotH, totalTicks, s);
        strip(gx, gy + gh + 6 * s, gw, stripH, graphs, s);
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
            if (graph.separable()) {
                linkToggle(draw, graph, hx + Math.max(rowH, ImGui.getContentRegionAvailX()) - rowH, hy, rowH, s);
            }
            ImGui.setCursorScreenPos(hx, hy);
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

    /** Chain button: linked (all values share keyframes and curves) or separate (each value its own). */
    private static void linkToggle(ImDrawList draw, ValueGraphData.TrackGraph graph, float x, float y, float size, float s) {
        ImGui.setCursorScreenPos(x, y);
        boolean clicked = ImGui.invisibleButton("##obsidianGraphLink" + graph.trackIndex(), size, size);
        boolean hovered = ImGui.isItemHovered();
        boolean separate = graph.separate();
        int fill = separate ? (hovered ? Palette.ACCENT_HOVER : Palette.ACCENT) : hovered ? Palette.BG_RAISED : 0;
        if (fill != 0) {
            draw.addRectFilled(x, y, x + size, y + size, abgr(fill), 4 * s);
        }
        String icon = separate ? ICON_UNLINK : ICON_LINK;
        float iw = ImGui.calcTextSize(icon).x;
        draw.addText(x + (size - iw) / 2f, y + (size - ImGui.getFontSize()) / 2f,
            abgr(separate ? Palette.TEXT_PRIMARY : Palette.TEXT_BODY), icon);
        if (hovered) {
            ImGui.setTooltip(separate
                ? "Separate: each value has its own keys and curve.\nClick to link them again (every value keyed on every keyframe, per-value curves removed)."
                : "Linked: all values share the same keyframes and curve.\nClick to separate them, so each value gets its own keys and curve.");
        }
        if (clicked) {
            EditorState state = EditorStateManager.getCurrent();
            if (state != null) {
                SELECTED.removeIf(key -> key.trackIndex() == graph.trackIndex());
                ChannelHistory.setSeparate(state, graph.trackIndex(), !separate);
            }
        }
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
                solo(key);
            } else if (shown) {
                HIDDEN.add(key);
            } else {
                HIDDEN.remove(key);
            }
        }
    }

    /** Shows only {@code key} among the listed channels (or, if it already is the only one, shows them all). */
    private static void solo(String key) {
        boolean alreadySolo = !HIDDEN.contains(key);
        for (ValueGraphData.TrackGraph graph : lastGraphs) {
            for (ValueChannels.Channel channel : graph.channels()) {
                String other = key(graph, channel);
                if (!other.equals(key) && !HIDDEN.contains(other)) {
                    alreadySolo = false;
                }
            }
        }
        for (ValueGraphData.TrackGraph graph : lastGraphs) {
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

    // ------------------------------------------------------------------ graph drawing

    /** Value axis: 0-1 when normalized, else the visible channels' combined range. */
    private static ValueGraphView viewFor(List<ValueGraphData.TrackGraph> graphs, float x, float y, float w, float h,
                                          double minTick, double maxTick) {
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
                ValueChannels.Channel channel = graph.channels().get(c);
                if (HIDDEN.contains(key(graph, channel)) || graph.keyTicks().length == 0) {
                    continue;
                }
                double[] keys = graph.keyValues()[c];
                int firstKey = firstKeyed(graph, c);
                int lastKey = lastKeyed(graph, c);
                if (firstKey < 0) {
                    continue;
                }
                // Before the channel's first and after its last key the value holds: dashed, dimmed.
                float firstX = view.screenX(graph.keyTicks()[firstKey]);
                float lastX = view.screenX(graph.keyTicks()[lastKey]);
                dashed(draw, left, firstX, view.screenY(plotted(keys[firstKey], graph, c)), abgr(color, 0x70), s);
                dashed(draw, lastX, right, view.screenY(plotted(keys[lastKey], graph, c)), abgr(color, 0x70), s);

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
                    float y = view.screenY(plotted(values[i], graph, c));
                    if (!Float.isNaN(px)) {
                        draw.addLine(px, py, x, y, abgr(color), 1.8f * s);
                    }
                    px = x;
                    py = y;
                }
                for (int k = 0; k < graph.keyTicks().length; k++) {
                    if (!Double.isFinite(keys[k]) || !graph.isKeyed(c, k)) {
                        continue;
                    }
                    boolean selected = SELECTED.contains(new PointKey(graph.trackIndex(), graph.keyTicks()[k], channel.name()));
                    float x = view.screenX(graph.keyTicks()[k]);
                    float y = view.screenY(plotted(keys[k], graph, c));
                    if (selected && mode == Mode.TIME && timeDelta != 0) {
                        // Sideways drag preview: the key's new place (muted if it can't go there), a guide back.
                        float nx = view.screenX(graph.keyTicks()[k] + timeDelta);
                        draw.addLine(x, y, nx, y, abgr(Palette.TEXT_MUTED, 0x90), Math.max(1, s));
                        point(draw, x, y, color, false, s);
                        if (timeValid) {
                            point(draw, nx, y, color, true, s);
                        } else {
                            float r = 4 * s;
                            draw.addRect(nx - r, y - r, nx + r, y + r, abgr(Palette.TEXT_MUTED), 1.5f * s, 0, Math.max(1, s));
                        }
                        continue;
                    }
                    if (x < left - 8 * s || x > right + 8 * s) {
                        continue;
                    }
                    point(draw, x, y, color, selected, s);
                }
            }
        }
    }

    private static void point(ImDrawList draw, float x, float y, int color, boolean selected, float s) {
        float r = 3.5f * s;
        if (selected) {
            float ring = r + 1.5f * s;
            draw.addRectFilled(x - ring, y - ring, x + ring, y + ring, abgr(Palette.ACCENT), 2 * s);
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

    // ------------------------------------------------------------------ tangent handles

    /**
     * Handles of the selected points on blending tracks: the incoming segment's second handle and the outgoing
     * segment's first. Segments without a custom curve show grey "ghost" handles of the closest curve; Hold segments
     * without one show none.
     */
    private static List<Handle> handlesFor(List<ValueGraphData.TrackGraph> graphs, ValueGraphView view, float s) {
        List<Handle> handles = new ArrayList<>();
        if (SELECTED.size() > 24) {
            return handles; // too many to be useful; values can still be dragged
        }
        for (PointKey key : SELECTED) {
            ValueGraphData.TrackGraph graph = graphFor(graphs, key.trackIndex());
            if (graph == null || !graph.interpolating()) {
                continue;
            }
            int c = channelIndex(graph, key.channel());
            int k = Arrays.binarySearch(graph.keyTicks(), key.tick());
            if (c < 0 || k < 0 || HIDDEN.contains(key(graph, graph.channels().get(c)))) {
                continue;
            }
            for (ValueGraphData.Segment seg : graph.channelSegments().get(c)) {
                if (seg.endKey() == k) {
                    addHandle(handles, graph, seg, 2, c, view);
                } else if (seg.startKey() == k) {
                    addHandle(handles, graph, seg, 1, c, view);
                }
            }
        }
        return handles;
    }

    private static void addHandle(List<Handle> handles, ValueGraphData.TrackGraph graph, ValueGraphData.Segment seg,
                                  int index, int c, ValueGraphView view) {
        boolean dragging = dragHandle != null && dragHandle.graph().trackIndex() == graph.trackIndex()
            && dragHandle.segment().startTick() == seg.startTick() && dragHandle.segment().endTick() == seg.endTick()
            && (!graph.separate() || dragHandle.channel() == c);
        CubicBezierEase ease = dragging && dragEase != null ? dragEase : seg.ease();
        boolean ghost = ease == null;
        if (ghost) {
            if ("HOLD".equals(seg.startRightSide())) {
                return;
            }
            ease = StartingCurve.fromSides(seg.startRightSide(), seg.endLeftSide());
        }
        if (ease.equals(CubicBezierEase.LINEAR)) {
            ease = LINEAR_THIRDS; // the same straight line, with handles that don't hide the keyframe points
        }
        double v0 = graph.keyValues()[c][seg.startKey()];
        double v1 = graph.keyValues()[c][seg.endKey()];
        if (!Double.isFinite(v0) || !Double.isFinite(v1)) {
            return;
        }
        double[] p = SegmentHandles.positions(seg.startTick(), v0, seg.endTick(), v1, ease);
        double tick = index == 1 ? p[0] : p[2];
        double value = index == 1 ? p[1] : p[3];
        handles.add(new Handle(graph, seg, index, c, view.screenX(tick), view.screenY(plotted(value, graph, c)), ease, ghost));
    }

    private static void drawHandles(ImDrawList draw, ValueGraphView view, List<Handle> handles, float s) {
        for (Handle handle : handles) {
            ValueGraphData.TrackGraph graph = handle.graph();
            int k = handle.anchor();
            float ax = view.screenX(graph.keyTicks()[k]);
            float ay = view.screenY(plotted(graph.keyValues()[handle.channel()][k], graph, handle.channel()));
            int line = abgr(Palette.TEXT_MUTED, handle.ghost() ? 0x70 : 0xFF);
            draw.addLine(ax, ay, handle.x(), handle.y(), line, Math.max(1, s));
            boolean active = dragHandle != null && sameHandle(dragHandle, handle);
            boolean hovered = mode == Mode.NONE && near(handle.x(), handle.y(), 6 * s);
            int fill = handle.ghost() && !hovered && !active ? Palette.TEXT_MUTED : Palette.TEXT_PRIMARY;
            draw.addCircleFilled(handle.x(), handle.y(), 4.5f * s, abgr(fill), 16);
            if (hovered || active) {
                draw.addCircle(handle.x(), handle.y(), 4.5f * s + 2.5f, abgr(Palette.ACCENT), 16, 2);
            }
        }
    }

    private static boolean sameHandle(Handle a, Handle b) {
        return a.graph().trackIndex() == b.graph().trackIndex() && a.segment().startTick() == b.segment().startTick()
            && a.segment().endTick() == b.segment().endTick() && a.index() == b.index() && a.channel() == b.channel();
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

    /** Selection, point and handle drags, box select, wheel zoom and hover tooltips on the plot. */
    private static void plotInput(EditorState state, ValueGraphView view, List<ValueGraphData.TrackGraph> graphs,
                                  List<Handle> handles, float x, float y, float w, float h, int totalTicks, float s) {
        ImGui.setCursorScreenPos(x, y);
        ImGui.invisibleButton("##obsidianGraphPlot", w, h);
        boolean shift = ImGui.isKeyDown(GLFW.GLFW_KEY_LEFT_SHIFT) || ImGui.isKeyDown(GLFW.GLFW_KEY_RIGHT_SHIFT);
        float mx = ImGui.getMousePosX();
        float my = ImGui.getMousePosY();

        if (ImGui.isItemActivated()) {
            pressX = mx;
            pressY = my;
            pointerX = mx;
            pointerY = my;
            dragMoved = false;
            Handle handle = handleAt(handles, s);
            PointKey point = handle == null ? pointAt(graphs, view, s) : null;
            if (handle == null && point == null && ImGui.isMouseDoubleClicked(0)) {
                addKeyAtMouse(graphs, view, s);
            } else if (handle != null) {
                startHandleDrag(handle, view);
            } else if (point != null) {
                pressedPoint = point;
                pressedWasSelected = SELECTED.contains(point);
                if (!pressedWasSelected) {
                    if (!shift) {
                        SELECTED.clear();
                    }
                    SELECTED.add(point);
                }
                startPointDrag(graphs, view);
            } else {
                mode = Mode.BOX;
            }

        } else if (ImGui.isItemActive() && mode != Mode.NONE) {
            // Point and handle drags follow the mouse's movement (a quarter of it with Shift); the box follows it exactly.
            float factor = shift && mode != Mode.BOX ? 0.25f : 1f;
            pointerX += ImGui.getIO().getMouseDeltaX() * factor;
            pointerY += ImGui.getIO().getMouseDeltaY() * factor;
            if (!dragMoved && Math.abs(mx - pressX) + Math.abs(my - pressY) > 3) {
                dragMoved = true;
                // The first movement picks the axis: up/down changes values, sideways moves keys in time.
                if (mode == Mode.POINTS && Math.abs(mx - pressX) > Math.abs(my - pressY)) {
                    ValueEditing.end(false, "");
                    mode = Mode.TIME;
                    timeDelta = 0;
                    timePlannedDelta = Integer.MIN_VALUE;
                    timeValid = true;
                }
            }
            if (dragMoved) {
                if (mode == Mode.POINTS) {
                    updatePointDrag(view);
                } else if (mode == Mode.HANDLE) {
                    updateHandleDrag(view);
                } else if (mode == Mode.TIME) {
                    updateTimeDrag(state, view);
                }
            }
        }

        if (ImGui.isItemDeactivated()) {
            if (mode == Mode.BOX) {
                if (!dragMoved) {
                    if (!shift) {
                        SELECTED.clear();
                    }
                } else {
                    boxSelect(graphs, view, shift);
                }
            } else if (mode == Mode.POINTS && !dragMoved && pressedPoint != null) {
                // A plain click on an already selected point selects just it; Shift-click toggles it.
                if (shift && pressedWasSelected) {
                    SELECTED.remove(pressedPoint);
                } else if (!shift) {
                    SELECTED.clear();
                    SELECTED.add(pressedPoint);
                }
            }
            finishDrag();
        }

        if (!ImGui.isWindowHovered() || !ImGui.isMouseHoveringRect(x, y, x + w, y + h)) {
            return;
        }
        wheelZoom(state, view, totalTicks, shift);
        if (mode == Mode.NONE && !scrubbing) {
            Handle hovered = handleAt(handles, s);
            if (hovered != null) {
                ImGui.setTooltip(hovered.graph().separate()
                    ? "Drag to shape this value's own curve between its keys. Shift: fine."
                    : "Drag to shape the timing between these keyframes (shared by every channel of the track). Shift: fine.");
            } else {
                hoverPoint(view, graphs, s);
            }
        }
    }

    private static void startPointDrag(List<ValueGraphData.TrackGraph> graphs, ValueGraphView view) {
        List<DragPoint> points = new ArrayList<>();
        List<ValueEditing.KeyRef> keys = new ArrayList<>();
        Map<String, ValueRange> ranges = new HashMap<>();
        for (PointKey key : SELECTED) {
            ValueGraphData.TrackGraph graph = graphFor(graphs, key.trackIndex());
            if (graph == null) {
                continue;
            }
            int c = channelIndex(graph, key.channel());
            int k = Arrays.binarySearch(graph.keyTicks(), key.tick());
            if (c < 0 || k < 0) {
                continue;
            }
            ValueEditing.KeyRef ref = new ValueEditing.KeyRef(graph.type(), graph.trackIndex(), key.tick());
            points.add(new DragPoint(ref, graph.channels().get(c), graph.keyValues()[c][k], graph.ranges()[c]));
            keys.add(ref);
        }
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (int c = 0; c < graph.channels().size(); c++) {
                ranges.put(key(graph, graph.channels().get(c)), graph.ranges()[c]);
            }
        }
        if (points.isEmpty()) {
            mode = Mode.NONE;
            return;
        }
        dragPoints = points;
        dragPixelsUp = 0;
        frozenView = view;
        frozenRanges = ranges;
        ValueEditing.begin(keys);
        mode = Mode.POINTS;
    }

    private static void updatePointDrag(ValueGraphView view) {
        double pixelsUp = pressY - pointerY;
        if (pixelsUp == dragPixelsUp) {
            return;
        }
        dragPixelsUp = pixelsUp;
        List<ValueEditing.Write> writes = new ArrayList<>();
        for (DragPoint point : dragPoints) {
            double delta = GraphEdit.valueDelta(pixelsUp, view.valuePerPixel(), point.range(), normalize);
            writes.add(new ValueEditing.Write(point.key(), point.channel(), point.start() + delta));
        }
        ValueEditing.live(writes);
    }

    private static void startHandleDrag(Handle handle, ValueGraphView view) {
        ValueGraphData.TrackGraph graph = handle.graph();
        ValueGraphData.Segment seg = handle.segment();
        dragOwnCurve = graph.separate();
        if (dragOwnCurve) {
            ValueEditing.begin(List.of(new ValueEditing.KeyRef(graph.type(), graph.trackIndex(), seg.startTick())));
        } else {
            CurveEditing.beginDrag(List.of(new CurveEditing.Target(graph.trackIndex(), seg.startTick(), seg.endTick(),
                graph.type(), graph.name(), seg.ease(), "", seg.startRightSide(), seg.endLeftSide(), false)));
        }
        dragHandle = handle;
        dragEase = handle.ease();
        Map<String, ValueRange> ranges = new HashMap<>();
        for (ValueGraphData.TrackGraph g : lastGraphs) {
            for (int c = 0; c < g.channels().size(); c++) {
                ranges.put(key(g, g.channels().get(c)), g.ranges()[c]);
            }
        }
        frozenRanges = ranges;
        frozenView = view;
        mode = Mode.HANDLE;
        // Drag the handle itself, wherever on it the press landed.
        handleOffsetX = handle.x() - pressX;
        handleOffsetY = handle.y() - pressY;
    }

    private static float handleOffsetX;
    private static float handleOffsetY;

    private static void updateHandleDrag(ValueGraphView view) {
        Handle handle = dragHandle;
        if (handle == null) {
            return;
        }
        ValueGraphData.TrackGraph graph = handle.graph();
        ValueGraphData.Segment seg = handle.segment();
        int c = handle.channel();
        double v0 = graph.keyValues()[c][seg.startKey()];
        double v1 = graph.keyValues()[c][seg.endKey()];
        float hx = pointerX + handleOffsetX;
        float hy = pointerY + handleOffsetY;
        double tick = view.tickAt(hx);
        double plottedValue = view.valueAt(hy);
        ValueRange range = frozenRanges.getOrDefault(key(graph, graph.channels().get(c)), graph.ranges()[c]);
        double value = normalize ? range.denormalize(plottedValue) : plottedValue;
        CubicBezierEase next = SegmentHandles.moved(dragEase, handle.index(), seg.startTick(), v0, seg.endTick(), v1, tick, value);
        if (!next.equals(dragEase)) {
            dragEase = next;
            if (dragOwnCurve) {
                String id = graph.channels().get(c).id();
                ValueEditing.liveApply(keyframe -> {
                    Map<String, CubicBezierEase> eases = new HashMap<>(ChannelKeyframes.eases(keyframe));
                    eases.put(id, next);
                    ChannelKeyframes.setEases(keyframe, eases);
                });
            } else {
                CurveEditing.dragTo(next);
            }
        }
    }

    private static void boxSelect(List<ValueGraphData.TrackGraph> graphs, ValueGraphView view, boolean add) {
        if (!add) {
            SELECTED.clear();
        }
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (int c = 0; c < graph.channels().size(); c++) {
                ValueChannels.Channel channel = graph.channels().get(c);
                if (HIDDEN.contains(key(graph, channel))) {
                    continue;
                }
                for (int k = 0; k < graph.keyTicks().length; k++) {
                    double v = graph.keyValues()[c][k];
                    if (Double.isFinite(v) && graph.isKeyed(c, k) && GraphEdit.inBox(view.screenX(graph.keyTicks()[k]),
                        view.screenY(plotted(v, graph, c)), pressX, pressY, pointerX, pointerY)) {
                        SELECTED.add(new PointKey(graph.trackIndex(), graph.keyTicks()[k], channel.name()));
                    }
                }
            }
        }
    }

    private static void finishDrag() {
        if (mode == Mode.POINTS) {
            ValueEditing.end(dragMoved, dragPoints.size() == 1 ? "Changed value" : "Changed " + dragPoints.size() + " values");
        } else if (mode == Mode.HANDLE && dragOwnCurve) {
            ValueEditing.end(dragMoved, "Changed value curve");
        } else if (mode == Mode.HANDLE) {
            CurveEditing.endDrag(dragEase, dragMoved, "Changed curve");
        } else if (mode == Mode.TIME) {
            commitTimeDrag();
        }
        mode = Mode.NONE;
        dragOwnCurve = false;
        timeDelta = 0;
        dragMoved = false;
        dragPoints = List.of();
        dragHandle = null;
        dragEase = null;
        pressedPoint = null;
        frozenView = null;
        frozenRanges = Map.of();
    }

    /** Wheel over the graph zooms time around the cursor (Shift: pans), sharing the Timeline's zoom. */
    private static void wheelZoom(EditorState state, ValueGraphView view, int totalTicks, boolean shift) {
        float wheel = ImGui.getIO().getMouseWheel();
        if (wheel == 0) {
            return;
        }
        double min = state.zoomMin;
        double max = state.zoomMax;
        double span = max - min;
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
        PointKey key = pointAt(graphs, view, s);
        if (key == null) {
            return;
        }
        ValueGraphData.TrackGraph graph = graphFor(graphs, key.trackIndex());
        int c = channelIndex(graph, key.channel());
        int k = Arrays.binarySearch(graph.keyTicks(), key.tick());
        ValueChannels.Channel channel = graph.channels().get(c);
        ImGui.setTooltip(graph.name() + " " + channel.name() + ": " + format(graph.keyValues()[c][k], channel) + " at "
            + GridSteps.timeLabel(key.tick()) + "\nDrag up or down to change it, sideways to move it in time. Shift: fine."
            + "\nDelete removes it.");
    }

    @Nullable
    private static Handle handleAt(List<Handle> handles, float s) {
        for (Handle handle : handles) {
            if (near(handle.x(), handle.y(), 6 * s)) {
                return handle;
            }
        }
        return null;
    }

    /** The visible keyframe point nearest the mouse, within a few pixels. */
    @Nullable
    private static PointKey pointAt(List<ValueGraphData.TrackGraph> graphs, ValueGraphView view, float s) {
        float mx = ImGui.getMousePosX();
        float my = ImGui.getMousePosY();
        float best = 7 * s;
        PointKey found = null;
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (int c = 0; c < graph.channels().size(); c++) {
                ValueChannels.Channel channel = graph.channels().get(c);
                if (HIDDEN.contains(key(graph, channel))) {
                    continue;
                }
                for (int k = 0; k < graph.keyTicks().length; k++) {
                    double v = graph.keyValues()[c][k];
                    if (!Double.isFinite(v) || !graph.isKeyed(c, k)) {
                        continue;
                    }
                    float d = Math.max(Math.abs(view.screenX(graph.keyTicks()[k]) - mx),
                        Math.abs(view.screenY(plotted(v, graph, c)) - my));
                    if (d < best) {
                        best = d;
                        found = new PointKey(graph.trackIndex(), graph.keyTicks()[k], channel.name());
                    }
                }
            }
        }
        return found;
    }

    // ------------------------------------------------------------------ strip under the graph

    /** One selected point: its name and a value field. Several: a count. None: a hint. */
    private static void strip(float x, float y, float w, float h, List<ValueGraphData.TrackGraph> graphs, float s) {
        ImDrawList draw = ImGui.getWindowDrawList();
        float textY = y + (h - ImGui.getFontSize()) / 2f;
        boolean wasTyping = typing;
        typing = false; // set again below while the value field is active
        if (graphs.isEmpty()) {
            return;
        }
        if (!message.isEmpty() && System.currentTimeMillis() < messageUntil) {
            draw.addText(x + 4 * s, textY, abgr(Palette.TEXT_BODY), message);
            return;
        }
        if (mode == Mode.TIME) {
            String text = !timeValid ? "Can't move here: a key would land on another key of its value."
                : timeDelta == 0 ? "Drag sideways to move in time."
                : "Move " + (timeDelta > 0 ? "+" : "-") + GridSteps.timeLabel(Math.abs(timeDelta)) + " (" + timeDelta + " ticks)";
            draw.addText(x + 4 * s, textY, abgr(timeValid ? Palette.TEXT_BODY : Palette.TEXT_MUTED), text);
            return;
        }
        if (SELECTED.isEmpty()) {
            draw.addText(x + 4 * s, textY, abgr(Palette.TEXT_MUTED),
                "Click a keyframe point to edit it; drag on empty space to select several; double-click a curve to add a key.");
            return;
        }
        if (SELECTED.size() > 1) {
            draw.addText(x + 4 * s, textY, abgr(Palette.TEXT_BODY), SELECTED.size() + " keyframe values selected");
            String hint = "Drag up/down for values, sideways for time. Shift: fine. Delete removes.";
            draw.addText(x + w - ImGui.calcTextSize(hint).x - 4 * s, textY, abgr(Palette.TEXT_MUTED), hint);
            return;
        }
        PointKey key = SELECTED.iterator().next();
        ValueGraphData.TrackGraph graph = graphFor(graphs, key.trackIndex());
        if (graph == null) {
            return;
        }
        int c = channelIndex(graph, key.channel());
        int k = Arrays.binarySearch(graph.keyTicks(), key.tick());
        if (c < 0 || k < 0) {
            return;
        }
        ValueChannels.Channel channel = graph.channels().get(c);
        String label = graph.name() + " " + channel.name() + " at " + GridSteps.timeLabel(key.tick());
        draw.addText(x + 4 * s, textY, abgr(Palette.TEXT_BODY), label);
        float fieldW = 120 * s;
        ImGui.setCursorScreenPos(x + 4 * s + ImGui.calcTextSize(label).x + 12 * s, y);
        ImGui.setNextItemWidth(fieldW);
        if (!wasTyping) {
            TYPED.set(graph.keyValues()[c][k]);
        }
        ImGui.inputDouble("##obsidianGraphValue", TYPED, 0, 0, "%." + Math.max(channel.decimals(), 2) + "f");
        if (ImGui.isItemActivated()) {
            typedTarget = new ValueEditing.Write(new ValueEditing.KeyRef(graph.type(), graph.trackIndex(), key.tick()), channel, 0);
        }
        typing = ImGui.isItemActive();
        if (ImGui.isItemDeactivatedAfterEdit() && typedTarget != null) {
            ValueEditing.set(List.of(new ValueEditing.Write(typedTarget.key(), typedTarget.channel(), TYPED.get())), "Changed value");
            typedTarget = null;
        }
        if (ImGui.isItemHovered() && !typing) {
            ImGui.setTooltip("Type a value and press Enter.");
        }
    }

    // ------------------------------------------------------------------ key edits (separate channels, PR F2)

    /** Selected channel ids per tick, per track. */
    private static Map<Integer, Map<Integer, Set<String>>> selectionByTrack(List<ValueGraphData.TrackGraph> graphs) {
        Map<Integer, Map<Integer, Set<String>>> out = new TreeMap<>();
        for (PointKey key : SELECTED) {
            ValueGraphData.TrackGraph graph = graphFor(graphs, key.trackIndex());
            int c = graph == null ? -1 : channelIndex(graph, key.channel());
            if (c < 0) {
                continue;
            }
            out.computeIfAbsent(key.trackIndex(), i -> new TreeMap<>())
                .computeIfAbsent(key.tick(), t -> new LinkedHashSet<>()).add(graph.channels().get(c).id());
        }
        return out;
    }

    private static void updateTimeDrag(EditorState state, ValueGraphView view) {
        int delta = (int) Math.round((pointerX - pressX) * view.ticksPerPixel());
        timeDelta = delta;
        if (delta == timePlannedDelta) {
            return;
        }
        timePlannedDelta = delta;
        timeValid = true;
        if (delta == 0) {
            return;
        }
        for (Map.Entry<Integer, Map<Integer, Set<String>>> entry : selectionByTrack(lastGraphs).entrySet()) {
            if (ChannelEditing.plannedMoves(state, entry.getKey(), entry.getValue(), delta) == null) {
                timeValid = false;
                return;
            }
        }
    }

    /** Moves the selected keys by the dragged amount (each track one undo step) and keeps them selected. */
    private static void commitTimeDrag() {
        EditorState state = EditorStateManager.getCurrent();
        int delta = timeDelta;
        if (state == null || delta == 0 || !timeValid || !dragMoved) {
            return;
        }
        Map<Integer, Map<Integer, Set<String>>> byTrack = selectionByTrack(lastGraphs);
        Set<PointKey> moved = new LinkedHashSet<>();
        for (Map.Entry<Integer, Map<Integer, Set<String>>> entry : byTrack.entrySet()) {
            int trackIndex = entry.getKey();
            List<KeyMoves.Move> moves = ChannelEditing.plannedMoves(state, trackIndex, entry.getValue(), delta);
            if (moves == null || !ChannelEditing.moveKeys(state, trackIndex, moves, delta)) {
                continue;
            }
            Set<Integer> ticks = new HashSet<>();
            for (PointKey key : SELECTED) {
                if (key.trackIndex() == trackIndex) {
                    moved.add(new PointKey(trackIndex, key.tick() + delta, key.channel()));
                    ticks.add(key.tick() + delta);
                }
            }
            keepTimelineSelection(trackIndex, ticks);
        }
        if (!moved.isEmpty()) {
            SELECTED.removeIf(key -> byTrack.containsKey(key.trackIndex()));
            SELECTED.addAll(moved);
        }
    }

    /** Adds moved keyframes to the Timeline selection, so the track stays in the graph once their old ticks are gone. */
    private static void keepTimelineSelection(int trackIndex, Set<Integer> ticks) {
        for (SelectedKeyframes selection : new ArrayList<>(TimelineWindowAccessor.obsidian$getSelected())) {
            if (selection.trackIndex() == trackIndex) {
                try {
                    ticks.forEach(selection.keyframeTicks()::add);
                } catch (UnsupportedOperationException ignored) {
                    // an immutable selection: the graph just follows whatever stays selected
                }
                return;
            }
        }
    }

    /** Double-click on a curve: a key there for that channel (separate) or a keyframe (linked), on the curve. */
    private static void addKeyAtMouse(List<ValueGraphData.TrackGraph> graphs, ValueGraphView view, float s) {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) {
            return;
        }
        float mx = ImGui.getMousePosX();
        float my = ImGui.getMousePosY();
        double tick = view.tickAt(mx);
        float best = 8 * s;
        ValueGraphData.TrackGraph found = null;
        int foundChannel = -1;
        for (ValueGraphData.TrackGraph graph : graphs) {
            for (int c = 0; c < graph.channels().size(); c++) {
                if (HIDDEN.contains(key(graph, graph.channels().get(c)))) {
                    continue;
                }
                double value = curveValueAt(graph, c, tick);
                if (!Double.isFinite(value)) {
                    continue;
                }
                float d = Math.abs(view.screenY(plotted(value, graph, c)) - my);
                if (d < best) {
                    best = d;
                    found = graph;
                    foundChannel = c;
                }
            }
        }
        if (found == null) {
            return;
        }
        int at = (int) Math.max(0, Math.round(tick));
        ValueChannels.Channel channel = found.channels().get(foundChannel);
        if (ChannelEditing.addKey(state, found.trackIndex(), channel.id(), at)) {
            SELECTED.clear();
            SELECTED.add(new PointKey(found.trackIndex(), at, channel.name()));
            keepTimelineSelection(found.trackIndex(), Set.of(at));
        }
    }

    /** The plotted curve's value at {@code tick}: held before the first and after the last key, else the samples. */
    private static double curveValueAt(ValueGraphData.TrackGraph graph, int c, double tick) {
        int first = firstKeyed(graph, c);
        int last = lastKeyed(graph, c);
        if (first < 0) {
            return Double.NaN;
        }
        if (tick <= graph.keyTicks()[first]) {
            return graph.keyValues()[c][first];
        }
        if (tick >= graph.keyTicks()[last]) {
            return graph.keyValues()[c][last];
        }
        double[] ticks = graph.sampleTicks();
        double[] values = graph.samples()[c];
        for (int i = 1; i < ticks.length; i++) {
            if (ticks[i] >= tick) {
                double span = ticks[i] - ticks[i - 1];
                double t = span <= 0 ? 0 : (tick - ticks[i - 1]) / span;
                return values[i - 1] + (values[i] - values[i - 1]) * t;
            }
        }
        return Double.NaN;
    }

    /** Delete / Backspace: removes the selected keys (whole keyframes on linked tracks). */
    private static void deleteSelected() {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null || SELECTED.isEmpty()) {
            return;
        }
        boolean lastKey = false;
        for (Map.Entry<Integer, Map<Integer, Set<String>>> entry : selectionByTrack(lastGraphs).entrySet()) {
            ChannelEditing.DeleteResult result = ChannelEditing.deleteKeys(state, entry.getKey(), entry.getValue());
            if (result == ChannelEditing.DeleteResult.DELETED) {
                SELECTED.removeIf(key -> key.trackIndex() == entry.getKey());
            } else if (result == ChannelEditing.DeleteResult.LAST_KEY) {
                lastKey = true;
            }
        }
        if (lastKey) {
            showMessage("Every value needs at least one key, so its last key can't be deleted.");
        }
    }

    private static void showMessage(String text) {
        message = text;
        messageUntil = System.currentTimeMillis() + 4000;
    }

    private static int firstKeyed(ValueGraphData.TrackGraph graph, int c) {
        for (int k = 0; k < graph.keyTicks().length; k++) {
            if (graph.isKeyed(c, k)) {
                return k;
            }
        }
        return -1;
    }

    private static int lastKeyed(ValueGraphData.TrackGraph graph, int c) {
        for (int k = graph.keyTicks().length - 1; k >= 0; k--) {
            if (graph.isKeyed(c, k)) {
                return k;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ helpers

    /** Forgets selected points whose track is no longer shown or whose keyframe moved away. */
    private static void pruneSelection(List<ValueGraphData.TrackGraph> graphs) {
        SELECTED.removeIf(key -> {
            ValueGraphData.TrackGraph graph = graphFor(graphs, key.trackIndex());
            if (graph == null) {
                return true;
            }
            int c = channelIndex(graph, key.channel());
            int k = Arrays.binarySearch(graph.keyTicks(), key.tick());
            return c < 0 || k < 0 || !graph.isKeyed(c, k);
        });
    }

    private static double plotted(double value, ValueGraphData.TrackGraph graph, int c) {
        if (!normalize) {
            return value;
        }
        ValueRange range = frozenRanges.getOrDefault(key(graph, graph.channels().get(c)), graph.ranges()[c]);
        return range.normalize(value);
    }

    @Nullable
    private static ValueGraphData.TrackGraph graphFor(List<ValueGraphData.TrackGraph> graphs, int trackIndex) {
        for (ValueGraphData.TrackGraph graph : graphs) {
            if (graph.trackIndex() == trackIndex) {
                return graph;
            }
        }
        return null;
    }

    private static int channelIndex(ValueGraphData.TrackGraph graph, String name) {
        for (int c = 0; c < graph.channels().size(); c++) {
            if (graph.channels().get(c).name().equals(name)) {
                return c;
            }
        }
        return -1;
    }

    private static boolean near(float x, float y, float radius) {
        return Math.abs(ImGui.getMousePosX() - x) <= radius && Math.abs(ImGui.getMousePosY() - y) <= radius;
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
