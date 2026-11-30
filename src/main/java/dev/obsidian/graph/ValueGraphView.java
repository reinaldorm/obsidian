package dev.obsidian.graph;

/**
 * Screen mapping of the value Graph Editor: ticks run left to right over {@code [minTick, maxTick]} (the Timeline's
 * zoom range), values bottom to top over {@code [minValue, maxValue]}.
 */
public record ValueGraphView(float x, float y, float w, float h,
                             double minTick, double maxTick, double minValue, double maxValue) {

    /** Fraction of the value range added above and below the data, so curves don't touch the edges. */
    public static final double PADDING = 0.12;

    public ValueGraphView {
        if (!(maxTick > minTick)) {
            maxTick = minTick + 1;
        }
        if (!(maxValue > minValue)) {
            maxValue = minValue + 1;
        }
    }

    /**
     * Fits the value range {@code [lo, hi]} with {@link #PADDING}; a flat range (one value) is opened up around the
     * value so the line sits in the middle.
     */
    public static ValueGraphView fit(float x, float y, float w, float h, double minTick, double maxTick, double lo, double hi) {
        if (!Double.isFinite(lo) || !Double.isFinite(hi) || lo > hi) {
            lo = 0;
            hi = 1;
        }
        double range = hi - lo;
        if (range < 1e-9) {
            double half = Math.max(0.5, Math.abs(lo) * 0.1);
            return new ValueGraphView(x, y, w, h, minTick, maxTick, lo - half, hi + half);
        }
        return new ValueGraphView(x, y, w, h, minTick, maxTick, lo - range * PADDING, hi + range * PADDING);
    }

    /** This view, with a value range that also covers {@code other}'s (used to keep the scale steady while editing). */
    public ValueGraphView including(ValueGraphView other) {
        return new ValueGraphView(this.x, this.y, this.w, this.h, this.minTick, this.maxTick,
            Math.min(this.minValue, other.minValue), Math.max(this.maxValue, other.maxValue));
    }

    public float screenX(double tick) {
        return (float) (this.x + (tick - this.minTick) / (this.maxTick - this.minTick) * this.w);
    }

    public float screenY(double value) {
        return (float) (this.y + this.h - (value - this.minValue) / (this.maxValue - this.minValue) * this.h);
    }

    public double tickAt(float screenX) {
        return this.minTick + (screenX - this.x) / this.w * (this.maxTick - this.minTick);
    }

    public double valueAt(float screenY) {
        return this.minValue + (this.y + this.h - screenY) / this.h * (this.maxValue - this.minValue);
    }

    /** How much value one vertical pixel is worth. */
    public double valuePerPixel() {
        return (this.maxValue - this.minValue) / this.h;
    }

    public double ticksPerPixel() {
        return (this.maxTick - this.minTick) / this.w;
    }
}
