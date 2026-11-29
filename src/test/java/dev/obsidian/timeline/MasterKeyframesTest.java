package dev.obsidian.timeline;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MasterKeyframesTest {

    @Test
    void oneMasterPerDistinctTick() {
        List<Set<Integer>> tracks = List.of(Set.of(10, 40), Set.of(10), Set.of(), Set.of(25, 40));
        assertArrayEquals(new int[]{10, 25, 40}, MasterKeyframes.masterTicks(tracks));
    }

    @Test
    void singleKeyframeStillGetsAMaster() {
        assertArrayEquals(new int[]{7}, MasterKeyframes.masterTicks(List.of(Set.of(7))));
        assertArrayEquals(new int[]{}, MasterKeyframes.masterTicks(List.of(Set.of(), Set.of())));
    }

    @Test
    void tracksAtExactTickOnly() {
        List<Set<Integer>> tracks = List.of(Set.of(10, 40), Set.of(11), Set.of(10), Set.of(40));
        assertEquals(List.of(0, 2), MasterKeyframes.tracksAt(10, tracks));
        assertEquals(List.of(1), MasterKeyframes.tracksAt(11, tracks));
        assertEquals(List.of(), MasterKeyframes.tracksAt(12, tracks));
    }

    @Test
    void movingSomeKeyframesKeepsTheOldMasterAndCreatesANewOne() {
        // 5 tracks with a keyframe at tick 20; 3 of them are moved to tick 50.
        List<Set<Integer>> before = List.of(Set.of(20), Set.of(20), Set.of(20), Set.of(20), Set.of(20));
        assertArrayEquals(new int[]{20}, MasterKeyframes.masterTicks(before));
        List<Set<Integer>> after = List.of(Set.of(50), Set.of(20), Set.of(50), Set.of(20), Set.of(50));
        assertArrayEquals(new int[]{20, 50}, MasterKeyframes.masterTicks(after));
        assertEquals(List.of(1, 3), MasterKeyframes.tracksAt(20, after));
        assertEquals(List.of(0, 2, 4), MasterKeyframes.tracksAt(50, after));
    }

    @Test
    void movingAllKeyframesMovesTheMaster() {
        List<Set<Integer>> after = List.of(Set.of(50), Set.of(50));
        assertArrayEquals(new int[]{50}, MasterKeyframes.masterTicks(after));
    }

    @Test
    void hitTestPicksClosestWithinRadius() {
        int[] ticks = {10, 20, 30};
        // 1 tick = 4 px, starting at x = 100
        assertEquals(20, MasterKeyframes.hitTest(ticks, t -> 100 + t * 4, 182, 8));
        assertEquals(10, MasterKeyframes.hitTest(ticks, t -> 100 + t * 4, 135, 8));
        assertEquals(-1, MasterKeyframes.hitTest(ticks, t -> 100 + t * 4, 160, 8));
        assertEquals(-1, MasterKeyframes.hitTest(new int[0], t -> t, 0, 8));
    }

    @Test
    void frameTracksSelectionPerTick() {
        MasterKeyframes.Frame frame = new MasterKeyframes.Frame();
        frame.add(50, true);
        frame.add(50, true);
        frame.add(20, true);
        frame.add(20, false);
        assertArrayEquals(new int[]{20, 50}, frame.ticks());
        assertTrue(frame.isSelected(50));
        assertFalse(frame.isSelected(20)); // partly selected
        assertFalse(frame.isSelected(99));
        frame.clear();
        assertArrayEquals(new int[]{}, frame.ticks());
    }
}
