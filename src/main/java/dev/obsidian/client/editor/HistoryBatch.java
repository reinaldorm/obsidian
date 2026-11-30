package dev.obsidian.client.editor;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import dev.obsidian.history.UndoMerge;
import dev.obsidian.mixin.flashback.EditorSceneAccessor;
import dev.obsidian.mixin.flashback.EditorSceneHistoryAccessor;

import java.util.ArrayList;
import java.util.List;

/**
 * Groups the undo steps Flashback records during one user action into a single step. Used for paste, which Flashback
 * records once per pasted track. Steps are pushed (and applied) normally while the batch is open; closing it merges
 * the steps recorded since it opened.
 */
public final class HistoryBatch {

    private static boolean open;
    private static int pushes;

    private HistoryBatch() {
    }

    public static void begin() {
        open = true;
        pushes = 0;
    }

    /** Called after every successful push to an editor scene's history. */
    public static void onPush() {
        if (open) {
            pushes++;
        }
    }

    /** Closes the batch; merges its steps when there are two or more. Safe to call when no batch is open. */
    public static void end(EditorScene scene) {
        if (!open) {
            return;
        }
        open = false;
        int count = pushes;
        pushes = 0;
        if (count < 2 || scene == null) {
            return;
        }

        EditorSceneHistoryAccessor history = (EditorSceneHistoryAccessor) ((EditorSceneAccessor) scene).obsidian$getHistory();
        List<EditorSceneHistoryEntry> entries = history.obsidian$getEntries();
        int position = history.obsidian$getPosition();
        int first = position - count;
        if (first < 0 || position > entries.size()) {
            return; // history doesn't look like we expect; leave it alone
        }

        List<EditorSceneHistoryEntry> batch = new ArrayList<>(entries.subList(first, position));
        List<UndoMerge.Step<EditorSceneHistoryAction>> steps = new ArrayList<>(batch.size());
        for (EditorSceneHistoryEntry entry : batch) {
            steps.add(new UndoMerge.Step<>(entry.undo(), entry.redo()));
        }
        UndoMerge.Combined<EditorSceneHistoryAction> combined = UndoMerge.combine(steps);
        int keyframes = 0;
        for (EditorSceneHistoryAction action : combined.redo()) {
            if (action instanceof EditorSceneHistoryAction.SetKeyframe) {
                keyframes++;
            }
        }

        entries.subList(first, position).clear();
        entries.add(first, new EditorSceneHistoryEntry(combined.undo(), combined.redo(), "Pasted " + keyframes + " keyframe(s)"));
        history.obsidian$setPosition(first + 1);
    }
}
