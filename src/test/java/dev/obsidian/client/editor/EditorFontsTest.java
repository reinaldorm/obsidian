package dev.obsidian.client.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorFontsTest {

    @Test
    void latinLanguagesUseSora() {
        assertTrue(EditorFonts.supportsLanguage(null));
        assertTrue(EditorFonts.supportsLanguage("en_us"));
        assertTrue(EditorFonts.supportsLanguage("pt_br"));
        assertTrue(EditorFonts.supportsLanguage("pl_pl"));
        assertTrue(EditorFonts.supportsLanguage("tr_tr"));
        assertTrue(EditorFonts.supportsLanguage("ja_jp")); // CJK glyphs are merged in by Flashback
    }

    @Test
    void scriptsSoraLacksKeepInter() {
        assertFalse(EditorFonts.supportsLanguage("ru_ru"));
        assertFalse(EditorFonts.supportsLanguage("uk_ua"));
        assertFalse(EditorFonts.supportsLanguage("bg_bg"));
        assertFalse(EditorFonts.supportsLanguage("vi_vn"));
        assertFalse(EditorFonts.supportsLanguage("el_gr"));
    }
}
