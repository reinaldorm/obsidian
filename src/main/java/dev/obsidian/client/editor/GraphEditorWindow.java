package dev.obsidian.client.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiCond;
import imgui.moulberry90.flag.ImGuiStyleVar;
import imgui.moulberry90.flag.ImGuiWindowFlags;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * Placeholder "Graph Editor" tab docked next to Flashback's Timeline. It establishes the tabbed timeline area that
 * future editors (FOV curve editor, channel graphs) will live in; for now it only draws an empty graph.
 */
public final class GraphEditorWindow {

    public static final String TITLE = "Graph Editor###ObsidianGraphEditor";

    private static int timelineDockId;
    private static boolean focusRequested;
    private static boolean timelineFocusRequested;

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
            drawPlaceholder();
        }
        ImGui.end();
    }

    private static void drawPlaceholder() {
        float scale = ReplayUI.getUiScale();
        float x0 = ImGui.getWindowPosX();
        float y0 = ImGui.getCursorScreenPosY();
        float w = ImGui.getWindowWidth();
        float h = ImGui.getWindowPosY() + ImGui.getWindowHeight() - y0;
        if (w < 1 || h < 1) {
            return;
        }
        ImDrawList draw = ImGui.getWindowDrawList();

        // Value grid: faint minor lines, stronger major lines, a horizontal zero line.
        float step = 24 * scale;
        int minor = abgr(Palette.LINE_GRID, 0x80);
        int major = abgr(Palette.LINE_GRID);
        int col = 0;
        for (float gx = x0; gx < x0 + w; gx += step, col++) {
            draw.addLine(gx, y0, gx, y0 + h, col % 4 == 0 ? major : minor);
        }
        int row = 0;
        for (float gy = y0; gy < y0 + h; gy += step, row++) {
            draw.addLine(x0, gy, x0 + w, gy, row % 4 == 0 ? major : minor);
        }
        float zeroY = y0 + h * 0.6f;
        draw.addLine(x0, zeroY, x0 + w, zeroY, abgr(Palette.LINE_GRID_STRONG), Math.max(1, scale));

        // Empty state, centered.
        String title = "Graph editor";
        String hint = "Keyframe curves will be edited here. This tab is a placeholder for now.";
        float cx = x0 + w / 2f;
        float cy = y0 + h / 2f;
        float titleW = ImGui.calcTextSize(title).x;
        float hintW = ImGui.calcTextSize(hint).x;
        float boxW = Math.max(titleW, hintW) + 32 * scale;
        float boxH = ImGui.getFontSize() * 2 + 28 * scale;
        draw.addRectFilled(cx - boxW / 2f, cy - boxH / 2f, cx + boxW / 2f, cy + boxH / 2f, abgr(Palette.BG_SURFACE, 0xE6), 6 * scale);
        draw.addText(cx - titleW / 2f, cy - boxH / 2f + 10 * scale, abgr(Palette.TEXT_PRIMARY), title);
        draw.addText(cx - hintW / 2f, cy - boxH / 2f + 14 * scale + ImGui.getFontSize(), abgr(Palette.TEXT_MUTED), hint);
    }
}
