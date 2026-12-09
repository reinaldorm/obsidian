package dev.obsidian.client.channel;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.channel.ChannelMask;
import dev.obsidian.channel.KeyMoves;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.client.graph.ValueChannels;
import dev.obsidian.curve.CubicBezierEase;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Key edits from the Graph Editor (PR F2 of {@code docs/channels-plan.md}): moving keys in time, adding and deleting
 * keys. On a separate track they act on single channels; on a linked track on whole keyframes. Each is one undo step;
 * filled-in values are fixed by {@link ChannelHistory} when the step is pushed.
 */
public final class ChannelEditing {

    private ChannelEditing() {
    }

    /** Keyed channels per tick of a track (null = all), as {@link KeyMoves} expects. */
    public static Map<Integer, Set<String>> keyedByTick(KeyframeTrack track) {
        Map<Integer, Set<String>> keyed = new HashMap<>();
        track.keyframesByTick.forEach((tick, keyframe) -> keyed.put(tick, ChannelKeyframes.keyed(keyframe)));
        return keyed;
    }

    /**
     * The moves for keys selected on a track: on a linked track every channel of each selected keyframe moves (the
     * whole keyframe), on a separate track only the selected channels.
     */
    public static List<KeyMoves.Move> movesFor(KeyframeTrack track, Map<Integer, Set<String>> selectedChannelsByTick) {
        boolean separate = ChannelKeyframes.isSeparate(track);
        List<String> all = ValueChannels.ids(track.keyframeType);
        List<KeyMoves.Move> moves = new ArrayList<>();
        selectedChannelsByTick.forEach((tick, channels) -> {
            Keyframe keyframe = track.keyframesByTick.get(tick);
            if (keyframe == null) {
                return;
            }
            for (String channel : separate ? channels : all) {
                if (all.contains(channel) && ChannelKeyframes.isKeyed(keyframe, channel)) {
                    moves.add(new KeyMoves.Move(channel, tick));
                }
            }
        });
        return moves;
    }

    /**
     * The moves for the selected keys of a track, or null if moving them by {@code delta} isn't possible (a key would
     * land on another key of its channel or before the start). For the drag preview.
     */
    @Nullable
    public static List<KeyMoves.Move> plannedMoves(EditorState state, int trackIndex,
                                                   Map<Integer, Set<String>> selectedChannelsByTick, int delta) {
        long stamp = state.acquireRead();
        try {
            KeyframeTrack track = trackAt(state.getCurrentScene(stamp), trackIndex);
            if (track == null) {
                return null;
            }
            List<KeyMoves.Move> moves = movesFor(track, selectedChannelsByTick);
            return KeyMoves.plan(keyedByTick(track), ValueChannels.ids(track.keyframeType), moves, delta) == null
                ? null : moves;
        } finally {
            state.release(stamp);
        }
    }

    /** Moves keys by {@code delta} ticks; false (nothing changes) if a key would land on another key of its channel. */
    public static boolean moveKeys(EditorState state, int trackIndex, List<KeyMoves.Move> moves, int delta) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = trackAt(scene, trackIndex);
            if (track == null) {
                return false;
            }
            boolean separate = ChannelKeyframes.isSeparate(track);
            List<String> all = ValueChannels.ids(track.keyframeType);
            KeyMoves.Plan plan = KeyMoves.plan(keyedByTick(track), all, moves, delta);
            if (plan == null) {
                return false;
            }
            Map<String, ValueChannels.Channel> byId = channelsById(track);
            TreeMap<Integer, Keyframe> next = new TreeMap<>();
            for (Map.Entry<Integer, Set<String>> entry : plan.masks().entrySet()) {
                int tick = entry.getKey();
                Keyframe base = track.keyframesByTick.containsKey(tick)
                    ? track.keyframesByTick.get(tick).copy()
                    : track.keyframesByTick.get(plan.createdFrom().get(tick)).copy();
                if (!track.keyframesByTick.containsKey(tick)) {
                    ChannelKeyframes.setEases(base, Map.of()); // channel curves arrive with their keys below
                }
                ChannelKeyframes.setKeyed(base, separate ? entry.getValue() : null);
                next.put(tick, base);
            }
            // Moved keys carry their value and their own curve: first take the curves off the keyframes they leave,
            // then put values and curves (from the original keyframes) where they land.
            for (KeyMoves.Move move : moves) {
                Keyframe stays = next.get(move.from());
                if (stays != null && ChannelKeyframes.eases(stays).containsKey(move.channel())) {
                    Map<String, CubicBezierEase> remaining = new HashMap<>(ChannelKeyframes.eases(stays));
                    remaining.remove(move.channel());
                    ChannelKeyframes.setEases(stays, remaining);
                }
            }
            plan.valueFrom().forEach((to, sources) -> sources.forEach((channel, from) -> {
                Keyframe source = track.keyframesByTick.get(from);
                Keyframe target = next.get(to);
                ValueChannels.writeRaw(byId.get(channel), target, byId.get(channel).storedIn(source));
                CubicBezierEase own = ChannelKeyframes.eases(source).get(channel);
                if (own != null) {
                    Map<String, CubicBezierEase> eases = new HashMap<>(ChannelKeyframes.eases(target));
                    eases.put(channel, own);
                    ChannelKeyframes.setEases(target, eases);
                }
            }));

            List<EditorSceneHistoryAction> undo = new ArrayList<>();
            List<EditorSceneHistoryAction> redo = new ArrayList<>();
            for (int tick : plan.removed()) {
                redo.add(new EditorSceneHistoryAction.RemoveKeyframe(track.keyframeType, trackIndex, tick));
            }
            next.forEach((tick, keyframe) -> redo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, trackIndex, tick, keyframe)));
            for (int tick : next.keySet()) {
                if (!track.keyframesByTick.containsKey(tick)) {
                    undo.add(new EditorSceneHistoryAction.RemoveKeyframe(track.keyframeType, trackIndex, tick));
                }
            }
            Set<Integer> restore = new LinkedHashSet<>(plan.removed());
            next.keySet().stream().filter(track.keyframesByTick::containsKey).forEach(restore::add);
            for (int tick : restore) {
                undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, trackIndex, tick, track.keyframesByTick.get(tick).copy()));
            }
            int keys = new LinkedHashSet<>(moves).size();
            scene.push(new EditorSceneHistoryEntry(undo, redo, separate ? "Moved " + keys + " key(s)" : "Moved keyframe(s)"));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
        return true;
    }

    /**
     * Adds a key at {@code tick}: on a separate track for {@code channel} only (keying it on an existing keyframe, or a
     * new keyframe there), on a linked track a whole keyframe holding the current values. Its value is what the curve
     * already passes through, so nothing moves. False if there's nothing to add.
     */
    public static boolean addKey(EditorState state, int trackIndex, String channel, int tick) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = trackAt(scene, trackIndex);
            if (track == null || tick < 0 || track.keyframesByTick.isEmpty()) {
                return false;
            }
            boolean separate = ChannelKeyframes.isSeparate(track);
            Keyframe existing = track.keyframesByTick.get(tick);
            Keyframe added;
            if (existing != null) {
                if (!separate || ChannelKeyframes.isKeyed(existing, channel)) {
                    return false;
                }
                added = existing.copy();
                ChannelKeyframes.setKeyed(added, ChannelMask.with(ChannelKeyframes.keyed(added), channel));
            } else {
                var template = track.keyframesByTick.floorEntry(tick);
                if (template == null) {
                    template = track.keyframesByTick.ceilingEntry(tick);
                }
                added = template.getValue().copy();
                CurveKeyframes.set(added, null);
                ChannelKeyframes.setEases(added, Map.of());
                KeyframeChange current = track.createKeyframeChange(tick, null);
                for (ValueChannels.Channel c : ValueChannels.of(track.keyframeType)) {
                    double value = separate ? ChannelKeyframes.channelValue(track.keyframeType, track.keyframesByTick, c, tick, null)
                        : c.valueOf(current);
                    ValueChannels.writeRaw(c, added, value);
                }
                ChannelKeyframes.setKeyed(added, separate ? Set.of(channel) : null);
            }
            List<EditorSceneHistoryAction> undo = new ArrayList<>();
            undo.add(existing != null
                ? new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, trackIndex, tick, existing.copy())
                : new EditorSceneHistoryAction.RemoveKeyframe(track.keyframeType, trackIndex, tick));
            List<EditorSceneHistoryAction> redo = List.of(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, trackIndex, tick, added));
            scene.push(new EditorSceneHistoryEntry(undo, new ArrayList<>(redo), separate ? "Added key" : "Added keyframe"));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
        return true;
    }

    /**
     * "Key all values here" for the selected keyframes: every partly keyed one on a separate track becomes keyed for
     * every channel, at the value it already has there (the curve between keyframes can change shape, as with any new
     * key). Returns the history entry to
     * push, or null if no selected keyframe is partly keyed. The caller holds the scene's write lock.
     */
    @Nullable
    public static EditorSceneHistoryEntry keyAllEntry(EditorScene scene, List<com.moulberry.flashback.editor.SelectedKeyframes> selections) {
        List<EditorSceneHistoryAction> undo = new ArrayList<>();
        List<EditorSceneHistoryAction> redo = new ArrayList<>();
        for (var selection : selections) {
            KeyframeTrack track = trackAt(scene, selection.trackIndex());
            if (track == null || track.keyframeType != selection.type()) {
                continue;
            }
            Set<String> all = ChannelMask.of(ValueChannels.ids(track.keyframeType));
            for (int tick : selection.keyframeTicks()) {
                Keyframe keyframe = track.keyframesByTick.get(tick);
                if (keyframe == null || !ChannelKeyframes.isPartial(keyframe, track.keyframeType)) {
                    continue;
                }
                Keyframe next = keyframe.copy();
                ChannelKeyframes.setKeyed(next, all);
                undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, selection.trackIndex(), tick, keyframe.copy()));
                redo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, selection.trackIndex(), tick, next));
            }
        }
        return redo.isEmpty() ? null : new EditorSceneHistoryEntry(undo, redo, "Keyed all values");
    }

    /** Whether any selected keyframe is partly keyed (so "Key all values here" would do something). */
    public static boolean anyPartial(EditorScene scene, List<com.moulberry.flashback.editor.SelectedKeyframes> selections) {
        for (var selection : selections) {
            KeyframeTrack track = trackAt(scene, selection.trackIndex());
            if (track == null) {
                continue;
            }
            for (int tick : selection.keyframeTicks()) {
                Keyframe keyframe = track.keyframesByTick.get(tick);
                if (keyframe != null && ChannelKeyframes.isPartial(keyframe, track.keyframeType)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Why a delete can't happen, or null when it can. */
    public enum DeleteResult { DELETED, NOTHING, LAST_KEY }

    /**
     * Deletes keys: on a separate track the selected channels' keys (a keyframe goes when nothing stays keyed), on a
     * linked track whole keyframes. Every channel keeps at least one key.
     */
    public static DeleteResult deleteKeys(EditorState state, int trackIndex, Map<Integer, Set<String>> selectedChannelsByTick) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = trackAt(scene, trackIndex);
            if (track == null) {
                return DeleteResult.NOTHING;
            }
            boolean separate = ChannelKeyframes.isSeparate(track);
            List<String> all = ValueChannels.ids(track.keyframeType);
            Map<Integer, Set<String>> keyed = keyedByTick(track);
            Map<Integer, Set<String>> after = new HashMap<>();
            keyed.forEach((tick, set) -> after.put(tick, new LinkedHashSet<>(set == null ? all : set)));
            boolean any = false;
            for (Map.Entry<Integer, Set<String>> entry : selectedChannelsByTick.entrySet()) {
                Set<String> at = after.get(entry.getKey());
                if (at == null) {
                    continue;
                }
                any |= separate ? at.removeAll(entry.getValue()) : !at.isEmpty();
                if (!separate) {
                    at.clear();
                }
            }
            if (!any) {
                return DeleteResult.NOTHING;
            }
            for (String channel : all) {
                if (after.values().stream().noneMatch(set -> set.contains(channel))) {
                    return DeleteResult.LAST_KEY;
                }
            }
            List<EditorSceneHistoryAction> undo = new ArrayList<>();
            List<EditorSceneHistoryAction> redo = new ArrayList<>();
            for (Map.Entry<Integer, Set<String>> entry : after.entrySet()) {
                int tick = entry.getKey();
                Set<String> before = keyed.get(tick) == null ? Set.copyOf(all) : keyed.get(tick);
                if (before.equals(entry.getValue())) {
                    continue;
                }
                Keyframe original = track.keyframesByTick.get(tick);
                undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, trackIndex, tick, original.copy()));
                if (entry.getValue().isEmpty()) {
                    redo.add(new EditorSceneHistoryAction.RemoveKeyframe(track.keyframeType, trackIndex, tick));
                } else {
                    Keyframe changed = original.copy();
                    ChannelKeyframes.setKeyed(changed, entry.getValue());
                    Map<String, CubicBezierEase> eases = new HashMap<>(ChannelKeyframes.eases(changed));
                    eases.keySet().retainAll(entry.getValue());
                    ChannelKeyframes.setEases(changed, eases);
                    redo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, trackIndex, tick, changed));
                }
            }
            scene.push(new EditorSceneHistoryEntry(undo, redo, separate ? "Deleted key(s)" : "Deleted keyframe(s)"));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
        refreshReplay();
        return DeleteResult.DELETED;
    }

    @Nullable
    private static KeyframeTrack trackAt(EditorScene scene, int index) {
        if (index < 0 || index >= scene.keyframeTracks.size()) {
            return null;
        }
        KeyframeTrack track = scene.keyframeTracks.get(index);
        return ValueChannels.of(track.keyframeType).isEmpty() ? null : track;
    }

    private static Map<String, ValueChannels.Channel> channelsById(KeyframeTrack track) {
        Map<String, ValueChannels.Channel> byId = new HashMap<>();
        ValueChannels.of(track.keyframeType).forEach(c -> byId.put(c.id(), c));
        return byId;
    }

    private static void refreshReplay() {
        ReplayServer server = Flashback.getReplayServer();
        if (server != null) {
            server.forceApplyKeyframes.set(true);
        }
    }
}
