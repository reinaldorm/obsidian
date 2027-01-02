package dev.obsidian.client.parent;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.parent.ParentIds;
import dev.obsidian.parent.ParentLink;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Null parenting edits, each one undo step ({@code docs/null-parenting-plan.md}). They only set the marks; the sync
 * ({@link ParentSync}) computes local and world values in the same step. The Timeline menu comes in PR N2.
 */
public final class ParentEditing {

    private ParentEditing() {
    }

    /** Whether a track can become a null: a camera track with keyframes that isn't one already. */
    public static boolean canMakeNull(KeyframeTrack track) {
        return ParentKeyframes.isCamera(track) && !track.keyframesByTick.isEmpty() && !ParentKeyframes.isNull(track);
    }

    /** Turns a camera track into a null (a parented camera stops being parented: no chains yet). Returns its id. */
    @Nullable
    public static String makeNull(EditorState state, int trackIndex) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = track(scene, trackIndex);
            if (track == null || !canMakeNull(track)) {
                return null;
            }
            String id = ParentIds.fresh(allNullIds(scene));
            pushMarks(scene, trackIndex, track, "Made null", keyframe -> {
                ParentKeyframes.setNullId(keyframe, id);
                ParentKeyframes.setLink(keyframe, null);
            });
            state.markDirty();
            return id;
        } finally {
            state.release(stamp);
        }
    }

    /** Turns a null back into a normal camera track (left disabled); its cameras play their world values. */
    public static boolean makeCamera(EditorState state, int trackIndex) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = track(scene, trackIndex);
            if (track == null || !ParentKeyframes.isNull(track)) {
                return false;
            }
            pushMarks(scene, trackIndex, track, "Made camera", keyframe -> ParentKeyframes.setNullId(keyframe, null));
            state.markDirty();
            return true;
        } finally {
            state.release(stamp);
        }
    }

    /** Whether {@code child} can be parented to {@code nul}. */
    public static boolean canParent(KeyframeTrack child, KeyframeTrack nul) {
        return child != nul && ParentKeyframes.isCamera(child) && !child.keyframesByTick.isEmpty()
            && !ParentKeyframes.isNull(child) && ParentKeyframes.isNull(nul);
    }

    /** Parents a camera track to a null, keeping its world motion at every keyframe (like After Effects). */
    public static boolean parent(EditorState state, int childIndex, int nullIndex) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack child = track(scene, childIndex);
            KeyframeTrack nul = track(scene, nullIndex);
            if (child == null || nul == null || !canParent(child, nul)) {
                return false;
            }
            String nullId = ParentKeyframes.nullIdOf(nul);
            if (nullId.equals(ParentKeyframes.parentIdOf(child))) {
                return false;
            }
            pushMarks(scene, childIndex, child, "Parented camera", keyframe -> ParentKeyframes.setLink(keyframe, ParentLink.fresh(nullId)));
            state.markDirty();
            return true;
        } finally {
            state.release(stamp);
        }
    }

    /** Unparents a camera track; it keeps its world values at every keyframe. */
    public static boolean unparent(EditorState state, int childIndex) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack child = track(scene, childIndex);
            if (child == null || !ParentKeyframes.hasParentLinks(child.keyframesByTick)) {
                return false;
            }
            pushMarks(scene, childIndex, child, "Unparented camera", keyframe -> ParentKeyframes.setLink(keyframe, null));
            state.markDirty();
            return true;
        } finally {
            state.release(stamp);
        }
    }

    /**
     * Adds a new Null track at the end with one keyframe at {@code tick} holding {@code view} (the current camera, so
     * a new null starts where you're looking from). One undo step; returns the new track's index, or -1.
     */
    public static int addNull(EditorState state, int tick, CameraKeyframe view) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            int index = scene.keyframeTracks.size();
            CameraKeyframe keyframe = (CameraKeyframe) view.copy();
            ParentKeyframes.setLink(keyframe, null);
            ParentKeyframes.setNullId(keyframe, ParentIds.fresh(allNullIds(scene)));
            List<EditorSceneHistoryAction> undo = List.of(new EditorSceneHistoryAction.RemoveTrack(CameraKeyframeType.INSTANCE, index));
            List<EditorSceneHistoryAction> redo = List.of(
                new EditorSceneHistoryAction.AddTrack(CameraKeyframeType.INSTANCE, index),
                new EditorSceneHistoryAction.SetKeyframe(CameraKeyframeType.INSTANCE, index, tick, keyframe));
            scene.push(new EditorSceneHistoryEntry(undo, redo, "Added null"));
            state.markDirty();
            return index;
        } finally {
            state.release(stamp);
        }
    }

    // ------------------------------------------------------------------ helpers

    @Nullable
    private static KeyframeTrack track(EditorScene scene, int index) {
        return index < 0 || index >= scene.keyframeTracks.size() ? null : scene.keyframeTracks.get(index);
    }

    private static Set<String> allNullIds(EditorScene scene) {
        Set<String> ids = new HashSet<>();
        for (KeyframeTrack track : scene.keyframeTracks) {
            for (Keyframe keyframe : track.keyframesByTick.values()) {
                if (ParentKeyframes.nullId(keyframe) != null) {
                    ids.add(ParentKeyframes.nullId(keyframe));
                }
            }
        }
        return ids;
    }

    private static void pushMarks(EditorScene scene, int index, KeyframeTrack track, String description, Consumer<Keyframe> mark) {
        List<EditorSceneHistoryAction> undo = new ArrayList<>();
        List<EditorSceneHistoryAction> redo = new ArrayList<>();
        for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
            Keyframe next = entry.getValue().copy();
            mark.accept(next);
            undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, entry.getKey(), entry.getValue().copy()));
            redo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, entry.getKey(), next));
        }
        scene.push(new EditorSceneHistoryEntry(undo, redo, description));
    }
}
