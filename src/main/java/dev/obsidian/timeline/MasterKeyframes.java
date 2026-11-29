package dev.obsidian.timeline;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import java.util.function.IntToDoubleFunction;

/**
 * Master keyframes: one per tick that has at least one keyframe on any track (enabled, disabled or hidden). A master
 * is never stored; it is derived from the keyframes every frame, so it always matches what is on the timeline:
 * moving some keyframes off a tick leaves the master there as long as one keyframe remains, and the moved keyframes
 * get their own master at the tick they land on.
 */
public final class MasterKeyframes {

    private MasterKeyframes() {
    }

    /** Distinct ticks that hold at least one keyframe, ascending. {@code tracks} holds each track's keyframe ticks. */
    public static int[] masterTicks(List<? extends Collection<Integer>> tracks) {
        TreeSet<Integer> ticks = new TreeSet<>();
        for (Collection<Integer> track : tracks) {
            ticks.addAll(track);
        }
        return ticks.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Indices of the tracks that have a keyframe exactly at {@code tick}. */
    public static List<Integer> tracksAt(int tick, List<? extends Collection<Integer>> tracks) {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < tracks.size(); i++) {
            if (tracks.get(i).contains(tick)) {
                result.add(i);
            }
        }
        return result;
    }

    /**
     * The master under the mouse: the tick whose position is closest to {@code mouseX}, within {@code radius}.
     * Returns -1 when none is close enough.
     */
    public static int hitTest(int[] ticks, IntToDoubleFunction tickToX, double mouseX, double radius) {
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (int tick : ticks) {
            double distance = Math.abs(tickToX.applyAsDouble(tick) - mouseX);
            if (distance <= radius && distance < bestDistance) {
                best = tick;
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * Per-frame collector of where keyframes are drawn, using their live (possibly dragged) ticks, so masters follow
     * keyframes while they move. A master counts as selected when every keyframe drawn at its tick is selected.
     */
    public static final class Frame {
        private final TreeSet<Integer> all = new TreeSet<>();
        private final TreeSet<Integer> withUnselected = new TreeSet<>();

        public void clear() {
            this.all.clear();
            this.withUnselected.clear();
        }

        public void add(int tick, boolean selected) {
            this.all.add(tick);
            if (!selected) {
                this.withUnselected.add(tick);
            }
        }

        public int[] ticks() {
            return this.all.stream().mapToInt(Integer::intValue).toArray();
        }

        public boolean isSelected(int tick) {
            return this.all.contains(tick) && !this.withUnselected.contains(tick);
        }
    }
}
