package dev.obsidian.channel;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

/** Keyed-channel sets ({@link ChannelHolder#obsidian$getKeyed()}): null means every channel is keyed. */
public final class ChannelMask {

    private ChannelMask() {
    }

    public static boolean isKeyed(@Nullable Set<String> mask, String channel) {
        return mask == null || mask.contains(channel);
    }

    /** An unmodifiable, sorted copy (stable JSON order and equality). */
    /** Some, but not all, of {@code all} are keyed (null = every channel keyed; an empty {@code all} is never partial). */
    public static boolean isPartial(@Nullable Set<String> mask, Collection<String> all) {
        return mask != null && !all.isEmpty() && !mask.containsAll(all);
    }

    public static Set<String> of(Collection<String> channels) {
        return Collections.unmodifiableSet(new TreeSet<>(channels));
    }

    /** {@code mask} with {@code channel} keyed; a null mask (all keyed) stays null. */
    @Nullable
    public static Set<String> with(@Nullable Set<String> mask, String channel) {
        if (mask == null || mask.contains(channel)) {
            return mask;
        }
        TreeSet<String> next = new TreeSet<>(mask);
        next.add(channel);
        return Collections.unmodifiableSet(next);
    }

    /** {@code mask} without {@code channel}; a null mask is first expanded to {@code all}. */
    public static Set<String> without(@Nullable Set<String> mask, Collection<String> all, String channel) {
        TreeSet<String> next = new TreeSet<>(mask == null ? all : mask);
        next.remove(channel);
        return Collections.unmodifiableSet(next);
    }
}
