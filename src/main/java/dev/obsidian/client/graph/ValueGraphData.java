package dev.obsidian.client.graph;

import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.graph.SampleTicks;
import dev.obsidian.graph.ValueRange;
import dev.obsidian.mixin.flashback.EditorStateAccessor;
import dev.obsidian.mixin.flashback.TimelineWindowAccessor;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Snapshot of what the value Graph Editor draws for the tracks that have selected keyframes: each channel's keyframe
 * values and its curve, sampled through Flashback's own {@code createKeyframeChange} (with the speed mapping playback
 * uses), so the graph matches playback, export and the camera path preview.
 */
public final class ValueGraphData {

    /** Samples over a track's whole span, used only to size the vertical axis (independent of zoom). */
    private static final int RANGE_SAMPLES = 160;

    /** One keyframe segment (outgoing segment of the keyframe at {@code startTick}). */
    public record Segment(int startTick, int endTick, @Nullable CubicBezierEase ease, String startRightSide,
                          String endLeftSide) {
    }

    /**
     * A plotted track.
     *
     * @param keyValues    {@code [channel][key]} value at each keyframe tick
     * @param sampleTicks  ticks where the curve was evaluated (visible part only)
     * @param samples      {@code [channel][sample]}
     * @param ranges       per channel: min/max over the whole track (axis sizing, normalization)
     * @param valuesAtTick per channel: value at the playhead (NaN outside the keyframes)
     */
    public record TrackGraph(int trackIndex, KeyframeType<?> type, String name, boolean interpolating,
                             List<ValueChannels.Channel> channels, int[] keyTicks, boolean[] keySelected,
                             double[][] keyValues, double[] sampleTicks, double[][] samples, ValueRange[] ranges,
                             double[] valuesAtTick, List<Segment> segments) {

        public boolean hasValues() {
            return !this.channels.isEmpty();
        }
    }

    private ValueGraphData() {
    }

    /** Indices of tracks with at least one selected keyframe, in track order. */
    public static int[] selectedTracks() {
        IntSet set = new IntOpenHashSet();
        for (SelectedKeyframes selection : new ArrayList<>(TimelineWindowAccessor.obsidian$getSelected())) {
            if (!selection.keyframeTicks().isEmpty()) {
                set.add(selection.trackIndex());
            }
        }
        int[] out = set.toIntArray();
        java.util.Arrays.sort(out);
        return out;
    }

    /** Builds the graphs of {@code trackIndices} for the visible tick range, with about {@code samples} samples each. */
    public static List<TrackGraph> build(EditorState state, int[] trackIndices, double visibleMin, double visibleMax,
                                         int samples, int playheadTick) {
        List<TrackGraph> graphs = new ArrayList<>();
        IntSet[] selectedTicks = selectedTicksByTrack(trackIndices);
        RealTimeMapping mapping = ((EditorStateAccessor) state).obsidian$getRealTimeMapping();
        long stamp = state.acquireRead();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (int t = 0; t < trackIndices.length; t++) {
                int index = trackIndices[t];
                if (index < 0 || index >= scene.keyframeTracks.size()) {
                    continue;
                }
                graphs.add(buildTrack(scene.keyframeTracks.get(index), index, selectedTicks[t], mapping,
                    visibleMin, visibleMax, samples, playheadTick));
            }
        } finally {
            state.release(stamp);
        }
        return graphs;
    }

    private static TrackGraph buildTrack(KeyframeTrack track, int index, IntSet selected, @Nullable RealTimeMapping mapping,
                                         double visibleMin, double visibleMax, int samples, int playheadTick) {
        String name = track.customName != null ? track.customName : track.keyframeType.name();
        List<ValueChannels.Channel> channels = ValueChannels.of(track.keyframeType);
        TreeMap<Integer, Keyframe> keyframes = track.keyframesByTick;
        int[] keyTicks = keyframes.keySet().stream().mapToInt(Integer::intValue).toArray();
        boolean[] keySelected = new boolean[keyTicks.length];
        for (int i = 0; i < keyTicks.length; i++) {
            keySelected[i] = selected.contains(keyTicks[i]);
        }

        int n = channels.size();
        double[][] keyValues = new double[n][keyTicks.length];
        for (int i = 0; i < keyTicks.length; i++) {
            KeyframeChange change = evaluate(track, keyTicks[i], mapping);
            for (int c = 0; c < n; c++) {
                keyValues[c][i] = channels.get(c).valueOf(change);
            }
        }

        double[] sampleTicks = n == 0 ? new double[0] : SampleTicks.of(keyTicks, visibleMin, visibleMax, samples);
        double[][] values = new double[n][sampleTicks.length];
        for (int s = 0; s < sampleTicks.length; s++) {
            KeyframeChange change = evaluate(track, sampleTicks[s], mapping);
            for (int c = 0; c < n; c++) {
                values[c][s] = channels.get(c).valueOf(change);
            }
        }

        ValueRange[] ranges = new ValueRange[n];
        java.util.Arrays.fill(ranges, ValueRange.EMPTY);
        for (int c = 0; c < n; c++) {
            for (double v : keyValues[c]) {
                ranges[c] = ranges[c].with(v);
            }
        }
        if (n > 0 && keyTicks.length > 1) {
            for (double tick : SampleTicks.of(keyTicks, keyTicks[0], keyTicks[keyTicks.length - 1], RANGE_SAMPLES)) {
                KeyframeChange change = evaluate(track, tick, mapping);
                for (int c = 0; c < n; c++) {
                    ranges[c] = ranges[c].with(channels.get(c).valueOf(change));
                }
            }
        }

        double[] atTick = new double[n];
        KeyframeChange current = keyTicks.length == 0 ? null
            : evaluate(track, Math.max(keyTicks[0], Math.min(keyTicks[keyTicks.length - 1], playheadTick)), mapping);
        for (int c = 0; c < n; c++) {
            atTick[c] = channels.get(c).valueOf(current);
        }

        boolean interpolating = track.keyframeType.allowChangingInterpolationType();
        List<Segment> segments = new ArrayList<>();
        Map.Entry<Integer, Keyframe> previous = null;
        for (Map.Entry<Integer, Keyframe> entry : keyframes.entrySet()) {
            if (previous != null) {
                Keyframe start = previous.getValue();
                segments.add(new Segment(previous.getKey(), entry.getKey(), CurveKeyframes.get(start),
                    start.interpolationType().rightSide.name(), entry.getValue().interpolationType().leftSide.name()));
            }
            previous = entry;
        }

        return new TrackGraph(index, track.keyframeType, name, interpolating, channels, keyTicks, keySelected, keyValues,
            sampleTicks, values, ranges, atTick, segments);
    }

    @Nullable
    private static KeyframeChange evaluate(KeyframeTrack track, double tick, @Nullable RealTimeMapping mapping) {
        try {
            return track.createKeyframeChange((float) tick, mapping);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static IntSet[] selectedTicksByTrack(int[] trackIndices) {
        IntSet[] out = new IntSet[trackIndices.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = new IntOpenHashSet();
        }
        for (SelectedKeyframes selection : new ArrayList<>(TimelineWindowAccessor.obsidian$getSelected())) {
            for (int i = 0; i < trackIndices.length; i++) {
                if (trackIndices[i] == selection.trackIndex()) {
                    out[i].addAll(selection.keyframeTicks());
                }
            }
        }
        return out;
    }
}
