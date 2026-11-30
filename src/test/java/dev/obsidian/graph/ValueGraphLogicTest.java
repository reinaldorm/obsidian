package dev.obsidian.graph;

import dev.obsidian.curve.CubicBezierEase;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValueGraphLogicTest {

    @Test
    void viewMapsTicksAndValuesBothWays() {
        ValueGraphView view = new ValueGraphView(10, 20, 200, 100, 0, 100, -1, 1);
        assertEquals(10, view.screenX(0), 1e-4);
        assertEquals(210, view.screenX(100), 1e-4);
        assertEquals(120, view.screenY(-1), 1e-4);
        assertEquals(20, view.screenY(1), 1e-4);
        assertEquals(50, view.tickAt(view.screenX(50)), 1e-4);
        assertEquals(0.25, view.valueAt(view.screenY(0.25)), 1e-4);
        assertEquals(0.02, view.valuePerPixel(), 1e-9);
    }

    @Test
    void fitPadsRangeAndOpensFlatValues() {
        ValueGraphView view = ValueGraphView.fit(0, 0, 100, 100, 0, 10, 0, 10);
        assertEquals(-1.2, view.minValue(), 1e-9);
        assertEquals(11.2, view.maxValue(), 1e-9);
        ValueGraphView flat = ValueGraphView.fit(0, 0, 100, 100, 0, 10, 70, 70);
        assertTrue(flat.minValue() < 70 && flat.maxValue() > 70);
        assertEquals(70, (flat.minValue() + flat.maxValue()) / 2, 1e-9);
        ValueGraphView broken = ValueGraphView.fit(0, 0, 100, 100, 5, 5, Double.NaN, 1);
        assertTrue(broken.maxTick() > broken.minTick());
    }

    @Test
    void includingKeepsTheLargerRange() {
        ValueGraphView a = new ValueGraphView(0, 0, 10, 10, 0, 1, 0, 1);
        ValueGraphView b = new ValueGraphView(5, 5, 20, 20, 0, 1, -2, 0.5);
        ValueGraphView c = b.including(a);
        assertEquals(-2, c.minValue());
        assertEquals(1, c.maxValue());
        assertEquals(20, c.w());
    }

    @Test
    void niceStepsUseOneTwoFive() {
        assertEquals(1, GridSteps.nice(10, 10), 1e-9);
        assertEquals(2, GridSteps.nice(10, 5), 1e-9);
        assertEquals(5, GridSteps.nice(20, 4), 1e-9);
        assertEquals(0.05, GridSteps.nice(0.2, 4), 1e-9);
        assertEquals(1, GridSteps.nice(0, 4));
        assertEquals(0, GridSteps.decimals(5));
        assertEquals(2, GridSteps.decimals(0.05));
        assertEquals(1, GridSteps.decimals(0.1));
    }

    @Test
    void rulerStepsAndLabels() {
        assertEquals(20, GridSteps.ticks(200, 10));
        assertEquals(1, GridSteps.ticks(3, 10));
        assertEquals("0s", GridSteps.timeLabel(0));
        assertEquals("4s", GridSteps.timeLabel(80));
        assertEquals("1.5s", GridSteps.timeLabel(30));
        assertEquals("0.05s", GridSteps.timeLabel(1));
        assertEquals("1:05", GridSteps.timeLabel(1300));
    }

    @Test
    void handlesMapEaseToValueSpaceAndBack() {
        CubicBezierEase ease = new CubicBezierEase(0.25, 0.1, 0.75, 0.9);
        double[] h = SegmentHandles.positions(10, 100, 30, 200, ease);
        assertArrayEquals(new double[] {15, 110, 25, 190}, h, 1e-9);
        CubicBezierEase back = SegmentHandles.moved(ease, 1, 10, 100, 30, 200, h[0], h[1]);
        assertEquals(ease.x1(), back.x1(), 1e-9);
        assertEquals(ease.y1(), back.y1(), 1e-9);
        CubicBezierEase moved = SegmentHandles.moved(ease, 2, 10, 100, 30, 200, 20, 150);
        assertEquals(0.5, moved.x2(), 1e-9);
        assertEquals(0.5, moved.y2(), 1e-9);
        assertEquals(ease.x1(), moved.x1());
    }

    @Test
    void handlesWorkOnFallingSegmentsAndClampTime() {
        CubicBezierEase ease = CubicBezierEase.LINEAR;
        CubicBezierEase moved = SegmentHandles.moved(ease, 1, 0, 10, 10, 0, 50, 5);
        assertEquals(1, moved.x1(), 1e-9);
        assertEquals(0.5, moved.y1(), 1e-9);
        CubicBezierEase early = SegmentHandles.moved(ease, 1, 0, 10, 10, 0, -5, 10);
        assertEquals(0, early.x1(), 1e-9);
        assertEquals(0, early.y1(), 1e-9);
    }

    @Test
    void flatSegmentHandlesOnlyMoveInTime() {
        CubicBezierEase ease = new CubicBezierEase(0.3, 0.2, 0.7, 0.8);
        assertTrue(SegmentHandles.isFlat(5, 5));
        CubicBezierEase moved = SegmentHandles.moved(ease, 1, 0, 5, 10, 5, 5, 99);
        assertEquals(0.5, moved.x1(), 1e-9);
        assertEquals(0.2, moved.y1(), 1e-9);
    }

    @Test
    void samplesCoverVisibleKeyframesAndHoldSteps() {
        double[] ticks = SampleTicks.of(new int[] {10, 20, 40}, 0, 100, 3);
        assertEquals(10, ticks[0], 1e-9);
        assertEquals(40, ticks[ticks.length - 1], 1e-9);
        for (int i = 1; i < ticks.length; i++) {
            assertTrue(ticks[i] > ticks[i - 1]);
        }
        assertTrue(contains(ticks, 20));
        assertTrue(contains(ticks, 20 - SampleTicks.BEFORE_KEY));
        assertTrue(contains(ticks, 40 - SampleTicks.BEFORE_KEY));

        double[] clipped = SampleTicks.of(new int[] {10, 40}, 20, 30, 2);
        assertArrayEquals(new double[] {20, 25, 30}, clipped, 1e-9);
        assertEquals(0, SampleTicks.of(new int[] {10, 20}, 30, 50, 10).length);
        assertEquals(0, SampleTicks.of(new int[0], 0, 50, 10).length);
        assertArrayEquals(new double[] {5}, SampleTicks.of(new int[] {5}, 0, 50, 10), 1e-9);
    }

    @Test
    void rangesNormalizeAndScale() {
        ValueRange range = ValueRange.EMPTY.with(10).with(30).with(Double.NaN);
        assertEquals(new ValueRange(10, 30), range);
        assertEquals(0.5, range.normalize(20), 1e-9);
        assertEquals(25, range.denormalize(0.75), 1e-9);
        assertEquals(4, range.scaleDelta(0.2), 1e-9);
        ValueRange flat = new ValueRange(7, 7);
        assertEquals(0.5, flat.normalize(7));
        assertEquals(7.25, flat.denormalize(0.75), 1e-9);
        assertEquals(new ValueRange(-1, 30), range.union(new ValueRange(-1, 2)));
        assertEquals(range, ValueRange.EMPTY.union(range));
        assertTrue(ValueRange.EMPTY.isEmpty());
    }

    @Test
    void dragDeltasFollowTheAxis() {
        ValueRange range = new ValueRange(0, 200);
        assertEquals(5, GraphEdit.valueDelta(10, 0.5, range, false), 1e-9);
        assertEquals(10, GraphEdit.valueDelta(10, 0.005, range, true), 1e-9);
        assertEquals(-0.05, GraphEdit.valueDelta(-10, 0.005, new ValueRange(3, 3), true), 1e-9);
    }

    @Test
    void boxSelectionAcceptsAnyCornerOrder() {
        assertTrue(GraphEdit.inBox(5, 5, 10, 10, 0, 0));
        assertTrue(GraphEdit.inBox(0, 10, 0, 0, 10, 10));
        assertTrue(!GraphEdit.inBox(11, 5, 0, 0, 10, 10));
    }

    private static boolean contains(double[] values, double v) {
        for (double value : values) {
            if (Math.abs(value - v) < 1e-9) {
                return true;
            }
        }
        return false;
    }
}
