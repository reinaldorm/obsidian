package dev.obsidian.replay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * State of the replay browser: all items, the search query, sort order and selection.
 * Folders always come first (by name), then replays in the chosen order.
 */
public final class ReplayBrowserModel<T> {

    private List<ReplayItem<T>> allItems = List.of();
    private List<ReplayItem<T>> visible = List.of();
    private String query = "";
    private SortMode sortMode;
    private boolean descending;
    private String selectedKey;
    private boolean loaded;

    public ReplayBrowserModel(SortMode sortMode, boolean descending) {
        this.sortMode = Objects.requireNonNull(sortMode);
        this.descending = descending;
    }

    public void setItems(List<ReplayItem<T>> items) {
        this.allItems = List.copyOf(items);
        this.loaded = true;
        this.refresh();
    }

    public boolean isLoaded() {
        return this.loaded;
    }

    public void setQuery(String query) {
        this.query = query == null ? "" : query;
        this.refresh();
    }

    public String query() {
        return this.query;
    }

    public void setSort(SortMode mode, boolean descending) {
        this.sortMode = Objects.requireNonNull(mode);
        this.descending = descending;
        this.refresh();
    }

    public SortMode sortMode() {
        return this.sortMode;
    }

    public boolean descending() {
        return this.descending;
    }

    /** Items matching the query, in display order. */
    public List<ReplayItem<T>> visible() {
        return this.visible;
    }

    /** Number of replays (not folders) in the library, ignoring the query. */
    public int totalReplays() {
        int count = 0;
        for (ReplayItem<T> item : this.allItems) {
            if (!item.isFolder()) {
                count++;
            }
        }
        return count;
    }

    public boolean isEmptyLibrary() {
        return this.loaded && this.allItems.isEmpty();
    }

    public ReplayItem<T> selected() {
        int index = this.selectedIndex();
        return index < 0 ? null : this.visible.get(index);
    }

    public int selectedIndex() {
        if (this.selectedKey == null) {
            return -1;
        }
        for (int i = 0; i < this.visible.size(); i++) {
            if (this.visible.get(i).key().equals(this.selectedKey)) {
                return i;
            }
        }
        return -1;
    }

    public void select(ReplayItem<T> item) {
        this.selectedKey = item == null ? null : item.key();
    }

    public void selectIndex(int index) {
        if (index < 0 || index >= this.visible.size()) {
            this.selectedKey = null;
        } else {
            this.selectedKey = this.visible.get(index).key();
        }
    }

    /** Moves the selection by {@code delta} rows, clamped to the list. Selects the first row if nothing is selected. */
    public void moveSelection(int delta) {
        if (this.visible.isEmpty()) {
            return;
        }
        int current = this.selectedIndex();
        int target = current < 0 ? 0 : Math.max(0, Math.min(this.visible.size() - 1, current + delta));
        this.selectIndex(target);
    }

    private void refresh() {
        String lowered = this.query.trim().toLowerCase(Locale.ROOT);
        List<ReplayItem<T>> folders = new ArrayList<>();
        List<ReplayItem<T>> replays = new ArrayList<>();
        for (ReplayItem<T> item : this.allItems) {
            if (!item.matches(lowered)) {
                continue;
            }
            (item.isFolder() ? folders : replays).add(item);
        }
        folders.sort((a, b) -> NaturalOrder.INSTANCE.compare(a.name(), b.name()));
        replays.sort(this.sortMode.comparator(this.descending));

        List<ReplayItem<T>> result = new ArrayList<>(folders.size() + replays.size());
        result.addAll(folders);
        result.addAll(replays);
        this.visible = Collections.unmodifiableList(result);
        // Selection survives re-sorting; it is dropped when the item is filtered out.
        if (this.selectedIndex() < 0) {
            this.selectedKey = null;
        }
    }
}
