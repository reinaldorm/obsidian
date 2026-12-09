package dev.obsidian.client.curve;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.keyframe.types.TimelapseKeyframeType;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import dev.obsidian.ObsidianClient;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.curve.EaseHolder;
import dev.obsidian.curve.FallbackPreset;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Custom timing curves on Flashback keyframes (PR B of {@code docs/curves-plan.md}).
 *
 * <p>A keyframe's curve shapes its <em>outgoing</em> segment (to the next keyframe on the same track) and always
 * wins over the keyframe's Flashback preset for that segment. The preset still shapes the incoming segment and is
 * what Flashback uses when the replay is opened without Obsidian.
 */
public final class CurveKeyframes {

    /** Property name in the keyframe JSON; stock Flashback ignores it. */
    public static final String JSON_KEY = "obsidian_ease";

    private CurveKeyframes() {
    }

    @Nullable
    public static CubicBezierEase get(Keyframe keyframe) {
        return ((EaseHolder) keyframe).obsidian$getEase();
    }

    /**
     * Sets (or with null, clears) a keyframe's curve. When setting, the keyframe's preset is adjusted to the closest
     * fallback that keeps its incoming side unchanged ({@link FallbackPreset}). Callers editing the scene must do
     * this on a copy inside an undoable history entry.
     */
    public static void set(Keyframe keyframe, @Nullable CubicBezierEase ease) {
        ((EaseHolder) keyframe).obsidian$setEase(ease);
        if (ease != null) {
            String fallback = FallbackPreset.choose(keyframe.interpolationType().leftSide.name(), ease);
            if (fallback != null) {
                keyframe.interpolationType(InterpolationType.valueOf(fallback));
            }
        }
    }

    // ------------------------------------------------------------------ persistence

    public static void write(Keyframe keyframe, JsonObject json) {
        CubicBezierEase ease = get(keyframe);
        if (ease == null) {
            return;
        }
        JsonArray array = new JsonArray();
        for (double v : ease.toArray()) {
            array.add(v);
        }
        json.add(JSON_KEY, array);
    }

    /** Reads the curve from the keyframe JSON; a missing or invalid value leaves the keyframe without a curve. */
    public static void read(Keyframe keyframe, JsonElement json) {
        if (!(json instanceof JsonObject object) || !object.has(JSON_KEY)) {
            return;
        }
        try {
            JsonArray array = object.getAsJsonArray(JSON_KEY);
            double[] values = new double[array.size()];
            for (int i = 0; i < values.length; i++) {
                values[i] = array.get(i).getAsDouble();
            }
            ((EaseHolder) keyframe).obsidian$setEase(CubicBezierEase.fromArray(values));
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.warn("Ignoring invalid custom curve on a keyframe: {}", object.get(JSON_KEY), e);
        }
    }

    // ------------------------------------------------------------------ evaluation

    /**
     * Value of {@code track} at {@code tick} when it falls inside a segment that starts at a keyframe with a custom
     * curve; otherwise {@link Result#NOT_HANDLED} and Flashback evaluates as usual. Mirrors how Flashback measures
     * progress through a segment, including speed keyframes' real-time mapping.
     */
    public static Result evaluate(KeyframeTrack track, float tick, @Nullable RealTimeMapping realTimeMapping) {
        if (track.keyframeType.hasCustomKeyframeChangeCalculation() || track.keyframeType == TimelapseKeyframeType.INSTANCE
            || !track.keyframeType.allowChangingInterpolationType()) {
            return Result.NOT_HANDLED;
        }
        Map.Entry<Integer, Keyframe> lower = track.keyframesByTick.floorEntry((int) tick);
        if (lower == null || tick == lower.getKey()) {
            return Result.NOT_HANDLED; // before the first keyframe, or exactly on one
        }
        CubicBezierEase ease = ChannelKeyframes.segmentEase(lower.getValue());
        if (ease == null) {
            return Result.NOT_HANDLED;
        }
        Map.Entry<Integer, Keyframe> upper = track.keyframesByTick.ceilingEntry(lower.getKey() + 1);
        if (upper == null) {
            return Result.NOT_HANDLED; // after the last keyframe
        }

        float time = realTimeMapping == null ? tick : realTimeMapping.getRealTime(tick);
        float start = realTimeMapping == null ? lower.getKey() : realTimeMapping.getRealTime(lower.getKey());
        float end = realTimeMapping == null ? upper.getKey() : realTimeMapping.getRealTime(upper.getKey());
        double progress = end > start ? (time - start) / (end - start) : 1;

        double eased = ease.apply(progress);
        KeyframeChange from = lower.getValue().createChange();
        KeyframeChange to = upper.getValue().createChange();
        return new Result(true, KeyframeChange.interpolateSafe(from, to, eased));
    }

    /** Outcome of {@link #evaluate}: whether Obsidian handled the tick, and the resulting change. */
    public record Result(boolean handled, @Nullable KeyframeChange change) {
        public static final Result NOT_HANDLED = new Result(false, null);
    }
}
