package dev.obsidian.graph;

/** Small pure helpers for editing in the value Graph Editor. */
public final class GraphEdit {

    private GraphEdit() {
    }

    /**
     * Value change for a vertical mouse movement of {@code pixelsUp} (positive = up). On a normalized graph the
     * movement is a fraction of the channel's height, so it is scaled by the channel's range.
     */
    public static double valueDelta(double pixelsUp, double valuePerPixel, ValueRange range, boolean normalized) {
        double delta = pixelsUp * valuePerPixel;
        return normalized ? range.scaleDelta(delta) : delta;
    }

    /** Whether {@code (x, y)} is inside the box spanned by two corners, in any order. */
    public static boolean inBox(float x, float y, float x0, float y0, float x1, float y1) {
        return x >= Math.min(x0, x1) && x <= Math.max(x0, x1) && y >= Math.min(y0, y1) && y <= Math.max(y0, y1);
    }
}
