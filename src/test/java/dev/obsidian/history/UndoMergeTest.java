package dev.obsidian.history;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UndoMergeTest {

    @Test
    void redoInStepOrderUndoInReverseStepOrder() {
        UndoMerge.Combined<String> combined = UndoMerge.combine(List.of(
            new UndoMerge.Step<>(List.of("u1a", "u1b"), List.of("r1a", "r1b")),
            new UndoMerge.Step<>(List.of("u2"), List.of("r2")),
            new UndoMerge.Step<>(List.of("u3"), List.of("r3a", "r3b"))
        ));
        assertEquals(List.of("u3", "u2", "u1a", "u1b"), combined.undo());
        assertEquals(List.of("r1a", "r1b", "r2", "r3a", "r3b"), combined.redo());
    }

    @Test
    void combinedStepRestoresTheSameStateAsSeparateUndos() {
        // Model: a list; "+x" appends x, "-x" removes the last x.
        List<UndoMerge.Step<String>> steps = List.of(
            new UndoMerge.Step<>(List.of("-a"), List.of("+a")),
            new UndoMerge.Step<>(List.of("-c", "-b"), List.of("+b", "+c")), // a valid undo for this step reverses its own redo
            new UndoMerge.Step<>(List.of("-d"), List.of("+d"))
        );
        List<String> state = new ArrayList<>(List.of("start"));
        UndoMerge.Combined<String> combined = UndoMerge.combine(steps);
        combined.redo().forEach(action -> apply(state, action));
        assertEquals(List.of("start", "a", "b", "c", "d"), state);
        combined.undo().forEach(action -> apply(state, action));
        assertEquals(List.of("start"), state);
    }

    @Test
    void singleAndEmpty() {
        UndoMerge.Combined<String> one = UndoMerge.combine(List.of(new UndoMerge.Step<>(List.of("u"), List.of("r"))));
        assertEquals(List.of("u"), one.undo());
        assertEquals(List.of("r"), one.redo());
        UndoMerge.Combined<String> none = UndoMerge.combine(List.of());
        assertEquals(List.of(), none.undo());
        assertEquals(List.of(), none.redo());
    }

    private static void apply(List<String> state, String action) {
        String value = action.substring(1);
        if (action.startsWith("+")) {
            state.add(value);
        } else {
            assertEquals(value, state.remove(state.size() - 1), "undo order");
        }
    }
}
