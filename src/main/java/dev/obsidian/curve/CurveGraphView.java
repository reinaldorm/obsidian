package dev.obsidian.curve;

/**
 * Maps between curve space (x = time through the segment 0-1, y = progress) and screen pixels for the graph editor.
 * The vertical range always covers 0-1 and stretches to include overshoot and the handles, with some margin.
 */
public record CurveGraphView(float left, float top, float width, float height, double minY, double maxY) {

    /** Horizontal margin, in curve units, on each side of 0-1. */
    public static final double MARGIN_X = 0.06;
    /** Vertical margin, as a fraction of the covered range, above and below. */
    public static final double MARGIN_Y = 0.12;

    /** A view that fits the curve (or just 0-1 when {@code curve} is null) into the given screen rectangle. */
    public static CurveGraphView fit(float left, float top, float width, float height, CubicBezierEase curve) {
        double low = 0;
        double high = 1;
        if (curve != null) {
            low = Math.min(low, Math.min(curve.y1(), curve.y2()));
            high = Math.max(high, Math.max(curve.y1(), curve.y2()));
        }
        double pad = (high - low) * MARGIN_Y;
        return new CurveGraphView(left, top, width, height, low - pad, high + pad);
    }

    /** The union of this view's vertical range and {@code other}'s (used so the view never shrinks mid-drag). */
    public CurveGraphView including(CurveGraphView other) {
        return new CurveGraphView(this.left, this.top, this.width, this.height,
            Math.min(this.minY, other.minY), Math.max(this.maxY, other.maxY));
    }

    public float screenX(double x) {
        return (float) (this.left + (x + MARGIN_X) / (1 + 2 * MARGIN_X) * this.width);
    }

    public float screenY(double y) {
        return (float) (this.top + (this.maxY - y) / (this.maxY - this.minY) * this.height);
    }

    public double curveX(float screenX) {
        return (screenX - this.left) / this.width * (1 + 2 * MARGIN_X) - MARGIN_X;
    }

    public double curveY(float screenY) {
        return this.maxY - (screenY - this.top) / this.height * (this.maxY - this.minY);
    }
}
