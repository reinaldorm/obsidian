package dev.obsidian.curve;

import java.util.ArrayList;
import java.util.List;

/**
 * A timing curve, like CSS {@code cubic-bezier(x1, y1, x2, y2)}: maps linear progress through a segment (time,
 * 0 to 1) to eased progress (how far between the two keyframe values). The curve runs from (0, 0) to (1, 1) with two
 * control points. {@code x1}/{@code x2} must stay in [0, 1] so time never runs backwards; {@code y1}/{@code y2} may
 * leave [0, 1], which makes the motion overshoot (e.g. "back" eases).
 *
 * <p>Pure and immutable; see {@code docs/curves-plan.md} (PR A).
 */
public record CubicBezierEase(double x1, double y1, double x2, double y2) {

    /** Control-point Y values beyond this are rejected as nonsensical. */
    public static final double MAX_ABS_Y = 5.0;

    public static final CubicBezierEase LINEAR = new CubicBezierEase(0, 0, 1, 1);

    private static final double EPSILON = 1e-7;
    private static final int NEWTON_ITERATIONS = 8;
    private static final int BISECTION_ITERATIONS = 60;

    public CubicBezierEase {
        if (!Double.isFinite(x1) || !Double.isFinite(y1) || !Double.isFinite(x2) || !Double.isFinite(y2)) {
            throw new IllegalArgumentException("Curve values must be finite numbers");
        }
        if (x1 < 0 || x1 > 1 || x2 < 0 || x2 > 1) {
            throw new IllegalArgumentException("Control point times (x1, x2) must be between 0 and 1");
        }
        if (Math.abs(y1) > MAX_ABS_Y || Math.abs(y2) > MAX_ABS_Y) {
            throw new IllegalArgumentException("Control point values (y1, y2) must be between -" + MAX_ABS_Y + " and " + MAX_ABS_Y);
        }
    }

    /** Builds a curve from {@code [x1, y1, x2, y2]}, validating it. */
    public static CubicBezierEase fromArray(double[] values) {
        if (values == null || values.length != 4) {
            throw new IllegalArgumentException("A curve needs exactly 4 values: x1, y1, x2, y2");
        }
        return new CubicBezierEase(values[0], values[1], values[2], values[3]);
    }

    /** {@code [x1, y1, x2, y2]}, the form used for saving. */
    public double[] toArray() {
        return new double[]{this.x1, this.y1, this.x2, this.y2};
    }

    /** The same curve with one control point moved, clamped to the valid range (for dragging handles). */
    public CubicBezierEase withHandle(int handle, double x, double y) {
        double cx = clamp(x, 0, 1);
        double cy = clamp(y, -MAX_ABS_Y, MAX_ABS_Y);
        return switch (handle) {
            case 1 -> new CubicBezierEase(cx, cy, this.x2, this.y2);
            case 2 -> new CubicBezierEase(this.x1, this.y1, cx, cy);
            default -> throw new IllegalArgumentException("Handle must be 1 or 2");
        };
    }

    public boolean isLinear() {
        return Math.abs(this.x1 - this.y1) < EPSILON && Math.abs(this.x2 - this.y2) < EPSILON;
    }

    /**
     * Eased progress for linear progress {@code t}. {@code t} is clamped to [0, 1]; the endpoints map exactly to
     * 0 and 1. The result may leave [0, 1] for overshooting curves.
     */
    public double apply(double t) {
        if (!(t > 0)) {
            return 0;
        }
        if (t >= 1) {
            return 1;
        }
        if (this.isLinear()) {
            return t;
        }
        return bezier(this.y1, this.y2, this.solveParameter(t));
    }

    /** Whether the curve goes below 0 or above 1 anywhere (motion passes beyond a keyframe value). */
    public boolean overshoots() {
        if (this.y1 >= 0 && this.y1 <= 1 && this.y2 >= 0 && this.y2 <= 1) {
            return false; // the curve stays inside the hull of its control points
        }
        for (int i = 1; i < 256; i++) {
            double y = bezier(this.y1, this.y2, i / 256.0);
            if (y < -1e-6 || y > 1 + 1e-6) {
                return true;
            }
        }
        return false;
    }

    /**
     * Points along the curve for drawing, {@code segments + 1} of them from (0, 0) to (1, 1), spaced evenly along
     * the curve's parameter so tight bends get enough points.
     */
    public List<Point> points(int segments) {
        if (segments < 1) {
            throw new IllegalArgumentException("Need at least one segment");
        }
        List<Point> points = new ArrayList<>(segments + 1);
        for (int i = 0; i <= segments; i++) {
            double s = (double) i / segments;
            points.add(new Point(bezier(this.x1, this.x2, s), bezier(this.y1, this.y2, s)));
        }
        return points;
    }

    /**
     * Rough shape of the curve, used to pick the closest Flashback preset as a fallback when Obsidian isn't
     * installed: an end is "eased" when the curve starts (or finishes) slower than linear.
     */
    public Shape shape() {
        boolean easedIn = startSlope() < 1 - 1e-6;
        boolean easedOut = endSlope() < 1 - 1e-6;
        if (easedIn && easedOut) {
            return Shape.EASE_IN_OUT;
        }
        if (easedIn) {
            return Shape.EASE_IN;
        }
        if (easedOut) {
            return Shape.EASE_OUT;
        }
        return Shape.LINEAR;
    }

    /** Slope of the curve at t = 0 (dy/dx). */
    public double startSlope() {
        if (this.x1 > EPSILON) {
            return this.y1 / this.x1;
        }
        // First control point on the y axis: the tangent follows the second one.
        return this.x2 > EPSILON ? this.y2 / this.x2 : Double.POSITIVE_INFINITY;
    }

    /** Slope of the curve at t = 1 (dy/dx). */
    public double endSlope() {
        if (this.x2 < 1 - EPSILON) {
            return (1 - this.y2) / (1 - this.x2);
        }
        return this.x1 < 1 - EPSILON ? (1 - this.y1) / (1 - this.x1) : Double.POSITIVE_INFINITY;
    }

    @Override
    public String toString() {
        return "cubic-bezier(" + this.x1 + ", " + this.y1 + ", " + this.x2 + ", " + this.y2 + ")";
    }

    /** Finds the curve parameter s with x(s) = t: Newton's method, falling back to bisection. */
    private double solveParameter(double t) {
        double s = t;
        for (int i = 0; i < NEWTON_ITERATIONS; i++) {
            double error = bezier(this.x1, this.x2, s) - t;
            if (Math.abs(error) < EPSILON) {
                return s;
            }
            double slope = derivative(this.x1, this.x2, s);
            if (Math.abs(slope) < 1e-9) {
                break;
            }
            s -= error / slope;
            if (s < 0 || s > 1) {
                break;
            }
        }
        // x(s) is monotonic because x1, x2 are in [0, 1], so bisection always converges.
        double low = 0;
        double high = 1;
        s = t;
        for (int i = 0; i < BISECTION_ITERATIONS; i++) {
            double x = bezier(this.x1, this.x2, s);
            if (Math.abs(x - t) < EPSILON) {
                return s;
            }
            if (x < t) {
                low = s;
            } else {
                high = s;
            }
            s = (low + high) / 2;
        }
        return s;
    }

    /** One coordinate of the cubic Bezier from 0 to 1 with control values a, b, at parameter s. */
    private static double bezier(double a, double b, double s) {
        double inv = 1 - s;
        return 3 * inv * inv * s * a + 3 * inv * s * s * b + s * s * s;
    }

    private static double derivative(double a, double b, double s) {
        double inv = 1 - s;
        return 3 * inv * inv * a + 6 * inv * s * (b - a) + 3 * s * s * (1 - b);
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    /** A point on the curve: x = time through the segment, y = eased progress. */
    public record Point(double x, double y) {
    }

    /** Coarse shape, matching Flashback's built-in timing presets. */
    public enum Shape {
        LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT
    }
}
