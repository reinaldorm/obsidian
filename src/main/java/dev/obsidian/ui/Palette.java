package dev.obsidian.ui;

/**
 * Obsidian color tokens as ARGB ints. Source of truth: {@code docs/design.md}.
 */
public final class Palette {

    public static final int BG_BASE = 0xFF0E0B14;
    public static final int BG_TOOLBAR = 0xFF120E19;
    public static final int BG_SURFACE = 0xFF19141F;
    public static final int BG_RAISED = 0xFF251D30;
    public static final int BG_RAISED_HOVER = 0xFF342844;
    /** Buttons, inputs, checkboxes, dropdowns: one step above every surface so they read as controls anywhere. */
    public static final int CONTROL = 0xFF3D3053;
    public static final int CONTROL_HOVER = 0xFF4A3B62;
    public static final int LINE_GRID = 0xFF2C2438;
    public static final int LINE_GRID_STRONG = 0xFF3D3350;
    public static final int ACCENT = 0xFF7C3AED;
    public static final int ACCENT_HOVER = 0xFF8B52F0;
    public static final int ACCENT_DIM = 0xFF4C2A85;
    public static final int TOGGLE_OFF = 0xFF4A3D5F;
    public static final int TEXT_PRIMARY = 0xFFF1EEF7;
    public static final int TEXT_BODY = 0xFFCBC3D8;
    public static final int TEXT_MUTED = 0xFF8D84A1;

    /**
     * Value Graph Editor channel lines, in order (X, Y, Z, yaw, pitch, roll, ...). Cool, light hues that stay
     * readable on {@code bg.base}; no red. Only used for graph lines and their legend swatches.
     */
    public static final int[] GRAPH_CHANNELS = {
        0xFFB794F6, // lavender
        0xFF5EEAD4, // teal
        0xFF60A5FA, // sky blue
        0xFFF0ABFC, // orchid
        0xFFFCD34D, // amber
        0xFFA3E635, // lime
    };

    public static int graphChannel(int index) {
        return GRAPH_CHANNELS[Math.floorMod(index, GRAPH_CHANNELS.length)];
    }

    private Palette() {
    }

    /** Same color with a new alpha (0-255). */
    public static int withAlpha(int argb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0x00FFFFFF);
    }
}
