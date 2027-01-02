package dev.obsidian.client.channel;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.ObsidianClient;
import dev.obsidian.channel.ChannelMask;
import dev.obsidian.channel.ChannelValues;
import dev.obsidian.client.graph.ValueChannels;
import dev.obsidian.client.parent.ParentKeyframes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

/**
 * Keeps separate tracks consistent through Flashback's undo history ({@code docs/channels-plan.md}, PR F1).
 *
 * <p>Every history entry is rewritten just before {@code EditorScene.push} applies it: the entry is simulated on a
 * scratch copy of each separate track it touches; unkeyed values someone edited become keyed (self-heal), then every
 * filled-in value is recomputed (rebake), and the fixes are added to the same entry, so one Ctrl+Z undoes all of it.
 * Filled-in values are computed without speed warping, so they never depend on other tracks.
 */
public final class ChannelHistory {

    private ChannelHistory() {
    }

    // ------------------------------------------------------------------ push

    /** The entry with self-heal and rebake fixes for the separate tracks it touches (unchanged if there are none). */
    public static EditorSceneHistoryEntry rewrite(EditorScene scene, EditorSceneHistoryEntry entry) {
        try {
            return rewriteUnsafe(scene, entry);
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("Could not update separate channels for '{}'", entry.description(), e);
            return entry;
        }
    }

    private static EditorSceneHistoryEntry rewriteUnsafe(EditorScene scene, EditorSceneHistoryEntry entry) {
        Map<Integer, List<EditorSceneHistoryAction>> byTrack = new LinkedHashMap<>();
        for (EditorSceneHistoryAction action : entry.redo()) {
            if (action instanceof EditorSceneHistoryAction.SetKeyframe set) {
                byTrack.computeIfAbsent(set.trackIndex(), k -> new ArrayList<>()).add(action);
            } else if (action instanceof EditorSceneHistoryAction.RemoveKeyframe remove) {
                byTrack.computeIfAbsent(remove.trackIndex(), k -> new ArrayList<>()).add(action);
            } else {
                return entry; // track added/removed: indices shift, leave the entry alone
            }
        }
        List<EditorSceneHistoryAction> extraRedo = new ArrayList<>();
        List<EditorSceneHistoryAction> extraUndo = new ArrayList<>();
        for (Map.Entry<Integer, List<EditorSceneHistoryAction>> group : byTrack.entrySet()) {
            int index = group.getKey();
            if (index < 0 || index >= scene.keyframeTracks.size()) {
                continue;
            }
            KeyframeTrack track = scene.keyframeTracks.get(index);
            if (!ValueChannels.separable(track.keyframeType)) {
                continue;
            }
            TreeMap<Integer, Keyframe> scratch = new TreeMap<>(track.keyframesByTick);
            Set<Integer> touched = new LinkedHashSet<>();
            for (EditorSceneHistoryAction action : group.getValue()) {
                if (action instanceof EditorSceneHistoryAction.SetKeyframe set && set.type() == track.keyframeType) {
                    scratch.put(set.tick(), set.keyframe());
                    touched.add(set.tick());
                } else if (action instanceof EditorSceneHistoryAction.RemoveKeyframe remove && remove.type() == track.keyframeType) {
                    scratch.remove(remove.tick());
                    touched.add(remove.tick());
                }
            }
            if (!ChannelKeyframes.isSeparate(track.keyframeType, scratch) || ParentKeyframes.hasParentLinks(scratch)) {
                continue; // parented cameras: their filled-in values come from the parenting sync (ParentSync)
            }
            Map<Integer, Keyframe> changed = new HashMap<>();
            selfHeal(track.keyframeType, track.keyframesByTick, scratch, touched, changed);
            rebake(track.keyframeType, scratch, changed);
            for (Map.Entry<Integer, Keyframe> fix : changed.entrySet()) {
                int tick = fix.getKey();
                extraRedo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, tick, fix.getValue()));
                Keyframe before = track.keyframesByTick.get(tick);
                if (!touched.contains(tick) && before != null) {
                    // The entry's own undo already restores ticks it touched; restore the others here.
                    extraUndo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, tick, before.copy()));
                }
            }
        }
        if (extraRedo.isEmpty()) {
            return entry;
        }
        List<EditorSceneHistoryAction> redo = new ArrayList<>(entry.redo());
        redo.addAll(extraRedo);
        List<EditorSceneHistoryAction> undo = new ArrayList<>(extraUndo);
        undo.addAll(entry.undo());
        return new EditorSceneHistoryEntry(undo, redo, entry.description());
    }

    /** Unkeyed channels whose stored value an edit changed in place become keyed there. */
    private static void selfHeal(KeyframeType<?> type, Map<Integer, Keyframe> before, NavigableMap<Integer, Keyframe> scratch,
                                 Set<Integer> touched, Map<Integer, Keyframe> changed) {
        List<ValueChannels.Channel> channels = ValueChannels.of(type);
        List<String> ids = ValueChannels.ids(type);
        for (int tick : touched) {
            Keyframe previous = before.get(tick);
            Keyframe now = scratch.get(tick);
            Set<String> keyed = now == null ? null : ChannelKeyframes.keyed(now);
            if (previous == null || keyed == null) {
                continue;
            }
            double[] a = new double[channels.size()];
            double[] b = new double[channels.size()];
            for (int c = 0; c < a.length; c++) {
                a[c] = channels.get(c).storedIn(previous);
                b[c] = channels.get(c).storedIn(now);
            }
            List<String> edited = ChannelValues.editedUnkeyed(keyed, ids, a, b);
            if (!edited.isEmpty()) {
                Keyframe healed = now.copy();
                Set<String> next = keyed;
                for (String channel : edited) {
                    next = ChannelMask.with(next, channel);
                }
                ChannelKeyframes.setKeyed(healed, next);
                scratch.put(tick, healed);
                changed.put(tick, healed);
            }
        }
    }

    /** Rewrites filled-in values on {@code scratch} (copying a keyframe the first time it changes). */
    private static void rebake(KeyframeType<?> type, NavigableMap<Integer, Keyframe> scratch, Map<Integer, Keyframe> changed) {
        List<ValueChannels.Channel> channels = ValueChannels.of(type);
        Map<String, ValueChannels.Channel> byId = new HashMap<>();
        channels.forEach(channel -> byId.put(channel.id(), channel));
        int[] ticks = scratch.keySet().stream().mapToInt(Integer::intValue).toArray();
        List<Keyframe> frames = new ArrayList<>(scratch.values());
        ChannelValues.TrackModel model = new ChannelValues.TrackModel() {
            public int[] ticks() {
                return ticks;
            }

            public Set<String> keyed(int index) {
                return ChannelKeyframes.keyed(frames.get(index));
            }

            public double stored(int index, String channel) {
                return byId.get(channel).storedIn(frames.get(index));
            }

            public double evaluate(String channel, int tick) {
                return ChannelKeyframes.channelValue(type, scratch, byId.get(channel), tick, null);
            }
        };
        // Evaluations only read keyed values, so all fixes can be computed before any is written.
        for (ChannelValues.Fix fix : ChannelValues.rebake(model, ValueChannels.ids(type))) {
            int tick = ticks[fix.index()];
            Keyframe target = changed.get(tick);
            if (target == null) {
                target = scratch.get(tick).copy();
                changed.put(tick, target);
                scratch.put(tick, target);
            }
            ValueChannels.writeRaw(byId.get(fix.channel()), target, fix.value());
        }
    }

    // ------------------------------------------------------------------ load

    /**
     * After a project loads: unkeyed values that don't match their curve were edited without Obsidian (stock
     * Flashback), so they become keyed rather than being overwritten. Not an undo step (it's what the file means).
     */
    public static void normalizeOnLoad(EditorState state) {
        if (state == null) {
            return;
        }
        try {
            long stamp = state.acquireWrite();
            try {
                for (EditorScene scene : state.getScenes(stamp)) {
                    for (KeyframeTrack track : scene.keyframeTracks) {
                        if (ChannelKeyframes.isSeparate(track) && !ParentKeyframes.hasParentLinks(track.keyframesByTick)) {
                            keyMismatches(track);
                        }
                    }
                }
            } finally {
                state.release(stamp);
            }
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("Could not check separate channels after loading", e);
        }
    }

    private static void keyMismatches(KeyframeTrack track) {
        List<ValueChannels.Channel> channels = ValueChannels.of(track.keyframeType);
        Map<Integer, Set<String>> keyNow = new HashMap<>();
        for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
            Set<String> keyed = ChannelKeyframes.keyed(entry.getValue());
            if (keyed == null) {
                continue;
            }
            for (ValueChannels.Channel channel : channels) {
                if (keyed.contains(channel.id())) {
                    continue;
                }
                double expected = ChannelKeyframes.channelValue(track.keyframeType, track.keyframesByTick, channel, entry.getKey(), null);
                if (ChannelValues.differs(channel.storedIn(entry.getValue()), expected)) {
                    keyNow.computeIfAbsent(entry.getKey(), k -> new LinkedHashSet<>()).add(channel.id());
                }
            }
        }
        // Applied after the scan so every comparison used the file's original marks.
        keyNow.forEach((tick, add) -> {
            Keyframe keyframe = track.keyframesByTick.get(tick);
            Set<String> next = ChannelKeyframes.keyed(keyframe);
            for (String channel : add) {
                next = ChannelMask.with(next, channel);
            }
            ChannelKeyframes.setKeyed(keyframe, next);
        });
        if (!keyNow.isEmpty()) {
            ObsidianClient.LOGGER.info("Separate channels: keyed {} value(s) edited outside Obsidian on track '{}'",
                keyNow.values().stream().mapToInt(Set::size).sum(), track.customName != null ? track.customName : track.keyframeType.name());
        }
    }

    // ------------------------------------------------------------------ mode switches

    /**
     * Switches a track to separate channels (every channel keyed on every keyframe, nothing moves) or back to linked
     * (marks and channel curves removed; values stay exact at every keyframe). One undo step; returns false if the
     * track can't switch or is already in that mode.
     */
    public static boolean setSeparate(EditorState state, int trackIndex, boolean separate) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            if (trackIndex < 0 || trackIndex >= scene.keyframeTracks.size()) {
                return false;
            }
            KeyframeTrack track = scene.keyframeTracks.get(trackIndex);
            if (!ValueChannels.separable(track.keyframeType) || ChannelKeyframes.isSeparate(track) == separate
                || track.keyframesByTick.isEmpty()) {
                return false;
            }
            Set<String> all = ChannelMask.of(ValueChannels.ids(track.keyframeType));
            List<EditorSceneHistoryAction> undo = new ArrayList<>();
            List<EditorSceneHistoryAction> redo = new ArrayList<>();
            for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                Keyframe next = entry.getValue().copy();
                ChannelKeyframes.setKeyed(next, separate ? all : null);
                if (!separate) {
                    ChannelKeyframes.setEases(next, Map.of());
                }
                undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, trackIndex, entry.getKey(), entry.getValue().copy()));
                redo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, trackIndex, entry.getKey(), next));
            }
            scene.push(new EditorSceneHistoryEntry(undo, redo, separate ? "Separated channels" : "Linked channels"));
            state.markDirty();
            return true;
        } finally {
            state.release(stamp);
        }
    }
}
