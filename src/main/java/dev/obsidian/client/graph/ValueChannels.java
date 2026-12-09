package dev.obsidian.client.graph;

import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeCameraPosition;
import com.moulberry.flashback.keyframe.change.KeyframeChangeCameraPositionOrbit;
import com.moulberry.flashback.keyframe.change.KeyframeChangeCameraShake;
import com.moulberry.flashback.keyframe.change.KeyframeChangeFov;
import com.moulberry.flashback.keyframe.change.KeyframeChangeTickrate;
import com.moulberry.flashback.keyframe.change.KeyframeChangeTimeOfDay;
import com.moulberry.flashback.keyframe.change.KeyframeChangeTrackEntity;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.keyframe.types.CameraOrbitKeyframeType;
import com.moulberry.flashback.keyframe.types.CameraShakeKeyframeType;
import com.moulberry.flashback.keyframe.types.FOVKeyframeType;
import com.moulberry.flashback.keyframe.types.SpeedKeyframeType;
import com.moulberry.flashback.keyframe.types.TimeOfDayKeyframeType;
import com.moulberry.flashback.keyframe.types.TrackEntityKeyframeType;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraOrbitKeyframe;
import com.moulberry.flashback.keyframe.impl.FOVKeyframe;
import com.moulberry.flashback.keyframe.impl.TimeOfDayKeyframe;
import com.moulberry.flashback.keyframe.impl.TrackEntityKeyframe;
import dev.obsidian.mixin.flashback.CameraShakeKeyframeAccessor;
import dev.obsidian.mixin.flashback.TickrateKeyframeAccessor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.List;
import java.util.function.Function;
import java.util.function.ObjDoubleConsumer;
import java.util.function.ToDoubleFunction;

/**
 * The numeric channels the value Graph Editor plots for each Flashback keyframe type, read from the
 * {@code KeyframeChange} Flashback evaluates (so the graph shows exactly what playback does).
 */
public final class ValueChannels {

    /**
     * One plotted value: its stable id (saved in keyed-channel marks), its name, how to read it from an evaluated change, how to write it into a keyframe (in the
     * displayed unit), and display precision.
     */
    public record Channel(String id, String name, ToDoubleFunction<KeyframeChange> read, ObjDoubleConsumer<Keyframe> write,
                          int decimals, String suffix) {

        /** The value stored on {@code keyframe} (through its own change), or NaN. */
        public double storedIn(Keyframe keyframe) {
            try {
                return valueOf(keyframe.createChange());
            } catch (RuntimeException e) {
                return Double.NaN;
            }
        }

        /** Writes {@code value} (displayed unit) into {@code keyframe}; false if the keyframe is of another type. */
        public boolean writeTo(Keyframe keyframe, double value) {
            if (!Double.isFinite(value)) {
                return false;
            }
            try {
                this.write.accept(keyframe, value);
                return true;
            } catch (ClassCastException e) {
                return false;
            }
        }

        /** The value in {@code change}, or NaN when the change is missing or of another type. */
        public double valueOf(@Nullable KeyframeChange change) {
            if (change == null) {
                return Double.NaN;
            }
            try {
                return this.read.applyAsDouble(change);
            } catch (ClassCastException e) {
                return Double.NaN;
            }
        }
    }

    private ValueChannels() {
    }

    /** Channels of a keyframe type, empty for types without numeric values (audio, freeze, block override, ...). */
    public static List<Channel> of(KeyframeType<?> type) {
        if (type == CameraKeyframeType.INSTANCE) {
            Function<KeyframeChange, KeyframeChangeCameraPosition> c = KeyframeChangeCameraPosition.class::cast;
            return List.of(
                new Channel("x", "X", k -> c.apply(k).position().x, (f, v) -> ((CameraKeyframe) f).position.x = v, 2, ""),
                new Channel("y", "Y", k -> c.apply(k).position().y, (f, v) -> ((CameraKeyframe) f).position.y = v, 2, ""),
                new Channel("z", "Z", k -> c.apply(k).position().z, (f, v) -> ((CameraKeyframe) f).position.z = v, 2, ""),
                new Channel("yaw", "Yaw", k -> c.apply(k).yaw(), (f, v) -> ((CameraKeyframe) f).yaw = (float) v, 1, "°"),
                new Channel("pitch", "Pitch", k -> c.apply(k).pitch(), (f, v) -> ((CameraKeyframe) f).pitch = (float) v, 1, "°"),
                new Channel("roll", "Roll", k -> c.apply(k).roll(), (f, v) -> ((CameraKeyframe) f).roll = (float) v, 1, "°"));
        }
        if (type == CameraOrbitKeyframeType.INSTANCE) {
            Function<KeyframeChange, KeyframeChangeCameraPositionOrbit> c = KeyframeChangeCameraPositionOrbit.class::cast;
            return List.of(
                new Channel("center_x", "Center X", k -> c.apply(k).center().x, (f, v) -> ((CameraOrbitKeyframe) f).center.x = v, 2, ""),
                new Channel("center_y", "Center Y", k -> c.apply(k).center().y, (f, v) -> ((CameraOrbitKeyframe) f).center.y = v, 2, ""),
                new Channel("center_z", "Center Z", k -> c.apply(k).center().z, (f, v) -> ((CameraOrbitKeyframe) f).center.z = v, 2, ""),
                new Channel("distance", "Distance", k -> c.apply(k).distance(), (f, v) -> ((CameraOrbitKeyframe) f).distance = (float) Math.max(0, v), 2, ""),
                new Channel("yaw", "Yaw", k -> c.apply(k).yaw(), (f, v) -> ((CameraOrbitKeyframe) f).yaw = (float) v, 1, "°"),
                new Channel("pitch", "Pitch", k -> c.apply(k).pitch(), (f, v) -> ((CameraOrbitKeyframe) f).pitch = (float) v, 1, "°"));
        }
        if (type == FOVKeyframeType.INSTANCE) {
            return List.of(new Channel("fov", "FOV", k -> ((KeyframeChangeFov) k).fov(),
                (f, v) -> ((FOVKeyframe) f).fov = (float) Math.max(0.1, Math.min(179.9, v)), 1, "°"));
        }
        if (type == TimeOfDayKeyframeType.INSTANCE) {
            return List.of(new Channel("time", "Time", k -> ((KeyframeChangeTimeOfDay) k).timeOfDay(),
                (f, v) -> ((TimeOfDayKeyframe) f).time = (int) Math.round(v), 0, ""));
        }
        if (type == SpeedKeyframeType.INSTANCE) {
            // Flashback stores ticks per second; show it as a multiplier like its speed field (20 = 1x).
            return List.of(new Channel("speed", "Speed", k -> ((KeyframeChangeTickrate) k).tickrate() / 20.0,
                (f, v) -> ((TickrateKeyframeAccessor) f).obsidian$setTickrate((float) Math.max(0.01, v * 20)), 2, "x"));
        }
        if (type == CameraShakeKeyframeType.INSTANCE) {
            Function<KeyframeChange, KeyframeChangeCameraShake> c = KeyframeChangeCameraShake.class::cast;
            return List.of(
                new Channel("frequency_x", "Frequency X", k -> c.apply(k).frequencyX(), (f, v) -> shake(f, true, true, v), 2, ""),
                new Channel("amplitude_x", "Amplitude X", k -> c.apply(k).amplitudeX(), (f, v) -> shake(f, false, true, v), 2, ""),
                new Channel("frequency_y", "Frequency Y", k -> c.apply(k).frequencyY(), (f, v) -> shake(f, true, false, v), 2, ""),
                new Channel("amplitude_y", "Amplitude Y", k -> c.apply(k).amplitudeY(), (f, v) -> shake(f, false, false, v), 2, ""));
        }
        if (type == TrackEntityKeyframeType.INSTANCE) {
            Function<KeyframeChange, KeyframeChangeTrackEntity> c = KeyframeChangeTrackEntity.class::cast;
            return List.of(
                new Channel("yaw_offset", "Yaw Offset", k -> c.apply(k).yawOffset(), (f, v) -> ((TrackEntityKeyframe) f).yawOffset = (float) v, 1, "°"),
                new Channel("pitch_offset", "Pitch Offset", k -> c.apply(k).pitchOffset(), (f, v) -> ((TrackEntityKeyframe) f).pitchOffset = (float) v, 1, "°"),
                new Channel("roll", "Roll", k -> c.apply(k).roll(), (f, v) -> ((TrackEntityKeyframe) f).roll = (float) v, 1, "°"));
        }
        return List.of();
    }

    /** Whether a track of this type can switch to separate channels (more than one value). */
    public static boolean separable(KeyframeType<?> type) {
        return of(type).size() > 1;
    }

    /** Channel ids of a type, in order. */
    public static List<String> ids(KeyframeType<?> type) {
        return of(type).stream().map(Channel::id).toList();
    }

    /**
     * Rebuilds a change of {@code type} from per-channel values ({@code values[c]} for {@code of(type).get(c)}, in display
     * units), taking anything that isn't a channel (e.g. the tracked entity) from {@code base}. Returns {@code base} for
     * types without channels.
     */
    public static KeyframeChange compose(KeyframeType<?> type, KeyframeChange base, double[] values) {
        if (type == CameraKeyframeType.INSTANCE && base instanceof KeyframeChangeCameraPosition) {
            return new KeyframeChangeCameraPosition(new Vector3d(values[0], values[1], values[2]), values[3], values[4], values[5]);
        }
        if (type == CameraOrbitKeyframeType.INSTANCE && base instanceof KeyframeChangeCameraPositionOrbit) {
            return new KeyframeChangeCameraPositionOrbit(new Vector3d(values[0], values[1], values[2]), values[3], values[4], values[5]);
        }
        if (type == CameraShakeKeyframeType.INSTANCE && base instanceof KeyframeChangeCameraShake) {
            return new KeyframeChangeCameraShake((float) values[0], (float) values[1], (float) values[2], (float) values[3]);
        }
        if (type == TrackEntityKeyframeType.INSTANCE && base instanceof KeyframeChangeTrackEntity b) {
            return new KeyframeChangeTrackEntity(b.target(), b.trackingBodyPart(), (float) values[0], (float) values[1],
                b.positionOffset(), b.viewOffset(), (float) values[2]);
        }
        return base;
    }

    /**
     * Writes exactly one channel, never linking it to another: camera shake's X/Y link (kept equal unless split) is a
     * user-editing convenience, but rebaking a separate track must not touch keyed channels.
     */
    public static boolean writeRaw(Channel channel, Keyframe keyframe, double value) {
        if (!(keyframe instanceof CameraShakeKeyframeAccessor shake) || !Double.isFinite(value)) {
            return channel.writeTo(keyframe, value);
        }
        float v = (float) value;
        switch (channel.id()) {
            case "frequency_x" -> shake.obsidian$setFrequencyX(v);
            case "amplitude_x" -> shake.obsidian$setAmplitudeX(v);
            case "frequency_y" -> shake.obsidian$setFrequencyY(v);
            case "amplitude_y" -> shake.obsidian$setAmplitudeY(v);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Camera shake: unless X and Y are split, Flashback keeps them equal, so a change to one sets both. */
    private static void shake(Keyframe keyframe, boolean frequency, boolean x, double value) {
        CameraShakeKeyframeAccessor shake = (CameraShakeKeyframeAccessor) keyframe;
        float v = (float) (frequency ? Math.max(0.01, value) : Math.max(0, value));
        boolean both = !shake.obsidian$isSplit();
        if (frequency) {
            if (x || both) {
                shake.obsidian$setFrequencyX(v);
            }
            if (!x || both) {
                shake.obsidian$setFrequencyY(v);
            }
        } else {
            if (x || both) {
                shake.obsidian$setAmplitudeX(v);
            }
            if (!x || both) {
                shake.obsidian$setAmplitudeY(v);
            }
        }
    }
}
