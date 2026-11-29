package dev.obsidian.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * Drawing helpers for Obsidian's vanilla-rendered screens: anti-aliased rounded rectangles drawn in
 * physical pixels (crisp at any GUI scale) and text in the bundled Space Grotesk faces.
 */
public final class UiDraw {

    /** Font faces. Each has variants rasterized for GUI scales 1-4 so glyphs map 1:1 onto screen pixels. */
    public enum Face {
        BODY("body"), BOLD("bold"), TITLE("title");

        private final ResourceLocation[] byScale = new ResourceLocation[4];

        Face(String name) {
            for (int i = 0; i < 4; i++) {
                this.byScale[i] = ResourceLocation.fromNamespaceAndPath("obsidian", name + "_x" + (i + 1));
            }
        }

        public ResourceLocation font() {
            int scale = (int) Math.round(guiScale());
            return this.byScale[Math.max(1, Math.min(4, scale)) - 1];
        }
    }

    public static final Face FONT_BODY = Face.BODY;
    public static final Face FONT_BOLD = Face.BOLD;
    public static final Face FONT_TITLE = Face.TITLE;

    private UiDraw() {
    }

    public static MutableComponent body(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(FONT_BODY.font()));
    }

    public static MutableComponent bold(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(FONT_BOLD.font()));
    }

    public static MutableComponent title(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(FONT_TITLE.font()));
    }

    public static int text(GuiGraphics g, Component text, int x, int y, int color) {
        return g.drawString(Minecraft.getInstance().font, text, x, y, color, false);
    }

    public static int textRight(GuiGraphics g, Component text, int right, int y, int color) {
        Font font = Minecraft.getInstance().font;
        return g.drawString(font, text, right - font.width(text), y, color, false);
    }

    public static void textCentered(GuiGraphics g, Component text, int centerX, int y, int color) {
        Font font = Minecraft.getInstance().font;
        g.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    public static int width(Component text) {
        return Minecraft.getInstance().font.width(text);
    }

    /** Shortens {@code text} with "…" so it fits in {@code maxWidth} when drawn with {@code font}. */
    public static MutableComponent fit(String text, Face face, int maxWidth) {
        Style style = Style.EMPTY.withFont(face.font());
        MutableComponent full = Component.literal(text).withStyle(style);
        if (width(full) <= maxWidth) {
            return full;
        }
        int end = text.length();
        while (end > 0) {
            MutableComponent candidate = Component.literal(text.substring(0, end).stripTrailing() + "…").withStyle(style);
            if (width(candidate) <= maxWidth) {
                return candidate;
            }
            end--;
        }
        return Component.literal("…").withStyle(style);
    }

    private static double guiScale() {
        return Minecraft.getInstance().getWindow().getGuiScale();
    }

    /** Filled rounded rectangle; coordinates and radius in GUI units. */
    public static void roundRect(GuiGraphics g, float x, float y, float w, float h, float radius, int color) {
        shape(g, x, y, w, h, radius, color, false);
    }

    /**
     * Paints the area <em>outside</em> a rounded rectangle's corners with {@code background}, so a square image drawn
     * at those bounds appears rounded on a solid background.
     */
    public static void maskCorners(GuiGraphics g, float x, float y, float w, float h, float radius, int background) {
        shape(g, x, y, w, h, radius, background, true);
    }

    private static void shape(GuiGraphics g, float x, float y, float w, float h, float radius, int color, boolean inverse) {
        double s = guiScale();
        int x0 = (int) Math.round(x * s);
        int y0 = (int) Math.round(y * s);
        int x1 = (int) Math.round((x + w) * s);
        int y1 = (int) Math.round((y + h) * s);
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        int r = (int) Math.round(radius * s);
        r = Math.max(0, Math.min(r, Math.min((x1 - x0) / 2, (y1 - y0) / 2)));

        g.pose().pushPose();
        g.pose().scale((float) (1.0 / s), (float) (1.0 / s), 1.0f);
        if (!inverse) {
            g.fill(x0, y0 + r, x1, y1 - r, color);
        }
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            double inset = r - Math.sqrt(Math.max(0.0, (double) r * r - dy * dy));
            int full = (int) Math.ceil(inset);
            double coverage = full - inset; // how much of the edge pixel lies inside the curve
            int[] rows = {y0 + i, y1 - 1 - i};
            for (int row : rows) {
                if (inverse) {
                    if (full > 0) {
                        g.fill(x0, row, x0 + full - 1, row + 1, color);
                        g.fill(x1 - full + 1, row, x1, row + 1, color);
                        int edge = scaleAlpha(color, 1.0 - coverage);
                        g.fill(x0 + full - 1, row, x0 + full, row + 1, edge);
                        g.fill(x1 - full, row, x1 - full + 1, row + 1, edge);
                    }
                } else {
                    g.fill(x0 + full, row, x1 - full, row + 1, color);
                    if (full > 0 && coverage > 0.02) {
                        int edge = scaleAlpha(color, coverage);
                        g.fill(x0 + full - 1, row, x0 + full, row + 1, edge);
                        g.fill(x1 - full, row, x1 - full + 1, row + 1, edge);
                    }
                }
            }
        }
        g.pose().popPose();
    }

    private static int scaleAlpha(int argb, double factor) {
        int alpha = (int) Math.round(((argb >>> 24) & 0xFF) * Math.max(0.0, Math.min(1.0, factor)));
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }

    /** One-GUI-pixel-high horizontal line in physical pixels (thin divider). */
    public static void hairline(GuiGraphics g, float x, float y, float w, int color) {
        double s = guiScale();
        g.pose().pushPose();
        g.pose().scale((float) (1.0 / s), (float) (1.0 / s), 1.0f);
        int px = (int) Math.round(x * s);
        int py = (int) Math.round(y * s);
        g.fill(px, py, (int) Math.round((x + w) * s), py + Math.max(1, (int) Math.round(s / 2)), color);
        g.pose().popPose();
    }

    /** Whether the point is inside the rectangle (GUI units). */
    public static boolean inside(double px, double py, float x, float y, float w, float h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }
}
