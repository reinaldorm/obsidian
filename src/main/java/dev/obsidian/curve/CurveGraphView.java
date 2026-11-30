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

    /** Default vertical headroom of the editor graph: room to drag handles above 100% and below 0%. */
    public static final double HEADROOM = 0.35;

    /** A view that fits the curve (or just 0-1 when {@code curve} is null) into the given screen rectangle. */
    public static CurveGraphView fit(float left, float top, float width, float height, CubicBezierEase curve) {
        return fit(left, top, width, height, curve, 0, 1);
    }

    /**
     * Like {@link #fit(float, float, float, float, CubicBezierEase)} but always covering at least
     * {@code -HEADROOM .. 1 + HEADROOM}, so there is room to drag a handle into overshoot.
     */
    public static CurveGraphView fitWithHeadroom(float left, float top, float width, float height, CubicBezierEase curve) {
        return fit(left, top, width, height, curve, -HEADROOM, 1 + HEADROOM);
    }

    private static CurveGraphView fit(float left, float top, float width, float height, CubicBezierEase curve,
                                      double minLow, double minHigh) {
        double low = minLow;
        double high = minHigh;
        if (curve != null) {
            low = Math.min(low, Math.min(curve.y1(), curve.y2()));
            high = Math.max(high, Math.max(curve.y1(), curve.y2()));
        }
        // The headroom range already has room around 0-1; add a margin only when the curve reaches past it.
        boolean hasHeadroom = minLow < 0;
        boolean beyond = low < minLow || high > minHigh;
        double pad = hasHeadroom && !beyond ? 0 : (high - low) * MARGIN_Y;
        return new CurveGraphView(left, top, width, height, low - pad, high + pad);
    }

    /** The union of this view's vertical range and {@code other}'s (used so the view never shrinks mid-drag). */
    public CurveGraphView including(CurveGraphView other) {
        return new CurveGraphView(this.left, this.top, this.width, this.height,
            Math.min(this.minY, other.minY), Math.max(this.maxY, other.maxY));
    }

    /**
     * Where a handle that started at ({@code startX}, {@code startY}) ends up after the mouse moved
     * ({@code dxPixels}, {@code dyPixels}) on this (frozen) view; {@code speed} below 1 gives finer control.
     */
    public double[] dragged(double startX, double startY, float dxPixels, float dyPixels, double speed) {
        double unitsPerPixelX = (1 + 2 * MARGIN_X) / this.width;
        double unitsPerPixelY = (this.maxY - this.minY) / this.height;
        return new double[]{startX + dxPixels * unitsPerPixelX * speed, startY - dyPixels * unitsPerPixelY * speed};
    }

    /** Fraction of the editor width the graph takes, kept between 30% and 85% so both sides stay usable. */
    public static float clampSplit(float fraction) {
        return Math.max(0.3f, Math.min(0.85f, fraction));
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
