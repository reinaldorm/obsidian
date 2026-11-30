package dev.obsidian.graph;

/** Min/max of a channel's values, and the 0-1 mapping used when channels are normalized. */
public record ValueRange(double min, double max) {

    public static final ValueRange EMPTY = new ValueRange(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);

    public boolean isEmpty() {
        return this.min > this.max;
    }

    public ValueRange with(double value) {
        if (!Double.isFinite(value)) {
            return this;
        }
        return new ValueRange(Math.min(this.min, value), Math.max(this.max, value));
    }

    public ValueRange union(ValueRange other) {
        if (other.isEmpty()) {
            return this;
        }
        if (this.isEmpty()) {
            return other;
        }
        return new ValueRange(Math.min(this.min, other.min), Math.max(this.max, other.max));
    }

    /** {@code value} mapped so {@code min} is 0 and {@code max} is 1; a flat range maps everything to 0.5. */
    public double normalize(double value) {
        double span = this.max - this.min;
        if (this.isEmpty() || span < 1e-12) {
            return 0.5;
        }
        return (value - this.min) / span;
    }

    /** Inverse of {@link #normalize}; a flat range maps a change of 1 to a change of 1. */
    public double denormalize(double normalized) {
        double span = this.max - this.min;
        if (this.isEmpty()) {
            return normalized;
        }
        if (span < 1e-12) {
            return this.min + (normalized - 0.5);
        }
        return this.min + normalized * span;
    }

    /** Value change matching a normalized change of {@code delta}. */
    public double scaleDelta(double delta) {
        double span = this.max - this.min;
        return this.isEmpty() || span < 1e-12 ? delta : delta * span;
    }
}
