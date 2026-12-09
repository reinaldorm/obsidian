package dev.obsidian.client.curve;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.types.SpeedKeyframeType;
import com.moulberry.flashback.keyframe.types.TimeOfDayKeyframeType;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.curve.EaseHolder;
import dev.obsidian.mixin.flashback.TimelineWindowAccessor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads the segments the graph editor works on (the outgoing segment of every selected keyframe that has a next
 * keyframe) and changes their curves through Flashback's undo history.
 */
public final class CurveEditing {

    /** A selected keyframe whose outgoing segment can carry a curve. */
    public record Target(int trackIndex, int tick, int nextTick, KeyframeType<?> type, String trackName,
                         @Nullable CubicBezierEase ease, String presetName, String startRightSide, String endLeftSide,
                         boolean overshootSensitive) {
    }

    /**
     * What the graph editor should show: editable segments, plus how many keyframes were selected at all, and whether
     * any target is on a track with separate channels (where this shared curve only shapes values without their own).
     */
    public record Selection(List<Target> targets, int selectedKeyframes, boolean anyInterpolating, boolean anySeparate) {
        public boolean isEmpty() {
            return this.targets.isEmpty();
        }
    }

    private static List<Snapshot> dragSnapshots = List.of();

    private record Snapshot(KeyframeType<?> type, int trackIndex, int tick, Keyframe before) {
    }

    private CurveEditing() {
    }

    public static Selection selection() {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) {
            return new Selection(List.of(), 0, false, false);
        }
        List<SelectedKeyframes> selected = new ArrayList<>(TimelineWindowAccessor.obsidian$getSelected());
        List<Target> targets = new ArrayList<>();
        int count = 0;
        boolean anyInterpolating = false;
        boolean anySeparate = false;
        long stamp = state.acquireRead();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (SelectedKeyframes selection : selected) {
                int index = selection.trackIndex();
                if (index < 0 || index >= scene.keyframeTracks.size()) {
                    continue;
                }
                KeyframeTrack track = scene.keyframeTracks.get(index);
                int[] ticks = selection.keyframeTicks().toIntArray();
                java.util.Arrays.sort(ticks);
                for (int tick : ticks) {
                    Keyframe keyframe = track.keyframesByTick.get(tick);
                    if (keyframe == null) {
                        continue;
                    }
                    count++;
                    if (!track.keyframeType.allowChangingInterpolationType()) {
                        continue;
                    }
                    anyInterpolating = true;
                    Map.Entry<Integer, Keyframe> next = track.keyframesByTick.higherEntry(tick);
                    if (next == null) {
                        continue;
                    }
                    String name = track.customName != null ? track.customName : track.keyframeType.name();
                    boolean sensitive = track.keyframeType == TimeOfDayKeyframeType.INSTANCE
                        || track.keyframeType == SpeedKeyframeType.INSTANCE;
                    anySeparate |= ChannelKeyframes.isSeparate(track);
                    targets.add(new Target(index, tick, next.getKey(), track.keyframeType, name,
                        CurveKeyframes.get(keyframe), keyframe.interpolationType().text(),
                        keyframe.interpolationType().rightSide.name(), next.getValue().interpolationType().leftSide.name(),
                        sensitive));
                }
            }
        } finally {
            state.release(stamp);
        }
        return new Selection(targets, count, anyInterpolating, anySeparate);
    }

    /** Sets (or with null, removes) the curve on every target as one undoable step. */
    public static void apply(List<Target> targets, @Nullable CubicBezierEase ease, String description) {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null || targets.isEmpty()) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            List<EditorSceneHistoryAction> undo = new ArrayList<>();
            List<EditorSceneHistoryAction> redo = new ArrayList<>();
            for (Target target : targets) {
                Keyframe keyframe = keyframeAt(scene, target.trackIndex(), target.tick());
                if (keyframe == null) {
                    continue;
                }
                Keyframe changed = keyframe.copy();
                CurveKeyframes.set(changed, ease);
                undo.add(new EditorSceneHistoryAction.SetKeyframe(target.type(), target.trackIndex(), target.tick(), keyframe.copy()));
                redo.add(new EditorSceneHistoryAction.SetKeyframe(target.type(), target.trackIndex(), target.tick(), changed));
            }
            scene.push(new EditorSceneHistoryEntry(undo, redo, description));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
    }

    // ------------------------------------------------------------------ live dragging

    /** Remembers the targets' keyframes before a drag, so the whole drag becomes one undo step. */
    public static void beginDrag(List<Target> targets) {
        EditorState state = EditorStateManager.getCurrent();
        List<Snapshot> snapshots = new ArrayList<>();
        if (state != null) {
            long stamp = state.acquireRead();
            try {
                EditorScene scene = state.getCurrentScene(stamp);
                for (Target target : targets) {
                    Keyframe keyframe = keyframeAt(scene, target.trackIndex(), target.tick());
                    if (keyframe != null) {
                        snapshots.add(new Snapshot(target.type(), target.trackIndex(), target.tick(), keyframe.copy()));
                    }
                }
            } finally {
                state.release(stamp);
            }
        }
        dragSnapshots = snapshots;
    }

    public static boolean isDragging() {
        return !dragSnapshots.isEmpty();
    }

    /** Shows {@code ease} on the dragged keyframes right away (no undo step yet). */
    public static void dragTo(CubicBezierEase ease) {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null || dragSnapshots.isEmpty()) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (Snapshot snapshot : dragSnapshots) {
                Keyframe keyframe = keyframeAt(scene, snapshot.trackIndex(), snapshot.tick());
                if (keyframe != null) {
                    ((EaseHolder) keyframe).obsidian$setEase(ease);
                }
            }
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
    }

    /** Ends a drag; with a curve, records the whole drag as one undo step ({@code description}). */
    public static void endDrag(@Nullable CubicBezierEase finalEase, boolean changed, String description) {
        List<Snapshot> snapshots = dragSnapshots;
        dragSnapshots = List.of();
        EditorState state = EditorStateManager.getCurrent();
        if (state == null || snapshots.isEmpty() || !changed) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            List<EditorSceneHistoryAction> undo = new ArrayList<>();
            List<EditorSceneHistoryAction> redo = new ArrayList<>();
            for (Snapshot snapshot : snapshots) {
                Keyframe keyframe = keyframeAt(scene, snapshot.trackIndex(), snapshot.tick());
                if (keyframe == null) {
                    continue;
                }
                Keyframe after = snapshot.before().copy();
                CurveKeyframes.set(after, finalEase);
                undo.add(new EditorSceneHistoryAction.SetKeyframe(snapshot.type(), snapshot.trackIndex(), snapshot.tick(), snapshot.before()));
                redo.add(new EditorSceneHistoryAction.SetKeyframe(snapshot.type(), snapshot.trackIndex(), snapshot.tick(), after));
            }
            scene.push(new EditorSceneHistoryEntry(undo, redo, description));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
    }

    /**
     * Undo / redo in the current scene. Flashback only handles Ctrl+Z / Ctrl+Y while its Timeline tab is drawn, so
     * the Graph Editor tab calls these itself.
     */
    public static void undo() {
        history(true);
    }

    public static void redo() {
        history(false);
    }

    private static void history(boolean undo) {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            if (undo) {
                scene.undo(com.moulberry.flashback.editor.ui.ReplayUI::setInfoOverlayShort);
            } else {
                scene.redo(com.moulberry.flashback.editor.ui.ReplayUI::setInfoOverlayShort);
            }
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
    }

    @Nullable
    private static Keyframe keyframeAt(EditorScene scene, int trackIndex, int tick) {
        if (trackIndex < 0 || trackIndex >= scene.keyframeTracks.size()) {
            return null;
        }
        return scene.keyframeTracks.get(trackIndex).keyframesByTick.get(tick);
    }

    /** Makes a paused replay re-apply keyframes, so the viewport shows the edit immediately. */
    private static void refreshReplay() {
        ReplayServer server = Flashback.getReplayServer();
        if (server != null) {
            server.forceApplyKeyframes.set(true);
        }
    }
}
