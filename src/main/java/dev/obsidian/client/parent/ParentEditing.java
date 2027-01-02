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
import dev.obsidian.parent.ParentNames;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Null parenting edits, each one undo step ({@code docs/null-parenting-plan.md}). They only set the marks; the sync
 * ({@link ParentSync}) computes local and world values in the same step.
 *
 * <p>The {@code ...Entry} methods build the history entry for a scene the caller already holds for writing (the
 * Timeline, inside Flashback's own write upgrade); the others take the editor lock, push and mark the state dirty.
 * Track names aren't part of Flashback's history, so a new null's default name is set directly.
 */
public final class ParentEditing {

    private ParentEditing() {
    }

    // ------------------------------------------------------------------ checks

    /** Whether a track can become a null: a camera track with keyframes that isn't one already. */
    public static boolean canMakeNull(KeyframeTrack track) {
        return ParentKeyframes.isCamera(track) && !track.keyframesByTick.isEmpty() && !ParentKeyframes.isNull(track);
    }

    /** Whether {@code child} can be parented to {@code nul}. */
    public static boolean canParent(KeyframeTrack child, KeyframeTrack nul) {
        return child != nul && ParentKeyframes.isCamera(child) && !child.keyframesByTick.isEmpty()
            && !ParentKeyframes.isNull(child) && ParentKeyframes.isNull(nul);
    }

    // ------------------------------------------------------------------ entries (caller holds the scene for writing)

    /** Turns a camera track into a null (a parented camera stops being parented: no chains yet). */
    @Nullable
    public static EditorSceneHistoryEntry makeNullEntry(EditorScene scene, int trackIndex) {
        KeyframeTrack track = track(scene, trackIndex);
        if (track == null || !canMakeNull(track)) {
            return null;
        }
        String id = ParentIds.fresh(allNullIds(scene));
        return marks(trackIndex, track, "Made null", keyframe -> {
            ParentKeyframes.setNullId(keyframe, id);
            ParentKeyframes.setLink(keyframe, null);
        });
    }

    /** Turns a null back into a normal camera track (left disabled); its cameras play their world values. */
    @Nullable
    public static EditorSceneHistoryEntry makeCameraEntry(EditorScene scene, int trackIndex) {
        KeyframeTrack track = track(scene, trackIndex);
        if (track == null || !ParentKeyframes.isNull(track)) {
            return null;
        }
        return marks(trackIndex, track, "Made camera", keyframe -> ParentKeyframes.setNullId(keyframe, null));
    }

    /** Parents a camera track to a null, keeping its world motion at every keyframe (like After Effects). */
    @Nullable
    public static EditorSceneHistoryEntry parentEntry(EditorScene scene, int childIndex, int nullIndex) {
        KeyframeTrack child = track(scene, childIndex);
        KeyframeTrack nul = track(scene, nullIndex);
        if (child == null || nul == null || !canParent(child, nul)) {
            return null;
        }
        String nullId = ParentKeyframes.nullIdOf(nul);
        if (nullId.equals(ParentKeyframes.parentIdOf(child))) {
            return null;
        }
        return marks(childIndex, child, "Parented camera", keyframe -> ParentKeyframes.setLink(keyframe, ParentLink.fresh(nullId)));
    }

    /** Unparents a camera track; it keeps its world values at every keyframe. */
    @Nullable
    public static EditorSceneHistoryEntry unparentEntry(EditorScene scene, int childIndex) {
        KeyframeTrack child = track(scene, childIndex);
        if (child == null || !ParentKeyframes.hasParentLinks(child.keyframesByTick)) {
            return null;
        }
        return marks(childIndex, child, "Unparented camera", keyframe -> ParentKeyframes.setLink(keyframe, null));
    }

    /** Adds a Null track at the end with one keyframe at {@code tick} holding {@code view} (the current camera). */
    public static EditorSceneHistoryEntry addNullEntry(EditorScene scene, int tick, CameraKeyframe view) {
        int index = scene.keyframeTracks.size();
        CameraKeyframe keyframe = (CameraKeyframe) view.copy();
        ParentKeyframes.setLink(keyframe, null);
        ParentKeyframes.setNullId(keyframe, ParentIds.fresh(allNullIds(scene)));
        return new EditorSceneHistoryEntry(
            List.of(new EditorSceneHistoryAction.RemoveTrack(CameraKeyframeType.INSTANCE, index)),
            List.of(new EditorSceneHistoryAction.AddTrack(CameraKeyframeType.INSTANCE, index),
                new EditorSceneHistoryAction.SetKeyframe(CameraKeyframeType.INSTANCE, index, tick, keyframe)),
            "Added null");
    }

    /** Gives an unnamed null its default name ("Null 1", ...); names aren't part of the undo history. */
    public static void nameNull(EditorScene scene, int trackIndex) {
        KeyframeTrack track = track(scene, trackIndex);
        if (track == null || track.customName != null) {
            return;
        }
        Set<String> taken = new HashSet<>();
        for (KeyframeTrack other : scene.keyframeTracks) {
            if (other.customName != null) {
                taken.add(other.customName);
            }
        }
        track.customName = ParentNames.nextNullName(taken);
    }

    // ------------------------------------------------------------------ locked versions

    /** Returns the new null's id, or null. */
    @Nullable
    public static String makeNull(EditorState state, int trackIndex) {
        boolean[] done = {false};
        withScene(state, scene -> {
            done[0] = push(state, scene, makeNullEntry(scene, trackIndex));
            if (done[0]) {
                nameNull(scene, trackIndex);
            }
            return null;
        });
        return done[0] ? withScene(state, scene -> ParentKeyframes.nullIdOf(scene.keyframeTracks.get(trackIndex))) : null;
    }

    public static boolean makeCamera(EditorState state, int trackIndex) {
        return withScene(state, scene -> push(state, scene, makeCameraEntry(scene, trackIndex)));
    }

    public static boolean parent(EditorState state, int childIndex, int nullIndex) {
        return withScene(state, scene -> push(state, scene, parentEntry(scene, childIndex, nullIndex)));
    }

    public static boolean unparent(EditorState state, int childIndex) {
        return withScene(state, scene -> push(state, scene, unparentEntry(scene, childIndex)));
    }

    /** One undo step; returns the new track's index. */
    public static int addNull(EditorState state, int tick, CameraKeyframe view) {
        return withScene(state, scene -> {
            int index = scene.keyframeTracks.size();
            push(state, scene, addNullEntry(scene, tick, view));
            nameNull(scene, index);
            return index;
        });
    }

    // ------------------------------------------------------------------ helpers

    private static <T> T withScene(EditorState state, Function<EditorScene, T> body) {
        long stamp = state.acquireWrite();
        try {
            return body.apply(state.getCurrentScene(stamp));
        } finally {
            state.release(stamp);
        }
    }

    private static boolean push(EditorState state, EditorScene scene, @Nullable EditorSceneHistoryEntry entry) {
        if (entry == null) {
            return false;
        }
        scene.push(entry);
        state.markDirty();
        return true;
    }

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

    private static EditorSceneHistoryEntry marks(int index, KeyframeTrack track, String description, Consumer<Keyframe> mark) {
        List<EditorSceneHistoryAction> undo = new ArrayList<>();
        List<EditorSceneHistoryAction> redo = new ArrayList<>();
        for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
            Keyframe next = entry.getValue().copy();
            mark.accept(next);
            undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, entry.getKey(), entry.getValue().copy()));
            redo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, entry.getKey(), next));
        }
        return new EditorSceneHistoryEntry(undo, redo, description);
    }
}
