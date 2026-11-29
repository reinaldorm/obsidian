package dev.obsidian.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImColorsTest {

    @Test
    void swapsRedAndBlue() {
        assertEquals(0xFFED3A7C, ImColors.abgr(0xFF7C3AED));
        assertEquals(0x80332211, ImColors.abgr(0x80112233));
    }

    @Test
    void roundTrips() {
        int argb = Palette.BG_RAISED;
        assertEquals(argb, ImColors.abgr(ImColors.abgr(argb)));
    }

    @Test
    void replacesAlpha() {
        assertEquals(0x60ED3A7C, ImColors.abgr(Palette.ACCENT, 0x60));
    }

    @Test
    void visibleLabelStripsHiddenId() {
        assertEquals("Chat", ImColors.visibleLabel("Chat"));
        assertEquals("Chat", ImColors.visibleLabel("Chat##visuals"));
        assertEquals("Visuals", ImColors.visibleLabel("Visuals###Visuals"));
        assertEquals("", ImColors.visibleLabel("##hidden"));
    }
}
