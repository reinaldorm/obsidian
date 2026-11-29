package dev.obsidian.client.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import dev.obsidian.ui.ImColors;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * Obsidian-styled ImGui widgets used in place of Flashback's stock ones: pill toggles instead of checkboxes and
 * section cards with an accent-underlined heading instead of line separators.
 */
public final class ObsidianWidgets {

    private static boolean inSection;
    private static ImDrawList sectionList;
    private static float sectionX0;
    private static float sectionX1;
    private static float sectionY0;

    private ObsidianWidgets() {
    }

    private static float px(float v) {
        return v * ReplayUI.getUiScale();
    }

    /**
     * Drop-in for {@code ImGui.checkbox(label, value)}: label on the left, switch on the right edge. Returns true
     * when clicked (callers flip the value themselves, exactly as with the checkbox).
     * <p>
     * Only the label's width counts for layout, so a widget placed with {@code sameLine()} afterwards lands next to
     * the label instead of being pushed past the switch; that widget also wins hover over the toggle row.
     */
    public static boolean toggle(String label, boolean value) {
        String visible = ImColors.visibleLabel(label);
        float rowH = ImGui.getFrameHeight();
        float x = ImGui.getCursorScreenPosX();
        float y = ImGui.getCursorScreenPosY();
        float width = Math.max(1, ImGui.getContentRegionAvailX() - (inSection ? px(8) : 0));

        ImGui.setNextItemAllowOverlap();
        boolean clicked = ImGui.invisibleButton(label, width, rowH);
        boolean hovered = ImGui.isItemHovered();
        float alpha = ImGui.getStyle().getAlpha(); // honours beginDisabled()

        ImDrawList draw = ImGui.getWindowDrawList();
        float textY = y + (rowH - ImGui.getFontSize()) / 2f;
        draw.addText(x, textY, abgr(Palette.TEXT_BODY, (int) (255 * alpha)), visible);

        float trackH = Math.round(rowH * 0.78f);
        float trackW = Math.round(trackH * 1.85f);
        float tx = x + width - trackW;
        float ty = y + (rowH - trackH) / 2f;
        int track = value ? (hovered ? Palette.ACCENT_HOVER : Palette.ACCENT)
            : (hovered ? Palette.BG_RAISED_HOVER : Palette.TOGGLE_OFF);
        draw.addRectFilled(tx, ty, tx + trackW, ty + trackH, abgr(track, (int) (255 * alpha)), trackH / 2f);
        float knobR = trackH / 2f - Math.max(2, px(3));
        float knobX = value ? tx + trackW - trackH / 2f : tx + trackH / 2f;
        int knob = value ? Palette.TEXT_PRIMARY : Palette.TEXT_BODY;
        draw.addCircleFilled(knobX, ty + trackH / 2f, knobR, abgr(knob, (int) (255 * alpha)), 24);

        // Re-anchor layout at the end of the label so sameLine() follows the text.
        ImGui.setCursorScreenPos(x + ImGui.calcTextSize(visible).x, y);
        ImGui.dummy(0, rowH);
        return clicked;
    }

    /** Drop-in for Flashback's {@code separatorWithText(title)}: closes the previous card and opens a new one. */
    public static void section(String title) {
        endSections();
        ImDrawList draw = ImGui.getWindowDrawList();
        sectionList = draw;
        sectionX0 = ImGui.getCursorScreenPosX();
        sectionX1 = sectionX0 + ImGui.getContentRegionAvailX();
        sectionY0 = ImGui.getCursorScreenPosY();
        inSection = true;

        // Content goes to channel 1; the card background is drawn behind it (channel 0) once its height is known.
        draw.channelsSplit(2);
        draw.channelsSetCurrent(1);

        float pad = px(8);
        ImGui.dummy(0, px(2));
        ImGui.indent(pad);
        // Sliders and dropdowns put their label on the right: leave ~40% of the card for it so nothing overflows.
        ImGui.pushItemWidth(-(ImGui.getContentRegionAvailX() * 0.4f + pad));
        float headingX = ImGui.getCursorScreenPosX();
        float headingY = ImGui.getCursorScreenPosY();
        float textW = ImGui.calcTextSize(title).x;
        draw.addText(headingX, headingY, abgr(Palette.TEXT_PRIMARY), title);
        float underlineY = headingY + ImGui.getFontSize() + px(2);
        draw.addRectFilled(headingX, underlineY, headingX + textW, underlineY + Math.max(1, px(2)), abgr(Palette.ACCENT));
        ImGui.dummy(textW, ImGui.getFontSize() + px(6));
    }

    /** Closes the open section card, if any. Safe to call at any time (e.g. right before {@code ImGui.end()}). */
    public static void endSections() {
        if (!inSection) {
            return;
        }
        inSection = false;
        ImGui.popItemWidth();
        ImGui.unindent(px(8));
        ImGui.dummy(0, px(1));
        float y1 = ImGui.getCursorScreenPosY() - ImGui.getStyle().getItemSpacingY() + px(4);
        sectionList.channelsSetCurrent(0);
        sectionList.addRectFilled(sectionX0, sectionY0, sectionX1, y1, abgr(Palette.BG_RAISED), px(6));
        sectionList.channelsMerge();
        sectionList = null;
        ImGui.dummy(0, px(2));
    }
}
