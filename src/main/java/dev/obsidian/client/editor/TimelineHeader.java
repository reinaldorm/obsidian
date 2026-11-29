package dev.obsidian.client.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import dev.obsidian.ui.Palette;
import dev.obsidian.ui.TrackHeaderLayout;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiPopupFlags;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * The pinned row at the top of the timeline's track list: scene dropdown on the left (stretching), accent "+"
 * (add element) button on the right. Flashback still renders the dropdown and the add-element popup; Obsidian
 * moves the row to the top, keeps it there while tracks scroll, and replaces the "Add Element" button.
 */
public final class TimelineHeader {

    private static TrackHeaderLayout layout = TrackHeaderLayout.of(1, 16);
    private static float columnX;
    private static float columnWidth;
    private static float headerTop;
    private static boolean clipPushed;

    private TimelineHeader() {
    }

    public static TrackHeaderLayout layout() {
        return layout;
    }

    /** Screen Y of the header's top edge (top of the track list's scroll area) this frame. */
    public static float headerTop() {
        return headerTop;
    }

    /** Recomputes the layout for this frame; returns the height the track list must be pushed down by. */
    public static float beginFrame() {
        layout = TrackHeaderLayout.of(ReplayUI.getUiScale(), ImGui.getFontSize());
        return layout.height();
    }

    /**
     * Called at the start of the track column (inside the scrolling child window): clips tracks so ones scrolled
     * under the header are neither drawn nor clickable there.
     */
    public static void beginTracks(float trackColumnX, float trackColumnWidth) {
        columnX = trackColumnX;
        columnWidth = trackColumnWidth;
        headerTop = ImGui.getWindowPosY();
        float right = ImGui.getWindowPosX() + ImGui.getWindowWidth();
        ImGui.pushClipRect(ImGui.getWindowPosX(), headerTop + layout.height(), right,
            headerTop + ImGui.getWindowHeight(), true);
        clipPushed = true;
        scrollWithWheel();
    }

    /** Height of one track row, as Flashback spaces them. */
    public static float rowHeightWithSpacing() {
        return ImGui.getTextLineHeightWithSpacing() + ImGui.getStyle().getItemSpacingY();
    }

    // Flashback disables wheel scrolling in the track list (over keyframes the wheel zooms). Over the names column,
    // where the wheel does nothing in Flashback, scroll the track list instead.
    private static void scrollWithWheel() {
        float wheel = ReplayUI.getIO().getMouseWheel();
        if (wheel == 0 || !ImGui.isWindowHovered() || ImGui.isPopupOpen("", ImGuiPopupFlags.AnyPopup)) {
            return;
        }
        if (ImGui.getMousePosX() >= columnX + columnWidth) {
            return;
        }
        ImGui.setScrollY(TrackHeaderLayout.wheelScroll(ImGui.getScrollY(), ImGui.getScrollMaxY(), wheel, rowHeightWithSpacing()));
    }

    /**
     * Replaces Flashback's "Add Element" button: draws the pinned header background and the "+" button, then
     * leaves the cursor where the scene dropdown should start. Returns true when "+" was clicked.
     */
    public static boolean drawRow(String addElementTooltip) {
        if (clipPushed) {
            ImGui.popClipRect();
            clipPushed = false;
        }
        float top = headerTop;
        float rowY = top + layout.padY();
        ImDrawList draw = ImGui.getWindowDrawList();
        draw.addRectFilled(columnX, top, columnX + columnWidth, top + layout.height(), abgr(Palette.BG_SURFACE));
        draw.addRectFilled(columnX, top + layout.height() - 1, columnX + columnWidth, top + layout.height(),
            abgr(Palette.LINE_GRID));

        // "+" button on the right.
        float size = layout.rowHeight();
        float px = layout.plusX(columnX, columnWidth);
        ImGui.setCursorScreenPos(px, rowY);
        boolean clicked = ImGui.invisibleButton("##ObsidianAddElement", size, size);
        boolean hovered = ImGui.isItemHovered();
        if (hovered) {
            ImGui.setTooltip(addElementTooltip);
        }
        int fill = ImGui.isItemActive() ? Palette.ACCENT_DIM : hovered ? Palette.ACCENT_HOVER : Palette.ACCENT;
        draw.addRectFilled(px, rowY, px + size, rowY + size, abgr(fill), 4 * ReplayUI.getUiScale());
        float cx = px + size / 2f;
        float cy = rowY + size / 2f;
        float arm = Math.round(size * 0.28f);
        float stroke = Math.max(2, Math.round(size * 0.09f));
        int glyph = abgr(Palette.TEXT_PRIMARY);
        draw.addRectFilled(cx - arm, cy - stroke / 2f, cx + arm, cy + stroke / 2f, glyph, stroke / 2f);
        draw.addRectFilled(cx - stroke / 2f, cy - arm, cx + stroke / 2f, cy + arm, glyph, stroke / 2f);

        // Anchor so Flashback's following sameLine() starts the dropdown at the left padding.
        ImGui.setCursorScreenPos(columnX + layout.padX() - ImGui.getStyle().getItemSpacingX(), rowY);
        ImGui.dummy(0, size);
        return clicked;
    }

    /** Width for the scene dropdown placed at the current cursor position. */
    public static float dropdownWidth() {
        return layout.dropdownWidth(columnX, columnWidth, ImGui.getCursorScreenPosX(), ImGui.getStyle().getItemSpacingX());
    }
}
