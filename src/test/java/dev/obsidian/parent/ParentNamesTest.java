package dev.obsidian.parent;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ParentNamesTest {

    @Test
    void firstNullIsNullOne() {
        assertEquals("Null 1", ParentNames.nextNullName(Set.of()));
    }

    @Test
    void skipsTakenNamesAndFillsGaps() {
        assertEquals("Null 2", ParentNames.nextNullName(List.of("Null 1", "Camera")));
        assertEquals("Null 2", ParentNames.nextNullName(Set.of("Null 1", "Null 3")));
        assertEquals("Null 4", ParentNames.nextNullName(Set.of("Null 1", "Null 2", "Null 3")));
    }

    @Test
    void otherNamesDontCount() {
        assertEquals("Null 1", ParentNames.nextNullName(Set.of("Null", "null 1", "Null 1 copy")));
    }
}
