package dev.obsidian.client.graph;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Changes keyframe values from the Graph Editor through Flashback's undo history: a drag shows live and becomes one
 * undo step when it ends; a typed value is one step.
 */
public final class ValueEditing {

    /** A keyframe on a track. */
    public record KeyRef(KeyframeType<?> type, int trackIndex, int tick) {
    }

    /** A value to write: which channel of which keyframe. */
    public record Write(KeyRef key, ValueChannels.Channel channel, double value) {
    }

    private static Map<KeyRef, Keyframe> dragBefore = Map.of();

    private ValueEditing() {
    }

    /** Remembers the keyframes about to be dragged. */
    public static void begin(List<KeyRef> keys) {
        EditorState state = EditorStateManager.getCurrent();
        Map<KeyRef, Keyframe> before = new LinkedHashMap<>();
        if (state != null) {
            long stamp = state.acquireRead();
            try {
                EditorScene scene = state.getCurrentScene(stamp);
                for (KeyRef key : keys) {
                    Keyframe keyframe = keyframeAt(scene, key);
                    if (keyframe != null && !before.containsKey(key)) {
                        before.put(key, keyframe.copy());
                    }
                }
            } finally {
                state.release(stamp);
            }
        }
        dragBefore = before;
    }

    public static boolean isDragging() {
        return !dragBefore.isEmpty();
    }

    /** Writes values into the dragged keyframes right away (no undo step yet). */
    public static void live(List<Write> writes) {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null || dragBefore.isEmpty()) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (Write write : writes) {
                if (dragBefore.containsKey(write.key())) {
                    Keyframe keyframe = keyframeAt(scene, write.key());
                    if (keyframe != null) {
                        // On a separate track a value is one channel only (no camera shake X/Y link).
                        if (dev.obsidian.client.channel.ChannelKeyframes.keyed(keyframe) != null) {
                            ValueChannels.writeRaw(write.channel(), keyframe, write.value());
                        } else {
                            write.channel().writeTo(keyframe, write.value());
                        }
                    }
                }
            }
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
    }

    /** Changes the dragged keyframes right away with {@code change} (no undo step yet), e.g. a channel's own curve. */
    public static void liveApply(java.util.function.Consumer<Keyframe> change) {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null || dragBefore.isEmpty()) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (KeyRef key : dragBefore.keySet()) {
                Keyframe keyframe = keyframeAt(scene, key);
                if (keyframe != null) {
                    change.accept(keyframe);
                }
            }
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
    }

    /** Ends a drag; if anything changed, records it as one undo step. */
    public static void end(boolean changed, String description) {
        Map<KeyRef, Keyframe> before = dragBefore;
        dragBefore = Map.of();
        EditorState state = EditorStateManager.getCurrent();
        if (state == null || before.isEmpty() || !changed) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            List<EditorSceneHistoryAction> undo = new ArrayList<>();
            List<EditorSceneHistoryAction> redo = new ArrayList<>();
            for (Map.Entry<KeyRef, Keyframe> entry : before.entrySet()) {
                KeyRef key = entry.getKey();
                Keyframe now = keyframeAt(scene, key);
                if (now == null) {
                    continue;
                }
                undo.add(new EditorSceneHistoryAction.SetKeyframe(key.type(), key.trackIndex(), key.tick(), entry.getValue()));
                redo.add(new EditorSceneHistoryAction.SetKeyframe(key.type(), key.trackIndex(), key.tick(), now.copy()));
            }
            scene.push(new EditorSceneHistoryEntry(undo, redo, description));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
    }

    /** Writes values as one undo step (typed values). */
    public static void set(List<Write> writes, String description) {
        List<KeyRef> keys = new ArrayList<>();
        for (Write write : writes) {
            keys.add(write.key());
        }
        begin(keys);
        live(writes);
        end(true, description);
    }

    @Nullable
    private static Keyframe keyframeAt(EditorScene scene, KeyRef key) {
        if (key.trackIndex() < 0 || key.trackIndex() >= scene.keyframeTracks.size()) {
            return null;
        }
        var track = scene.keyframeTracks.get(key.trackIndex());
        if (track.keyframeType != key.type()) {
            return null;
        }
        return track.keyframesByTick.get(key.tick());
    }

    private static void refreshReplay() {
        ReplayServer server = Flashback.getReplayServer();
        if (server != null) {
            server.forceApplyKeyframes.set(true);
        }
    }
}
