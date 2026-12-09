package dev.obsidian.client.channel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import dev.obsidian.ObsidianClient;
import dev.obsidian.channel.ChannelHolder;
import dev.obsidian.channel.ChannelMask;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.client.graph.ValueChannels;
import dev.obsidian.curve.CubicBezierEase;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

/**
 * Separate channels on Flashback keyframes ({@code docs/channels-plan.md}, PR F1): the keyed-channel mark and
 * per-channel curves, their JSON, and the evaluation of a separate track (each channel interpolated over its own keyed
 * keyframes only, through Flashback's own {@code createKeyframeChange}, then recombined).
 */
public final class ChannelKeyframes {

    public static final String JSON_KEYED = "obsidian_keyed";
    public static final String JSON_EASES = "obsidian_channel_eases";

    /** Channel being evaluated on this thread (for per-channel curves), or null. */
    private static final ThreadLocal<String> CHANNEL = new ThreadLocal<>();
    /** True while a separate track is being evaluated, so the nested evaluations take Flashback's normal path. */
    private static final ThreadLocal<Boolean> EVALUATING = ThreadLocal.withInitial(() -> false);

    private ChannelKeyframes() {
    }

    // ------------------------------------------------------------------ data

    @Nullable
    public static Set<String> keyed(Keyframe keyframe) {
        return ((ChannelHolder) keyframe).obsidian$getKeyed();
    }

    public static void setKeyed(Keyframe keyframe, @Nullable Set<String> keyed) {
        ((ChannelHolder) keyframe).obsidian$setKeyed(keyed == null ? null : ChannelMask.of(keyed));
    }

    public static Map<String, CubicBezierEase> eases(Keyframe keyframe) {
        return ((ChannelHolder) keyframe).obsidian$getChannelEases();
    }

    public static void setEases(Keyframe keyframe, Map<String, CubicBezierEase> eases) {
        ((ChannelHolder) keyframe).obsidian$setChannelEases(eases.isEmpty() ? Map.of()
            : Collections.unmodifiableMap(new TreeMap<>(eases)));
    }

    public static boolean isKeyed(Keyframe keyframe, String channel) {
        return ChannelMask.isKeyed(keyed(keyframe), channel);
    }

    /** True when some, but not all, of the type's channels are keyed on this keyframe (a separate track). */
    public static boolean isPartial(Keyframe keyframe, KeyframeType<?> type) {
        return ValueChannels.separable(type) && ChannelMask.isPartial(keyed(keyframe), ValueChannels.ids(type));
    }

    /** Names of the channels keyed on this keyframe, in channel order. */
    public static java.util.List<String> keyedNames(Keyframe keyframe, KeyframeType<?> type) {
        return ValueChannels.of(type).stream().filter(c -> isKeyed(keyframe, c.id())).map(ValueChannels.Channel::name).toList();
    }

    /** A track is separate when it can be and any of its keyframes carries a keyed mark. */
    public static boolean isSeparate(KeyframeTrack track) {
        return isSeparate(track.keyframeType, track.keyframesByTick);
    }

    public static boolean isSeparate(KeyframeType<?> type, Map<Integer, Keyframe> keyframes) {
        if (!ValueChannels.separable(type)) {
            return false;
        }
        for (Keyframe keyframe : keyframes.values()) {
            if (keyed(keyframe) != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * The curve that shapes the segment starting at {@code keyframe}: while a channel is being evaluated, its own
     * curve if it has one, else the keyframe's shared custom curve (null = Flashback preset).
     */
    @Nullable
    public static CubicBezierEase segmentEase(Keyframe keyframe) {
        String channel = CHANNEL.get();
        if (channel != null) {
            CubicBezierEase own = eases(keyframe).get(channel);
            if (own != null) {
                return own;
            }
        }
        return CurveKeyframes.get(keyframe);
    }

    // ------------------------------------------------------------------ persistence

    public static void write(Keyframe keyframe, JsonObject json) {
        Set<String> keyed = keyed(keyframe);
        if (keyed != null) {
            JsonArray array = new JsonArray();
            keyed.forEach(array::add);
            json.add(JSON_KEYED, array);
        }
        Map<String, CubicBezierEase> eases = eases(keyframe);
        if (!eases.isEmpty()) {
            JsonObject object = new JsonObject();
            eases.forEach((channel, ease) -> {
                JsonArray values = new JsonArray();
                for (double v : ease.toArray()) {
                    values.add(v);
                }
                object.add(channel, values);
            });
            json.add(JSON_EASES, object);
        }
    }

    /** Reads the channel data; anything missing or invalid leaves the keyframe linked / without channel curves. */
    public static void read(Keyframe keyframe, JsonElement json) {
        if (!(json instanceof JsonObject object)) {
            return;
        }
        try {
            if (object.has(JSON_KEYED)) {
                List<String> keyed = new ArrayList<>();
                for (JsonElement element : object.getAsJsonArray(JSON_KEYED)) {
                    keyed.add(element.getAsString());
                }
                setKeyed(keyframe, keyed.isEmpty() ? Set.of() : Set.copyOf(keyed));
            }
            if (object.has(JSON_EASES)) {
                Map<String, CubicBezierEase> eases = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject(JSON_EASES).entrySet()) {
                    JsonArray array = entry.getValue().getAsJsonArray();
                    double[] values = new double[array.size()];
                    for (int i = 0; i < values.length; i++) {
                        values[i] = array.get(i).getAsDouble();
                    }
                    eases.put(entry.getKey(), CubicBezierEase.fromArray(values));
                }
                setEases(keyframe, eases);
            }
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.warn("Ignoring invalid channel data on a keyframe: {}", object, e);
        }
    }

    /** Copies the channel data of {@code from} onto {@code to} (both immutable values, so sharing is safe). */
    public static void copy(Keyframe from, Keyframe to) {
        ((ChannelHolder) to).obsidian$setKeyed(keyed(from));
        ((ChannelHolder) to).obsidian$setChannelEases(eases(from));
    }

    // ------------------------------------------------------------------ evaluation

    /**
     * Value of a separate {@code track} at {@code tick}: Flashback's normal result for anything that isn't a channel,
     * with each channel evaluated over its own keyed keyframes. {@link CurveKeyframes.Result#NOT_HANDLED} for linked
     * tracks (and while already inside a separate evaluation).
     */
    public static CurveKeyframes.Result evaluate(KeyframeTrack track, float tick, @Nullable RealTimeMapping mapping) {
        if (EVALUATING.get() || !isSeparate(track)) {
            return CurveKeyframes.Result.NOT_HANDLED;
        }
        EVALUATING.set(true);
        try {
            KeyframeChange base = track.createKeyframeChange(tick, mapping);
            if (base == null) {
                return new CurveKeyframes.Result(true, null); // outside the track: Flashback's own behavior
            }
            List<ValueChannels.Channel> channels = ValueChannels.of(track.keyframeType);
            double[] values = new double[channels.size()];
            for (int c = 0; c < values.length; c++) {
                double value = channelValue(track.keyframeType, track.keyframesByTick, channels.get(c), tick, mapping);
                values[c] = Double.isFinite(value) ? value : channels.get(c).valueOf(base);
            }
            return new CurveKeyframes.Result(true, ValueChannels.compose(track.keyframeType, base, values));
        } finally {
            EVALUATING.set(false);
        }
    }

    /**
     * One channel at {@code tick}, interpolated over the keyframes where it is keyed (Flashback's presets, splines and
     * Obsidian's curves, with the channel's own curve where set). Holds its first / last keyed value outside them;
     * NaN when the channel has no keyed keyframe.
     */
    public static double channelValue(KeyframeType<?> type, NavigableMap<Integer, Keyframe> keyframes,
                                      ValueChannels.Channel channel, double tick, @Nullable RealTimeMapping mapping) {
        TreeMap<Integer, Keyframe> keyedOnly = new TreeMap<>();
        for (Map.Entry<Integer, Keyframe> entry : keyframes.entrySet()) {
            if (isKeyed(entry.getValue(), channel.id())) {
                keyedOnly.put(entry.getKey(), entry.getValue());
            }
        }
        if (keyedOnly.isEmpty()) {
            return Double.NaN;
        }
        double clamped = Math.max(keyedOnly.firstKey(), Math.min(keyedOnly.lastKey(), tick));
        KeyframeTrack scratch = new KeyframeTrack(type);
        scratch.keyframesByTick = keyedOnly;
        boolean wasEvaluating = EVALUATING.get();
        String previous = CHANNEL.get();
        EVALUATING.set(true);
        CHANNEL.set(channel.id());
        try {
            return channel.valueOf(scratch.createKeyframeChange((float) clamped, mapping));
        } catch (RuntimeException e) {
            return Double.NaN;
        } finally {
            CHANNEL.set(previous);
            EVALUATING.set(wasEvaluating);
        }
    }
}
