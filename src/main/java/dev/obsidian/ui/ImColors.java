package dev.obsidian.ui;

/**
 * Color helpers for Dear ImGui, which packs colors as ABGR (0xAABBGGRR) instead of Minecraft's ARGB.
 */
public final class ImColors {

    private ImColors() {
    }

    /** Converts an ARGB color (as used in {@link Palette}) to ImGui's ABGR. */
    public static int abgr(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    /** ARGB color converted to ABGR with a new alpha (0-255). */
    public static int abgr(int argb, int alpha) {
        return abgr(Palette.withAlpha(argb, alpha));
    }

    /**
     * The visible part of an ImGui label: ImGui hides everything from "##" on (it only feeds the widget ID),
     * and "###" makes the rest the whole ID.
     */
    public static String visibleLabel(String label) {
        int hidden = label.indexOf("##");
        return hidden < 0 ? label : label.substring(0, hidden);
    }
}
