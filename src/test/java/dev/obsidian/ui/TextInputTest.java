package dev.obsidian.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextInputTest {

    @Test
    void typesAndRespectsMaxLength() {
        TextInput input = new TextInput(3);
        assertTrue(input.type('a'));
        assertTrue(input.type('b'));
        assertFalse(input.type('\n'));
        assertTrue(input.type('c'));
        assertFalse(input.type('d'));
        assertEquals("abc", input.text());
    }

    @Test
    void backspaceAndClear() {
        TextInput input = new TextInput(32);
        assertFalse(input.backspace());
        "hi".chars().forEach(c -> input.type((char) c));
        assertTrue(input.backspace());
        assertEquals("h", input.text());
        assertTrue(input.clear());
        assertTrue(input.isEmpty());
        assertFalse(input.clear());
    }

    @Test
    void deleteWordRemovesLastWordAndTrailingSpaces() {
        TextInput input = new TextInput(64);
        "boat race  ".chars().forEach(c -> input.type((char) c));
        assertTrue(input.deleteWord());
        assertEquals("boat ", input.text());
        assertTrue(input.deleteWord());
        assertEquals("", input.text());
    }

    @Test
    void backspaceRemovesWholeSurrogatePair() {
        TextInput input = new TextInput(64);
        input.type('a');
        input.type('\uD83D');
        input.type('\uDE00');
        input.backspace();
        assertEquals("a", input.text());
    }

    @Test
    void paletteWithAlpha() {
        assertEquals(0x807C3AED, Palette.withAlpha(Palette.ACCENT, 0x80));
        assertEquals(0x007C3AED, Palette.withAlpha(Palette.ACCENT, -4));
    }
}
