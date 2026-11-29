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
}
