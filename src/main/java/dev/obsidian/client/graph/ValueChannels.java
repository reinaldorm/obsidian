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
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * The numeric channels the value Graph Editor plots for each Flashback keyframe type, read from the
 * {@code KeyframeChange} Flashback evaluates (so the graph shows exactly what playback does).
 */
public final class ValueChannels {

    /** One plotted value: its name, how to read it from an evaluated change, and display precision. */
    public record Channel(String name, ToDoubleFunction<KeyframeChange> read, int decimals, String suffix) {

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
                new Channel("X", k -> c.apply(k).position().x, 2, ""),
                new Channel("Y", k -> c.apply(k).position().y, 2, ""),
                new Channel("Z", k -> c.apply(k).position().z, 2, ""),
                new Channel("Yaw", k -> c.apply(k).yaw(), 1, "°"),
                new Channel("Pitch", k -> c.apply(k).pitch(), 1, "°"),
                new Channel("Roll", k -> c.apply(k).roll(), 1, "°"));
        }
        if (type == CameraOrbitKeyframeType.INSTANCE) {
            Function<KeyframeChange, KeyframeChangeCameraPositionOrbit> c = KeyframeChangeCameraPositionOrbit.class::cast;
            return List.of(
                new Channel("Center X", k -> c.apply(k).center().x, 2, ""),
                new Channel("Center Y", k -> c.apply(k).center().y, 2, ""),
                new Channel("Center Z", k -> c.apply(k).center().z, 2, ""),
                new Channel("Distance", k -> c.apply(k).distance(), 2, ""),
                new Channel("Yaw", k -> c.apply(k).yaw(), 1, "°"),
                new Channel("Pitch", k -> c.apply(k).pitch(), 1, "°"));
        }
        if (type == FOVKeyframeType.INSTANCE) {
            return List.of(new Channel("FOV", k -> ((KeyframeChangeFov) k).fov(), 1, "°"));
        }
        if (type == TimeOfDayKeyframeType.INSTANCE) {
            return List.of(new Channel("Time", k -> ((KeyframeChangeTimeOfDay) k).timeOfDay(), 0, ""));
        }
        if (type == SpeedKeyframeType.INSTANCE) {
            // Flashback stores ticks per second; show it as a multiplier like its speed field (20 = 1x).
            return List.of(new Channel("Speed", k -> ((KeyframeChangeTickrate) k).tickrate() / 20.0, 2, "x"));
        }
        if (type == CameraShakeKeyframeType.INSTANCE) {
            Function<KeyframeChange, KeyframeChangeCameraShake> c = KeyframeChangeCameraShake.class::cast;
            return List.of(
                new Channel("Frequency X", k -> c.apply(k).frequencyX(), 2, ""),
                new Channel("Amplitude X", k -> c.apply(k).amplitudeX(), 2, ""),
                new Channel("Frequency Y", k -> c.apply(k).frequencyY(), 2, ""),
                new Channel("Amplitude Y", k -> c.apply(k).amplitudeY(), 2, ""));
        }
        if (type == TrackEntityKeyframeType.INSTANCE) {
            Function<KeyframeChange, KeyframeChangeTrackEntity> c = KeyframeChangeTrackEntity.class::cast;
            return List.of(
                new Channel("Yaw Offset", k -> c.apply(k).yawOffset(), 1, "°"),
                new Channel("Pitch Offset", k -> c.apply(k).pitchOffset(), 1, "°"),
                new Channel("Roll", k -> c.apply(k).roll(), 1, "°"));
        }
        return List.of();
    }
}
