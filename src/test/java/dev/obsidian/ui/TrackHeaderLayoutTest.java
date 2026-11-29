package dev.obsidian.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrackHeaderLayoutTest {

    @Test
    void scalesWithUi() {
        TrackHeaderLayout one = TrackHeaderLayout.of(1, 16);
        assertEquals(24, one.rowHeight(), 1e-4);  // 16 + 2 * 4
        assertEquals(36, one.height(), 1e-4);     // + 2 * 6
        TrackHeaderLayout two = TrackHeaderLayout.of(2, 32);
        assertEquals(48, two.rowHeight(), 1e-4);
        assertEquals(72, two.height(), 1e-4);
    }

    @Test
    void plusButtonSitsOnTheRightPadding() {
        TrackHeaderLayout layout = TrackHeaderLayout.of(1, 16);
        // column 0..240: plus is 24 wide, 8 from the right edge
        assertEquals(208, layout.plusX(0, 240), 1e-4);
        assertEquals(308, layout.plusX(100, 240), 1e-4);
    }

    @Test
    void dropdownFillsUpToThePlusButton() {
        TrackHeaderLayout layout = TrackHeaderLayout.of(1, 16);
        assertEquals(208 - 6 - 8, layout.dropdownWidth(0, 240, 8, 6), 1e-4);
        assertEquals(1, layout.dropdownWidth(0, 20, 30, 6), 1e-4); // never negative
    }

    @Test
    void trackListHeightCountsTheHeaderInsteadOfTheOldRow() {
        TrackHeaderLayout layout = TrackHeaderLayout.of(1, 16);
        float row = 28;
        float flashback = (3 + 1) * row; // 3 tracks + old add-element row
        assertEquals(3 * row + 36, layout.adjustTrackListHeight(flashback, row), 1e-4);
    }

    @Test
    void wheelScrollsTwoRowsPerNotchAndClamps() {
        assertEquals(44, TrackHeaderLayout.wheelScroll(100, 300, 1, 28), 1e-4);   // up
        assertEquals(156, TrackHeaderLayout.wheelScroll(100, 300, -1, 28), 1e-4); // down
        assertEquals(0, TrackHeaderLayout.wheelScroll(20, 300, 1, 28), 1e-4);
        assertEquals(300, TrackHeaderLayout.wheelScroll(290, 300, -1, 28), 1e-4);
        assertEquals(0, TrackHeaderLayout.wheelScroll(0, 0, -1, 28), 1e-4);       // nothing to scroll
    }
}
