package dev.obsidian.history;

import java.util.ArrayList;
import java.util.List;

/**
 * Combines several consecutive undo-history steps into one, so a single user action that Flashback records as many
 * steps (e.g. pasting into several tracks) undoes in one go.
 *
 * <p>Redo replays the steps in order; undo must reverse the last step first, so the combined undo list is the steps'
 * undo lists in reverse step order (each list keeps its own internal order).
 */
public final class UndoMerge {

    private UndoMerge() {
    }

    /** Combined actions for {@code steps}, oldest first. */
    public static <A> Combined<A> combine(List<Step<A>> steps) {
        List<A> undo = new ArrayList<>();
        List<A> redo = new ArrayList<>();
        for (int i = steps.size() - 1; i >= 0; i--) {
            undo.addAll(steps.get(i).undo());
        }
        for (Step<A> step : steps) {
            redo.addAll(step.redo());
        }
        return new Combined<>(undo, redo);
    }

    /** One recorded step: actions that undo it and actions that redo it. */
    public record Step<A>(List<A> undo, List<A> redo) {
    }

    /** The merged step. */
    public record Combined<A>(List<A> undo, List<A> redo) {
    }
}
