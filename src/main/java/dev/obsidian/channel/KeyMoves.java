package dev.obsidian.channel;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Plans moving channel keys in time on one track, at the level of keyed-channel sets ({@code docs/channels-plan.md},
 * PR F2). A key leaves its keyframe (which is removed when nothing stays keyed there) and lands on the keyframe at the
 * target tick (which is created from the source keyframe when there is none). Moving every channel of a keyframe
 * moves the whole keyframe, so linked tracks use the same plan.
 */
public final class KeyMoves {

    private KeyMoves() {
    }

    /** One key to move: a channel's key at {@code from}. */
    public record Move(String channel, int from) {
    }

    /**
     * The outcome per tick: the new keyed set of every keyframe that changes or appears, the keyframes removed, where
     * each created keyframe is copied from, and where each moved key's value comes from.
     */
    public record Plan(Map<Integer, Set<String>> masks, Set<Integer> removed, Map<Integer, Integer> createdFrom,
                       Map<Integer, Map<String, Integer>> valueFrom) {
    }

    /**
     * @param keyed keyed channels per keyframe tick (null set = every channel in {@code all})
     * @return the plan, or null when a key would land on another key of the same channel, before tick 0, or the move
     *     is empty
     */
    @Nullable
    public static Plan plan(Map<Integer, Set<String>> keyed, Collection<String> all, List<Move> moves, int delta) {
        if (moves.isEmpty() || delta == 0) {
            return null;
        }
        TreeMap<Integer, Set<String>> state = new TreeMap<>();
        keyed.forEach((tick, set) -> state.put(tick, new TreeSet<>(set == null ? all : set)));
        Set<Move> unique = new LinkedHashSet<>(moves);
        for (Move move : unique) {
            Set<String> at = state.get(move.from());
            if (at == null || !at.remove(move.channel())) {
                return null; // not a key
            }
        }
        Map<Integer, Integer> createdFrom = new HashMap<>();
        Map<Integer, Map<String, Integer>> valueFrom = new HashMap<>();
        for (Move move : unique) {
            int to = move.from() + delta;
            if (to < 0) {
                return null;
            }
            Set<String> at = state.get(to);
            if (at == null || (at.isEmpty() && !keyed.containsKey(to))) {
                at = new TreeSet<>();
                state.put(to, at);
                if (!keyed.containsKey(to)) {
                    createdFrom.putIfAbsent(to, move.from());
                }
            }
            if (!at.add(move.channel())) {
                return null; // another key of this channel is there
            }
            valueFrom.computeIfAbsent(to, k -> new HashMap<>()).put(move.channel(), move.from());
        }
        Map<Integer, Set<String>> masks = new HashMap<>();
        Set<Integer> removed = new TreeSet<>();
        for (Map.Entry<Integer, Set<String>> entry : state.entrySet()) {
            int tick = entry.getKey();
            Set<String> now = entry.getValue();
            Set<String> before = keyed.containsKey(tick) ? (keyed.get(tick) == null ? Set.copyOf(all) : keyed.get(tick)) : null;
            if (now.isEmpty()) {
                if (before != null) {
                    removed.add(tick);
                }
            } else if (before == null || !before.equals(now) || valueFrom.containsKey(tick)) {
                masks.put(tick, ChannelMask.of(now));
            }
        }
        return new Plan(masks, removed, createdFrom, valueFrom);
    }
}
