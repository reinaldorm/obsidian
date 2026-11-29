package dev.obsidian.ui;

/**
 * Minimal single-line text editing for search fields: the caret always sits at the end.
 */
public final class TextInput {

    private final int maxLength;
    private String text = "";

    public TextInput(int maxLength) {
        this.maxLength = maxLength;
    }

    public String text() {
        return this.text;
    }

    public boolean isEmpty() {
        return this.text.isEmpty();
    }

    /** Appends a printable character. Returns true if the text changed. */
    public boolean type(char c) {
        if (Character.isISOControl(c) || this.text.length() >= this.maxLength) {
            return false;
        }
        this.text = this.text + c;
        return true;
    }

    /** Removes the last character. Returns true if the text changed. */
    public boolean backspace() {
        if (this.text.isEmpty()) {
            return false;
        }
        int end = this.text.length() - 1;
        if (end > 0 && Character.isLowSurrogate(this.text.charAt(end)) && Character.isHighSurrogate(this.text.charAt(end - 1))) {
            end--;
        }
        this.text = this.text.substring(0, end);
        return true;
    }

    /** Removes the last word and any spaces after it (Ctrl+Backspace). Returns true if the text changed. */
    public boolean deleteWord() {
        if (this.text.isEmpty()) {
            return false;
        }
        int end = this.text.length();
        while (end > 0 && Character.isWhitespace(this.text.charAt(end - 1))) {
            end--;
        }
        while (end > 0 && !Character.isWhitespace(this.text.charAt(end - 1))) {
            end--;
        }
        this.text = this.text.substring(0, end);
        return true;
    }

    /** Clears the text. Returns true if the text changed. */
    public boolean clear() {
        if (this.text.isEmpty()) {
            return false;
        }
        this.text = "";
        return true;
    }
}
