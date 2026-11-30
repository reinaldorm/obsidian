package dev.obsidian.graph;

import dev.obsidian.curve.CubicBezierEase;

/**
 * Converts a segment's timing curve to and from tangent handles in value space (After Effects-style value graph).
 *
 * <p>A segment from {@code (t0, v0)} to {@code (t1, v1)} with ease {@code e} plots {@code v0 + (v1 - v0) * e(p)}, so
 * the ease's handle {@code (x, y)} sits at {@code (t0 + x (t1 - t0), v0 + y (v1 - v0))}. Dragging a handle in value
 * space maps straight back to the ease. On a flat segment ({@code v0 == v1}) the handle can only move in time.
 */
public final class SegmentHandles {

    private SegmentHandles() {
    }

    /** {@code {h1Tick, h1Value, h2Tick, h2Value}}: the outgoing (1) and incoming (2) handle positions. */
    public static double[] positions(double t0, double v0, double t1, double v1, CubicBezierEase ease) {
        double dt = t1 - t0;
        double dv = v1 - v0;
        return new double[] {
            t0 + ease.x1() * dt, v0 + ease.y1() * dv,
            t0 + ease.x2() * dt, v0 + ease.y2() * dv,
        };
    }

    public static boolean isFlat(double v0, double v1) {
        return Math.abs(v1 - v0) < 1e-9 * Math.max(1, Math.max(Math.abs(v0), Math.abs(v1)));
    }

    /** The ease after moving handle {@code index} (1 or 2) to {@code (tick, value)}; time is clamped to the segment. */
    public static CubicBezierEase moved(CubicBezierEase ease, int index, double t0, double v0, double t1, double v1,
                                        double tick, double value) {
        double x = t1 > t0 ? (tick - t0) / (t1 - t0) : (index == 1 ? ease.x1() : ease.x2());
        double y = isFlat(v0, v1) ? (index == 1 ? ease.y1() : ease.y2()) : (value - v0) / (v1 - v0);
        return ease.withHandle(index, x, y);
    }
}
