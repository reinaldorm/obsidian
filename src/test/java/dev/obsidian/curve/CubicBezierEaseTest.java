package dev.obsidian.curve;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class CubicBezierEaseTest {

    private static final double TOLERANCE = 1e-5;

    @Test
    void endpointsAreExactAndInputIsClamped() {
        for (EasePreset preset : EasePreset.values()) {
            CubicBezierEase c = preset.curve();
            assertEquals(0, c.apply(0), preset.name());
            assertEquals(1, c.apply(1), preset.name());
            assertEquals(0, c.apply(-0.5), preset.name());
            assertEquals(1, c.apply(1.5), preset.name());
            assertEquals(0, c.apply(Double.NaN), preset.name());
        }
    }

    @Test
    void linearIsIdentity() {
        for (double t = 0; t <= 1; t += 0.05) {
            assertEquals(t, CubicBezierEase.LINEAR.apply(t), 1e-12);
        }
        assertTrue(CubicBezierEase.LINEAR.isLinear());
        assertTrue(new CubicBezierEase(0.3, 0.3, 0.7, 0.7).isLinear());
        assertFalse(EasePreset.EASE.curve().isLinear());
    }

    @Test
    void matchesCssEaseReferenceValue() {
        // Browsers evaluate cubic-bezier(0.25, 0.1, 0.25, 1) at 50% to ~0.8024.
        assertEquals(0.8024033877, EasePreset.EASE.curve().apply(0.5), TOLERANCE);
    }

    @Test
    void solverAgreesWithPointsOnTheCurve() {
        Random random = new Random(1129);
        for (int n = 0; n < 200; n++) {
            CubicBezierEase c = new CubicBezierEase(random.nextDouble(), random.nextDouble() * 4 - 1.5,
                random.nextDouble(), random.nextDouble() * 4 - 1.5);
            for (CubicBezierEase.Point p : c.points(40)) {
                assertEquals(p.y(), c.apply(p.x()), 1e-4, c.toString() + " at x=" + p.x());
            }
        }
    }

    @Test
    void solverHandlesExtremeHandles() {
        CubicBezierEase steep = new CubicBezierEase(1, 0, 1, 0);   // flat, then a jump at the end
        CubicBezierEase early = new CubicBezierEase(0, 1, 0, 1);   // jump at the start, then flat
        for (CubicBezierEase.Point p : steep.points(50)) {
            assertEquals(p.y(), steep.apply(p.x()), 1e-3);
        }
        for (CubicBezierEase.Point p : early.points(50)) {
            assertEquals(p.y(), early.apply(p.x()), 1e-3);
        }
    }

    @Test
    void nonOvershootingPresetsAreMonotonic() {
        for (EasePreset preset : EasePreset.values()) {
            if (preset.curve().overshoots()) {
                continue;
            }
            double previous = 0;
            for (int i = 1; i <= 200; i++) {
                double y = preset.curve().apply(i / 200.0);
                assertTrue(y >= previous - 1e-9, preset.name() + " decreased at " + i);
                assertTrue(y >= 0 && y <= 1, preset.name() + " left [0, 1]");
                previous = y;
            }
        }
    }

    @Test
    void inAndOutPresetsMirrorEachOther() {
        EasePreset[][] pairs = {
            {EasePreset.SINE_IN, EasePreset.SINE_OUT},
            {EasePreset.CUBIC_IN, EasePreset.CUBIC_OUT},
            {EasePreset.QUINT_IN, EasePreset.QUINT_OUT},
            {EasePreset.EXPO_IN, EasePreset.EXPO_OUT},
            {EasePreset.BACK_IN, EasePreset.BACK_OUT},
        };
        for (EasePreset[] pair : pairs) {
            for (double t = 0; t <= 1; t += 0.05) {
                assertEquals(pair[0].curve().apply(t), 1 - pair[1].curve().apply(1 - t), TOLERANCE, pair[0].name());
            }
        }
    }

    @Test
    void inOutPresetsAreSymmetric() {
        for (EasePreset preset : List.of(EasePreset.SINE_IN_OUT, EasePreset.CUBIC_IN_OUT, EasePreset.QUINT_IN_OUT,
            EasePreset.EXPO_IN_OUT, EasePreset.BACK_IN_OUT)) {
            for (double t = 0; t <= 1; t += 0.05) {
                assertEquals(1, preset.curve().apply(t) + preset.curve().apply(1 - t), TOLERANCE, preset.name());
            }
            assertEquals(0.5, preset.curve().apply(0.5), TOLERANCE, preset.name());
        }
    }

    @Test
    void overshootDetection() {
        assertTrue(EasePreset.BACK_IN.curve().overshoots());
        assertTrue(EasePreset.BACK_OUT.curve().overshoots());
        assertTrue(EasePreset.BACK_IN_OUT.curve().overshoots());
        for (EasePreset preset : EasePreset.values()) {
            if (preset.family() != EasePreset.Family.BACK) {
                assertFalse(preset.curve().overshoots(), preset.name());
            }
        }
        double maxOut = 0;
        double minIn = 0;
        for (int i = 0; i <= 100; i++) {
            maxOut = Math.max(maxOut, EasePreset.BACK_OUT.curve().apply(i / 100.0));
            minIn = Math.min(minIn, EasePreset.BACK_IN.curve().apply(i / 100.0));
        }
        assertTrue(maxOut > 1.05);
        assertTrue(minIn < -0.05);
    }

    @Test
    void validationRejectsBadCurves() {
        assertThrows(IllegalArgumentException.class, () -> new CubicBezierEase(-0.1, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new CubicBezierEase(0, 0, 1.1, 1));
        assertThrows(IllegalArgumentException.class, () -> new CubicBezierEase(Double.NaN, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new CubicBezierEase(0, Double.POSITIVE_INFINITY, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new CubicBezierEase(0.5, 6, 0.5, 1));
        assertThrows(IllegalArgumentException.class, () -> CubicBezierEase.fromArray(new double[]{0, 0, 1}));
        assertThrows(IllegalArgumentException.class, () -> CubicBezierEase.fromArray(null));
        assertDoesNotThrow(() -> new CubicBezierEase(0, -5, 1, 5));
    }

    @Test
    void arrayRoundTrip() {
        CubicBezierEase c = new CubicBezierEase(0.1, -0.4, 0.9, 1.3);
        assertEquals(c, CubicBezierEase.fromArray(c.toArray()));
        assertArrayEquals(new double[]{0.1, -0.4, 0.9, 1.3}, c.toArray());
    }

    @Test
    void draggingHandlesClampsToValidRange() {
        CubicBezierEase c = CubicBezierEase.LINEAR.withHandle(1, -0.3, 9).withHandle(2, 1.4, -9);
        assertEquals(new CubicBezierEase(0, 5, 1, -5), c);
        assertThrows(IllegalArgumentException.class, () -> CubicBezierEase.LINEAR.withHandle(3, 0.5, 0.5));
    }

    @Test
    void pointsSpanTheWholeCurve() {
        List<CubicBezierEase.Point> points = EasePreset.EASE.curve().points(32);
        assertEquals(33, points.size());
        assertEquals(new CubicBezierEase.Point(0, 0), points.get(0));
        assertEquals(1, points.get(32).x(), 1e-12);
        assertEquals(1, points.get(32).y(), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> EasePreset.EASE.curve().points(0));
    }

    @Test
    void shapePicksTheClosestFlashbackPreset() {
        assertEquals(CubicBezierEase.Shape.LINEAR, CubicBezierEase.LINEAR.shape());
        assertEquals(CubicBezierEase.Shape.EASE_IN, EasePreset.CUBIC_IN.curve().shape());
        assertEquals(CubicBezierEase.Shape.EASE_OUT, EasePreset.CUBIC_OUT.curve().shape());
        assertEquals(CubicBezierEase.Shape.EASE_IN_OUT, EasePreset.CUBIC_IN_OUT.curve().shape());
        assertEquals(CubicBezierEase.Shape.EASE_IN_OUT, EasePreset.EASE.curve().shape());
        assertEquals(CubicBezierEase.Shape.EASE_OUT, EasePreset.BACK_OUT.curve().shape());
        assertEquals(CubicBezierEase.Shape.EASE_IN, EasePreset.BACK_IN.curve().shape());
    }

    @Test
    void presetMatching() {
        for (EasePreset preset : EasePreset.values()) {
            assertEquals(preset, EasePreset.match(preset.curve()));
            assertEquals(preset, EasePreset.match(CubicBezierEase.fromArray(preset.curve().toArray())));
        }
        assertNull(EasePreset.match(new CubicBezierEase(0.2, 0.7, 0.4, 0.9)));
    }
}
