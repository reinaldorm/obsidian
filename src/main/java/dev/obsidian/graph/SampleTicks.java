package dev.obsidian.graph;

import java.util.Arrays;

/** Where to evaluate a track's curve for drawing. */
public final class SampleTicks {

    /** Offset before each keyframe that catches a Hold step (the value jumps exactly at the keyframe). */
    public static final double BEFORE_KEY = 1e-3;

    private SampleTicks() {
    }

    /**
     * Ticks covering the part of {@code [firstKey, lastKey]} that is visible in {@code [visibleMin, visibleMax]}: about
     * {@code samples} evenly spaced ticks, plus every visible keyframe tick and a tick just before it, sorted, without
     * duplicates. Empty when the keyframes are off screen.
     */
    public static double[] of(int[] keyTicks, double visibleMin, double visibleMax, int samples) {
        if (keyTicks.length == 0 || !(visibleMax > visibleMin)) {
            return new double[0];
        }
        int first = Arrays.stream(keyTicks).min().getAsInt();
        int last = Arrays.stream(keyTicks).max().getAsInt();
        double lo = Math.max(first, visibleMin);
        double hi = Math.min(last, visibleMax);
        if (lo > hi) {
            return new double[0];
        }
        int n = Math.max(1, samples);
        double[] out = new double[n + 1 + keyTicks.length * 2];
        int count = 0;
        for (int i = 0; i <= n; i++) {
            out[count++] = lo + (hi - lo) * i / n;
        }
        for (int key : keyTicks) {
            if (key >= lo && key <= hi) {
                out[count++] = key;
                if (key - BEFORE_KEY >= lo) {
                    out[count++] = key - BEFORE_KEY;
                }
            }
        }
        double[] sorted = Arrays.copyOf(out, count);
        Arrays.sort(sorted);
        int unique = 0;
        for (int i = 0; i < sorted.length; i++) {
            if (unique == 0 || sorted[i] - sorted[unique - 1] > 1e-9) {
                sorted[unique++] = sorted[i];
            }
        }
        return Arrays.copyOf(sorted, unique);
    }
}
