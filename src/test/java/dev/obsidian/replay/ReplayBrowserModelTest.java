package dev.obsidian.replay;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReplayBrowserModelTest {

    private ReplayBrowserModel<String> model;

    private static ReplayItem<String> replay(String key, String name, String world, long created, int ticks, long size) {
        return ReplayItem.replay(key, name, world, created, ticks, size, ReplayItem.Status.OK, null, key);
    }

    private List<String> keys() {
        return this.model.visible().stream().map(ReplayItem::key).toList();
    }

    @BeforeEach
    void setUp() {
        this.model = new ReplayBrowserModel<>(SortMode.CREATED, true);
        this.model.setItems(List.of(
            replay("a.zip", "Clip 2", "Survival", 300, 200, 50),
            replay("b.zip", "Clip 10", "Creative", 100, 6000, 900),
            replay("c.zip", "Boat race", null, 200, 20, 10),
            ReplayItem.folder("zfolder", "Zeta", 0, 3, "zfolder"),
            ReplayItem.folder("afolder", "alpha", 0, 1, "afolder")
        ));
    }

    @Test
    void foldersFirstThenNewestReplays() {
        assertEquals(List.of("afolder", "zfolder", "a.zip", "c.zip", "b.zip"), keys());
    }

    @Test
    void sortsByNameNaturallyAscending() {
        this.model.setSort(SortMode.NAME, false);
        assertEquals(List.of("afolder", "zfolder", "c.zip", "a.zip", "b.zip"), keys());
    }

    @Test
    void sortsByDurationDescending() {
        this.model.setSort(SortMode.DURATION, true);
        assertEquals(List.of("b.zip", "a.zip", "c.zip"), keys().subList(2, 5));
    }

    @Test
    void sortsBySizeAscending() {
        this.model.setSort(SortMode.SIZE, false);
        assertEquals(List.of("c.zip", "a.zip", "b.zip"), keys().subList(2, 5));
    }

    @Test
    void worldSortKeepsReplaysWithoutWorld() {
        this.model.setSort(SortMode.WORLD, false);
        assertEquals(List.of("c.zip", "b.zip", "a.zip"), keys().subList(2, 5));
    }

    @Test
    void queryMatchesNameKeyAndWorldCaseInsensitive() {
        this.model.setQuery("CREAT");
        assertEquals(List.of("b.zip"), keys());
        this.model.setQuery("c.zip");
        assertEquals(List.of("c.zip"), keys());
        this.model.setQuery("  clip ");
        assertEquals(List.of("a.zip", "b.zip"), keys());
    }

    @Test
    void countsReplaysNotFolders() {
        assertEquals(3, this.model.totalReplays());
        assertFalse(this.model.isEmptyLibrary());
    }

    @Test
    void emptyLibraryOnlyAfterLoad() {
        ReplayBrowserModel<String> fresh = new ReplayBrowserModel<>(SortMode.CREATED, true);
        assertFalse(fresh.isLoaded());
        assertFalse(fresh.isEmptyLibrary());
        fresh.setItems(List.of());
        assertTrue(fresh.isEmptyLibrary());
    }

    @Test
    void selectionSurvivesResortAndDropsWhenFilteredOut() {
        this.model.selectIndex(2);
        assertEquals("a.zip", this.model.selected().key());
        this.model.setSort(SortMode.NAME, false);
        assertEquals("a.zip", this.model.selected().key());
        assertEquals(3, this.model.selectedIndex());
        this.model.setQuery("boat");
        assertNull(this.model.selected());
        this.model.setQuery("");
        assertNull(this.model.selected());
    }

    @Test
    void moveSelectionClampsAndStartsAtTop() {
        this.model.moveSelection(1);
        assertEquals(0, this.model.selectedIndex());
        this.model.moveSelection(-5);
        assertEquals(0, this.model.selectedIndex());
        this.model.moveSelection(99);
        assertEquals(4, this.model.selectedIndex());
    }

    @Test
    void moveSelectionOnEmptyListDoesNothing() {
        this.model.setQuery("nothing matches this");
        this.model.moveSelection(1);
        assertNull(this.model.selected());
    }
}
