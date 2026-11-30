package dev.obsidian.curve;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CurveGraphViewTest {

    @Test
    void plainRangeCoversZeroToOneWithMargin() {
        CurveGraphView view = CurveGraphView.fit(100, 50, 400, 300, null);
        assertTrue(view.minY() < 0 && view.maxY() > 1);
        assertEquals(-0.12, view.minY(), 1e-9);
        assertEquals(1.12, view.maxY(), 1e-9);
    }

    @Test
    void rangeStretchesForOvershootAndHandles() {
        CurveGraphView view = CurveGraphView.fit(0, 0, 200, 200, EasePreset.BACK_IN_OUT.curve()); // y -0.6 .. 1.6
        assertTrue(view.minY() < -0.6);
        assertTrue(view.maxY() > 1.6);
    }

    @Test
    void screenAndCurveSpaceRoundTrip() {
        CurveGraphView view = CurveGraphView.fit(37, 12, 321, 177, EasePreset.BACK_OUT.curve());
        for (double x = -0.05; x <= 1.05; x += 0.1) {
            for (double y = -0.5; y <= 1.5; y += 0.25) {
                assertEquals(x, view.curveX(view.screenX(x)), 1e-4);
                assertEquals(y, view.curveY(view.screenY(y)), 1e-4);
            }
        }
    }

    @Test
    void axesPointTheRightWay() {
        CurveGraphView view = CurveGraphView.fit(0, 0, 200, 100, null);
        assertTrue(view.screenX(1) > view.screenX(0));
        assertTrue(view.screenY(1) < view.screenY(0)); // up is higher progress
        assertTrue(view.screenX(0) > 0 && view.screenX(1) < 200);
        assertTrue(view.screenY(0) < 100 && view.screenY(1) > 0);
    }

    @Test
    void includingNeverShrinks() {
        CurveGraphView wide = CurveGraphView.fit(0, 0, 10, 10, EasePreset.BACK_IN_OUT.curve());
        CurveGraphView narrow = CurveGraphView.fit(0, 0, 10, 10, CubicBezierEase.LINEAR);
        CurveGraphView merged = narrow.including(wide);
        assertEquals(wide.minY(), merged.minY(), 1e-12);
        assertEquals(wide.maxY(), merged.maxY(), 1e-12);
    }

    @Test
    void startingCurveFollowsFlashbackSides() {
        assertEquals(CubicBezierEase.LINEAR, StartingCurve.fromSides("LINEAR", "LINEAR"));
        assertEquals(EasePreset.CUBIC_IN.curve(), StartingCurve.fromSides("EASE", "LINEAR"));
        assertEquals(EasePreset.CUBIC_OUT.curve(), StartingCurve.fromSides("LINEAR", "EASE"));
        assertEquals(EasePreset.CUBIC_IN_OUT.curve(), StartingCurve.fromSides("EASE", "EASE"));
        assertEquals(EasePreset.SINE_IN_OUT.curve(), StartingCurve.fromSides("SMOOTH", "SMOOTH"));
        assertEquals(EasePreset.SINE_IN_OUT.curve(), StartingCurve.fromSides("HERMITE", "LINEAR"));
        assertEquals(CubicBezierEase.LINEAR, StartingCurve.fromSides("HOLD", "HOLD"));
    }
}
