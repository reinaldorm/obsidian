package dev.obsidian.channel;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelLogicTest {

    @Test
    void nullMaskMeansEveryChannel() {
        assertTrue(ChannelMask.isKeyed(null, "x"));
        assertTrue(ChannelMask.isKeyed(Set.of("x"), "x"));
        assertFalse(ChannelMask.isKeyed(Set.of("y"), "x"));
        assertNull(ChannelMask.with(null, "x"));
        Set<String> xy = ChannelMask.of(List.of("y", "x"));
        assertEquals(List.of("x", "y"), List.copyOf(xy));
        assertSame(xy, ChannelMask.with(xy, "x"));
        assertEquals(Set.of("x", "y", "z"), ChannelMask.with(xy, "z"));
        assertEquals(Set.of("y", "z"), ChannelMask.without(null, List.of("x", "y", "z"), "x"));
        assertEquals(Set.of(), ChannelMask.without(Set.of("x"), List.of("x", "y"), "x"));
    }

    @Test
    void differsUsesRelativeTolerance() {
        assertFalse(ChannelValues.differs(1, 1.00001));
        assertTrue(ChannelValues.differs(1, 1.01));
        assertFalse(ChannelValues.differs(10000, 10000.5));
        assertTrue(ChannelValues.differs(0, 0.001));
        assertFalse(ChannelValues.differs(Double.NaN, 1));
    }

    /** x keyed at 0 and 20 (linear 0 -> 20); y keyed everywhere. Keyframe at 10 has only y keyed. */
    private static ChannelValues.TrackModel model(double storedX10) {
        int[] ticks = {0, 10, 20};
        List<Set<String>> keyed = List.of(Set.of("x", "y"), Set.of("y"), Set.of("x", "y"));
        Map<String, double[]> stored = Map.of("x", new double[] {0, storedX10, 20}, "y", new double[] {5, 6, 7});
        return new ChannelValues.TrackModel() {
            public int[] ticks() {
                return ticks;
            }

            public Set<String> keyed(int index) {
                return keyed.get(index);
            }

            public double stored(int index, String channel) {
                return stored.get(channel)[index];
            }

            public double evaluate(String channel, int tick) {
                return "x".equals(channel) ? tick : Double.NaN;
            }
        };
    }

    @Test
    void rebakeRewritesOnlyStaleUnkeyedValues() {
        List<ChannelValues.Fix> fixes = ChannelValues.rebake(model(3), List.of("x", "y"));
        assertEquals(List.of(new ChannelValues.Fix(1, "x", 10)), fixes);
        assertTrue(ChannelValues.rebake(model(10), List.of("x", "y")).isEmpty());
    }

    @Test
    void rebakeSkipsLinkedKeyframesAndChannelsWithoutKeys() {
        ChannelValues.TrackModel linked = new ChannelValues.TrackModel() {
            public int[] ticks() {
                return new int[] {0};
            }

            public Set<String> keyed(int index) {
                return null;
            }

            public double stored(int index, String channel) {
                return 99;
            }

            public double evaluate(String channel, int tick) {
                return 0;
            }
        };
        assertTrue(ChannelValues.rebake(linked, List.of("x")).isEmpty());
        // y has no keys at all in this model's evaluate (NaN): never rewritten
        assertTrue(ChannelValues.rebake(model(10), List.of("y", "x")).isEmpty());
    }

    @Test
    void editedUnkeyedChannelsBecomeKeyed() {
        List<String> channels = List.of("x", "y", "yaw");
        List<String> edited = ChannelValues.editedUnkeyed(Set.of("x"), channels,
            new double[] {1, 2, 30}, new double[] {5, 2, 45});
        assertEquals(List.of("yaw"), edited); // x is keyed already, y unchanged
    }

    @Test
    void partialMask() {
        List<String> all = List.of("x", "y", "z");
        assertFalse(ChannelMask.isPartial(null, all), "no mark = every channel keyed");
        assertFalse(ChannelMask.isPartial(Set.of("x", "y", "z"), all));
        assertTrue(ChannelMask.isPartial(Set.of("x"), all));
        assertTrue(ChannelMask.isPartial(Set.of(), all));
        assertFalse(ChannelMask.isPartial(Set.of(), List.of()));
    }
}
