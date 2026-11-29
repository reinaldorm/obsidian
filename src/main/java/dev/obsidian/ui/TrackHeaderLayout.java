package dev.obsidian.ui;

/**
 * Geometry of the pinned header row above the timeline's track list: the scene dropdown stretches from the left
 * padding to the "+" (add element) button on the right. All values in screen pixels.
 *
 * @param padX       horizontal padding inside the track column
 * @param padY       vertical padding above and below the row
 * @param framePadX  dropdown text padding
 * @param framePadY  dropdown text padding (sets the row height)
 * @param rowHeight  height of the dropdown and of the square "+" button
 * @param height     total header height the track list is pushed down by
 */
public record TrackHeaderLayout(float padX, float padY, float framePadX, float framePadY, float rowHeight, float height) {

    public static TrackHeaderLayout of(float uiScale, float fontSize) {
        float padX = 8 * uiScale;
        float padY = 6 * uiScale;
        float framePadX = 8 * uiScale;
        float framePadY = 4 * uiScale;
        float rowHeight = fontSize + framePadY * 2;
        return new TrackHeaderLayout(padX, padY, framePadX, framePadY, rowHeight, rowHeight + padY * 2);
    }

    /**
     * Flashback sizes the track list as one row per track plus one row for the old "Add Element" line. That line now
     * lives in this header, which is taller, so swap the row for the header height (otherwise the list can overflow
     * without Flashback showing a scrollbar).
     */
    public float adjustTrackListHeight(float flashbackHeight, float rowHeightWithSpacing) {
        return flashbackHeight - rowHeightWithSpacing + this.height;
    }

    /** New scroll position after a mouse wheel step, clamped to the scroll range. */
    public static float wheelScroll(float scrollY, float scrollMaxY, float wheel, float rowHeightWithSpacing) {
        float next = scrollY - wheel * rowHeightWithSpacing * 2;
        return Math.max(0, Math.min(scrollMaxY, next));
    }

    /** Left edge of the "+" button, given the track column's left edge and width. */
    public float plusX(float columnX, float columnWidth) {
        return columnX + columnWidth - this.padX - this.rowHeight;
    }

    /** Width for the scene dropdown starting at {@code dropdownX}, leaving {@code gap} before the "+" button. */
    public float dropdownWidth(float columnX, float columnWidth, float dropdownX, float gap) {
        return Math.max(1, this.plusX(columnX, columnWidth) - gap - dropdownX);
    }
}
