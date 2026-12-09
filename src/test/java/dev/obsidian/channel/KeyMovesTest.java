package dev.obsidian.channel;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyMovesTest {

    private static final List<String> ALL = List.of("x", "y", "z");

    private static Map<Integer, Set<String>> keyed(Object... tickAndSet) {
        Map<Integer, Set<String>> map = new HashMap<>();
        for (int i = 0; i < tickAndSet.length; i += 2) {
            @SuppressWarnings("unchecked")
            Set<String> set = (Set<String>) tickAndSet[i + 1];
            map.put((Integer) tickAndSet[i], set);
        }
        return map;
    }

    @Test
    void movingOneChannelSplitsTheKeyframe() {
        KeyMoves.Plan plan = KeyMoves.plan(keyed(0, null, 20, null), ALL, List.of(new KeyMoves.Move("x", 20)), 5);
        assertEquals(Set.of("y", "z"), plan.masks().get(20));
        assertEquals(Set.of("x"), plan.masks().get(25));
        assertEquals(Map.of(25, 20), plan.createdFrom());
        assertEquals(Map.of("x", 20), plan.valueFrom().get(25));
        assertTrue(plan.removed().isEmpty());
    }

    @Test
    void movingEveryChannelMovesTheWholeKeyframe() {
        List<KeyMoves.Move> all = List.of(new KeyMoves.Move("x", 20), new KeyMoves.Move("y", 20), new KeyMoves.Move("z", 20));
        KeyMoves.Plan plan = KeyMoves.plan(keyed(0, null, 20, null), ALL, all, -5);
        assertEquals(Set.of(20), plan.removed());
        assertEquals(Set.of("x", "y", "z"), plan.masks().get(15));
        assertEquals(Map.of(15, 20), plan.createdFrom());
    }

    @Test
    void aKeyCanJoinAnExistingKeyframeWhereItsChannelIsUnkeyed() {
        KeyMoves.Plan plan = KeyMoves.plan(keyed(0, Set.of("x", "y", "z"), 10, Set.of("y"), 20, Set.of("x", "y", "z")), ALL,
            List.of(new KeyMoves.Move("x", 20)), -10);
        assertEquals(Set.of("x", "y"), plan.masks().get(10));
        assertTrue(plan.createdFrom().isEmpty());
        assertEquals(Set.of("y", "z"), plan.masks().get(20));
    }

    @Test
    void theLastKeyLeavingAKeyframeRemovesIt() {
        KeyMoves.Plan plan = KeyMoves.plan(keyed(0, Set.of("x", "y", "z"), 10, Set.of("y"), 20, Set.of("x", "y", "z")), ALL,
            List.of(new KeyMoves.Move("y", 10)), 3);
        assertEquals(Set.of(10), plan.removed());
        assertEquals(Set.of("y"), plan.masks().get(13));
    }

    @Test
    void collisionsAndInvalidMovesAreRejected() {
        Map<Integer, Set<String>> track = keyed(0, null, 10, Set.of("x"), 20, null);
        assertNull(KeyMoves.plan(track, ALL, List.of(new KeyMoves.Move("x", 10)), 10)); // lands on x at 20
        assertNull(KeyMoves.plan(track, ALL, List.of(new KeyMoves.Move("y", 10)), 1)); // y isn't keyed at 10
        assertNull(KeyMoves.plan(track, ALL, List.of(new KeyMoves.Move("x", 0)), -1)); // before tick 0
        assertNull(KeyMoves.plan(track, ALL, List.of(), 3));
        assertNull(KeyMoves.plan(track, ALL, List.of(new KeyMoves.Move("x", 10)), 0));
    }

    @Test
    void keysMovingTogetherCanPassEachOther() {
        // x at 10 and x at 20 both move by +10: 10 -> 20 is fine because 20 leaves at the same time.
        Map<Integer, Set<String>> track = keyed(10, Set.of("x"), 20, Set.of("x"), 40, null);
        KeyMoves.Plan plan = KeyMoves.plan(track, ALL, List.of(new KeyMoves.Move("x", 10), new KeyMoves.Move("x", 20)), 10);
        assertEquals(Set.of(10), plan.removed());
        assertEquals(Set.of("x"), plan.masks().get(20));
        assertEquals(Set.of("x"), plan.masks().get(30));
        assertEquals(Map.of("x", 10), plan.valueFrom().get(20));
    }
}
