package dev.obsidian.client.parent;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeCameraPosition;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.curve.EaseHolder;
import dev.obsidian.mixin.flashback.EditorStateAccessor;
import dev.obsidian.parent.CameraPose;
import dev.obsidian.parent.ParentLink;
import dev.obsidian.parent.ParentTransform;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.WeakHashMap;

/**
 * Plays null parenting ({@code docs/null-parenting-plan.md}, PR N1). Called first in Obsidian's hook at the head of
 * {@code KeyframeTrack.createKeyframeChange}, so playback, scrubbing, export and the camera path preview all see it.
 *
 * <ul>
 *   <li>A parented camera plays its local values (with its own interpolation, curves and separate channels) carried by
 *   its null: world = null pose * local. It covers the span of its own keyframes and its null's, holding its first /
 *   last local values outside its own keyframes, so a single keyframe is enough to ride along with a moving null.</li>
 *   <li>A Null track never applies as the camera itself (it is kept disabled; this is the safety net).</li>
 *   <li>Anything not found in the scene being played (Obsidian's scratch tracks) is evaluated normally.</li>
 * </ul>
 */
public final class ParentEval {

    /** The editor state whose keyframes are being applied on this thread (export plays a copy of the editor's). */
    private static final ThreadLocal<EditorState> APPLYING = new ThreadLocal<>();

    private static final Map<KeyframeTrack, Shadow> SHADOWS = Collections.synchronizedMap(new WeakHashMap<>());

    private ParentEval() {
    }

    public static void beginApply(EditorState state) {
        APPLYING.set(state);
    }

    public static void endApply() {
        APPLYING.remove();
    }

    public static CurveKeyframes.Result evaluate(KeyframeTrack track, float tick, @Nullable RealTimeMapping mapping) {
        if (!ParentKeyframes.isCamera(track) || track.keyframesByTick.isEmpty()) {
            return CurveKeyframes.Result.NOT_HANDLED;
        }
        Keyframe first = track.keyframesByTick.firstEntry().getValue();
        String nullId = ParentKeyframes.nullId(first);
        ParentLink link = ParentKeyframes.link(first);
        if (nullId == null && link == null) {
            return CurveKeyframes.Result.NOT_HANDLED;
        }
        EditorState applying = APPLYING.get();
        List<KeyframeTrack> tracks = sceneTracks(applying != null ? applying : EditorStateManager.getCurrent());
        if (tracks == null || !containsSame(tracks, track)) {
            return CurveKeyframes.Result.NOT_HANDLED;
        }
        if (nullId != null) {
            return applying != null ? new CurveKeyframes.Result(true, null) : CurveKeyframes.Result.NOT_HANDLED;
        }
        KeyframeTrack nul = ParentKeyframes.findNull(tracks, link.nullId());
        TreeMap<Integer, Keyframe> local = nul == null ? null : shadow(track);
        if (local == null) {
            return CurveKeyframes.Result.NOT_HANDLED; // no null (deleted) or not synced yet: play the world values
        }
        int start = Math.min(local.firstKey(), nul.keyframesByTick.firstKey());
        int end = Math.max(local.lastKey(), nul.keyframesByTick.lastKey());
        if ((int) tick < start || (int) tick > end) {
            return new CurveKeyframes.Result(true, null);
        }
        CameraPose pose = localPose(local, tick, mapping);
        if (pose == null) {
            return CurveKeyframes.Result.NOT_HANDLED;
        }
        CameraPose world = ParentTransform.toWorld(nullPose(nul.keyframesByTick, tick, mapping), pose);
        return new CurveKeyframes.Result(true, change(world));
    }

    // ------------------------------------------------------------------ shared with the sync

    /** The null's pose at {@code tick}, holding its first / last keyframe outside them (the origin if it has none). */
    public static CameraPose nullPose(TreeMap<Integer, Keyframe> nullKeys, float tick, @Nullable RealTimeMapping mapping) {
        if (nullKeys.isEmpty()) {
            return CameraPose.ORIGIN;
        }
        CameraPose pose = evaluateRaw(nullKeys, clamp(tick, nullKeys), mapping);
        return pose != null ? pose : ParentKeyframes.pose((CameraKeyframe) nullKeys.floorEntry((int) clamp(tick, nullKeys)).getValue());
    }

    /** A camera's local values at {@code tick} from its local keyframes ({@link #localKeys}), held outside them. */
    @Nullable
    public static CameraPose localPose(TreeMap<Integer, Keyframe> localKeys, float tick, @Nullable RealTimeMapping mapping) {
        return evaluateRaw(localKeys, clamp(tick, localKeys), mapping);
    }

    /**
     * Copies of a parented camera's keyframes holding their local values instead of world values, with everything
     * else (interpolation, curves, separate channels) unchanged and no parenting data. Null if any keyframe has no
     * local values yet.
     */
    @Nullable
    public static TreeMap<Integer, Keyframe> localKeys(NavigableMap<Integer, Keyframe> keys) {
        TreeMap<Integer, Keyframe> local = new TreeMap<>();
        for (Map.Entry<Integer, Keyframe> entry : keys.entrySet()) {
            ParentLink link = ParentKeyframes.link(entry.getValue());
            if (link == null || link.local() == null || !(entry.getValue() instanceof CameraKeyframe)) {
                return null;
            }
            CameraKeyframe copy = (CameraKeyframe) entry.getValue().copy();
            ParentKeyframes.setPose(copy, link.local());
            ParentKeyframes.setLink(copy, null);
            ParentKeyframes.setNullId(copy, null);
            local.put(entry.getKey(), copy);
        }
        return local.isEmpty() ? null : local;
    }

    public static KeyframeChangeCameraPosition change(CameraPose pose) {
        return new KeyframeChangeCameraPosition(new Vector3d(pose.x(), pose.y(), pose.z()), pose.yaw(), pose.pitch(), pose.roll());
    }

    // ------------------------------------------------------------------ internals

    @Nullable
    private static CameraPose evaluateRaw(TreeMap<Integer, Keyframe> keys, float tick, @Nullable RealTimeMapping mapping) {
        KeyframeTrack scratch = new KeyframeTrack(CameraKeyframeType.INSTANCE);
        scratch.keyframesByTick = keys;
        KeyframeChange change = scratch.createKeyframeChange(tick, mapping);
        if (change instanceof KeyframeChangeCameraPosition camera) {
            return new CameraPose(camera.position().x, camera.position().y, camera.position().z,
                camera.yaw(), camera.pitch(), camera.roll());
        }
        return null;
    }

    private static float clamp(float tick, TreeMap<Integer, Keyframe> keys) {
        return Math.max(keys.firstKey(), Math.min(keys.lastKey(), tick));
    }

    @Nullable
    private static List<KeyframeTrack> sceneTracks(@Nullable EditorState state) {
        if (state == null) {
            return null;
        }
        try {
            return ((EditorStateAccessor) state).obsidian$currentScene().keyframeTracks;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean containsSame(List<KeyframeTrack> tracks, KeyframeTrack track) {
        for (KeyframeTrack candidate : tracks) {
            if (candidate == track) {
                return true;
            }
        }
        return false;
    }

    /** The local keyframes of a parented track, rebuilt only when a keyframe or its curve / parenting data changes. */
    @Nullable
    private static TreeMap<Integer, Keyframe> shadow(KeyframeTrack track) {
        Shadow cached = SHADOWS.get(track);
        if (cached != null && cached.matches(track.keyframesByTick)) {
            return cached.local;
        }
        TreeMap<Integer, Keyframe> local = localKeys(track.keyframesByTick);
        if (local == null) {
            SHADOWS.remove(track);
            return null;
        }
        SHADOWS.put(track, new Shadow(track.keyframesByTick, local));
        return local;
    }

    /** What a shadow was built from, compared by identity (all the parts are replaced, never changed in place). */
    private static final class Shadow {
        private static final int PARTS = 7;
        private final Object[] parts;
        private final TreeMap<Integer, Keyframe> local;

        Shadow(NavigableMap<Integer, Keyframe> keys, TreeMap<Integer, Keyframe> local) {
            this.parts = snapshot(keys);
            this.local = local;
        }

        boolean matches(NavigableMap<Integer, Keyframe> keys) {
            if (keys.size() * PARTS != this.parts.length) {
                return false;
            }
            int i = 0;
            for (Map.Entry<Integer, Keyframe> entry : keys.entrySet()) {
                Keyframe keyframe = entry.getValue();
                if (!entry.getKey().equals(this.parts[i]) || this.parts[i + 1] != keyframe
                    || this.parts[i + 2] != ParentKeyframes.link(keyframe)
                    || this.parts[i + 3] != ((EaseHolder) keyframe).obsidian$getEase()
                    || this.parts[i + 4] != ChannelKeyframes.keyed(keyframe)
                    || this.parts[i + 5] != ChannelKeyframes.eases(keyframe)
                    || this.parts[i + 6] != keyframe.interpolationType()) {
                    return false;
                }
                i += PARTS;
            }
            return true;
        }

        private static Object[] snapshot(NavigableMap<Integer, Keyframe> keys) {
            Object[] parts = new Object[keys.size() * PARTS];
            int i = 0;
            for (Map.Entry<Integer, Keyframe> entry : keys.entrySet()) {
                Keyframe keyframe = entry.getValue();
                parts[i] = entry.getKey();
                parts[i + 1] = keyframe;
                parts[i + 2] = ParentKeyframes.link(keyframe);
                parts[i + 3] = ((EaseHolder) keyframe).obsidian$getEase();
                parts[i + 4] = ChannelKeyframes.keyed(keyframe);
                parts[i + 5] = ChannelKeyframes.eases(keyframe);
                parts[i + 6] = keyframe.interpolationType();
                i += PARTS;
            }
            return parts;
        }
    }
}
