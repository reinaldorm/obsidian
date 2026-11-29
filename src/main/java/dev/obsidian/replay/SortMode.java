package dev.obsidian.replay;

import java.util.Comparator;

/**
 * Ways to order replays. Each comparator is the ascending order; the browser reverses it for descending.
 */
public enum SortMode {
    CREATED("Date", Comparator.comparingLong(ReplayItem::createdMillis)),
    NAME("Name", Comparator.comparing(ReplayItem::name, NaturalOrder.INSTANCE)),
    WORLD("World", Comparator.comparing(ReplayItem::worldName, Comparator.nullsFirst(NaturalOrder.INSTANCE))),
    DURATION("Length", Comparator.comparingInt(ReplayItem::durationTicks)),
    SIZE("Size", Comparator.comparingLong(ReplayItem::fileSizeBytes));

    private final String label;
    @SuppressWarnings("rawtypes")
    private final Comparator ascending;

    SortMode(String label, Comparator<ReplayItem<?>> ascending) {
        this.label = label;
        this.ascending = ascending;
    }

    public String label() {
        return this.label;
    }

    @SuppressWarnings("unchecked")
    public <T> Comparator<ReplayItem<T>> comparator(boolean descending) {
        Comparator<ReplayItem<T>> base = (Comparator<ReplayItem<T>>) this.ascending;
        if (descending) {
            base = base.reversed();
        }
        // Stable tie-break so equal items never jump around between refreshes.
        return base.thenComparing(ReplayItem::key, NaturalOrder.INSTANCE);
    }

    public SortMode next() {
        SortMode[] values = values();
        return values[(this.ordinal() + 1) % values.length];
    }
}
