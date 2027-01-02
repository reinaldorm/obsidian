package dev.obsidian.client.parent;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import dev.obsidian.ObsidianClient;
import dev.obsidian.channel.ChannelMask;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.mixin.flashback.EditorStateAccessor;
import dev.obsidian.parent.CameraPose;
import dev.obsidian.parent.ParentIds;
import dev.obsidian.parent.ParentLink;
import dev.obsidian.parent.ParentSyncLogic;
import dev.obsidian.parent.ParentTransform;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Keeps null parenting consistent through Flashback's undo history ({@code docs/null-parenting-plan.md}, PR N1).
 *
 * <p>Each history entry is simulated on a scratch copy of the scene just before {@code EditorScene.push} applies it.
 * Then every keyframe of a Null track gets its null id and every keyframe of a parented camera gets its link (new
 * keyframes included); parented keyframes whose world values were edited get new local values; and every parented
 * keyframe's world values are recomputed from its local values and its null, so stock Flashback plays it right at
 * every keyframe. The fixes are added to the same entry, so one Ctrl+Z undoes all of it.
 */
public final class ParentSync {

    private static final List<String> POSITION = List.of("x", "y", "z");
    private static final List<String> ROTATION = List.of("yaw", "pitch", "roll");

    private ParentSync() {
    }

    /** One track of the simulated scene. */
    static final class Scratch {
        final KeyframeType<?> type;
        final TreeMap<Integer, Keyframe> keys;
        /** The live keyframes before the entry (empty for a track the entry adds). */
        final Map<Integer, Keyframe> before;
        final Set<Integer> touched = new HashSet<>();

        Scratch(KeyframeType<?> type, TreeMap<Integer, Keyframe> keys, Map<Integer, Keyframe> before) {
            this.type = type;
            this.keys = keys;
            this.before = before;
        }

        boolean isCamera() {
            return this.type == CameraKeyframeType.INSTANCE;
        }
    }

    // ------------------------------------------------------------------ push

    /** The entry with the parenting fixes it needs (unchanged if there are none). */
    public static EditorSceneHistoryEntry rewrite(EditorScene scene, EditorSceneHistoryEntry entry) {
        try {
            return rewriteUnsafe(scene, entry);
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("Could not update null parenting for '{}'", entry.description(), e);
            return entry;
        }
    }

    private static EditorSceneHistoryEntry rewriteUnsafe(EditorScene scene, EditorSceneHistoryEntry entry) {
        List<Scratch> model = new ArrayList<>();
        for (KeyframeTrack track : scene.keyframeTracks) {
            model.add(new Scratch(track.keyframeType, new TreeMap<>(track.keyframesByTick), track.keyframesByTick));
        }
        for (EditorSceneHistoryAction action : entry.redo()) {
            if (action instanceof EditorSceneHistoryAction.SetKeyframe set) {
                Scratch track = at(model, set.trackIndex(), set.type());
                if (track != null) {
                    track.keys.put(set.tick(), set.keyframe());
                    track.touched.add(set.tick());
                }
            } else if (action instanceof EditorSceneHistoryAction.RemoveKeyframe remove) {
                Scratch track = at(model, remove.trackIndex(), remove.type());
                if (track != null) {
                    track.keys.remove(remove.tick());
                    track.touched.add(remove.tick());
                }
            } else if (action instanceof EditorSceneHistoryAction.AddTrack add) {
                if (add.trackIndex() >= 0 && add.trackIndex() <= model.size()) {
                    model.add(add.trackIndex(), new Scratch(add.type(), new TreeMap<>(), Map.of()));
                }
            } else if (action instanceof EditorSceneHistoryAction.RemoveTrack remove) {
                if (at(model, remove.trackIndex(), remove.type()) != null) {
                    model.remove(remove.trackIndex());
                }
            } else {
                return entry; // an action this simulation doesn't know
            }
        }
        if (!anyParenting(model)) {
            return entry;
        }
        Map<Scratch, Map<Integer, Keyframe>> fixes = fix(model, currentMapping());
        List<EditorSceneHistoryAction> extraRedo = new ArrayList<>();
        List<EditorSceneHistoryAction> extraUndo = new ArrayList<>();
        for (int index = 0; index < model.size(); index++) {
            Scratch track = model.get(index);
            Map<Integer, Keyframe> changed = fixes.get(track);
            if (changed == null) {
                continue;
            }
            for (Map.Entry<Integer, Keyframe> fix : changed.entrySet()) {
                int tick = fix.getKey();
                extraRedo.add(new EditorSceneHistoryAction.SetKeyframe(track.type, index, tick, fix.getValue()));
                Keyframe before = track.before.get(tick);
                if (!track.touched.contains(tick) && before != null) {
                    // The entry's own undo already restores ticks it touched; restore the others here.
                    extraUndo.add(new EditorSceneHistoryAction.SetKeyframe(track.type, index, tick, before.copy()));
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

    @Nullable
    private static Scratch at(List<Scratch> model, int index, KeyframeType<?> type) {
        if (index < 0 || index >= model.size()) {
            return null;
        }
        Scratch track = model.get(index);
        return track.type == type ? track : null;
    }

    private static boolean anyParenting(List<Scratch> model) {
        for (Scratch track : model) {
            if (!track.isCamera()) {
                continue;
            }
            for (Keyframe keyframe : track.keys.values()) {
                if (ParentKeyframes.nullId(keyframe) != null || ParentKeyframes.link(keyframe) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    @Nullable
    private static RealTimeMapping currentMapping() {
        EditorState state = EditorStateManager.getCurrent();
        return state == null ? null : ((EditorStateAccessor) state).obsidian$getRealTimeMapping();
    }

    // ------------------------------------------------------------------ the fixes

    /**
     * New keyframes for the scratch scene, by track and tick; also written into the scratch maps. Nulls first (a
     * track's null id is the first one found on its keyframes; a duplicate of another track's id gets a new one), then
     * parented cameras.
     */
    static Map<Scratch, Map<Integer, Keyframe>> fix(List<Scratch> model, @Nullable RealTimeMapping mapping) {
        Map<Scratch, Map<Integer, Keyframe>> fixes = new IdentityHashMap<>();
        Map<String, Scratch> nulls = new HashMap<>();
        Set<String> ids = new HashSet<>();
        for (Scratch track : model) {
            for (Keyframe keyframe : track.keys.values()) {
                if (ParentKeyframes.nullId(keyframe) != null) {
                    ids.add(ParentKeyframes.nullId(keyframe));
                }
            }
        }
        for (Scratch track : model) {
            String id = track.isCamera() ? firstNullId(track) : null;
            if (id == null) {
                continue;
            }
            if (nulls.containsKey(id)) {
                id = ParentIds.fresh(ids);
                ids.add(id);
            }
            nulls.put(id, track);
            for (Map.Entry<Integer, Keyframe> entry : new ArrayList<>(track.keys.entrySet())) {
                Keyframe keyframe = entry.getValue();
                if (!id.equals(ParentKeyframes.nullId(keyframe)) || ParentKeyframes.link(keyframe) != null) {
                    Keyframe stamped = keyframe.copy();
                    ParentKeyframes.setNullId(stamped, id);
                    ParentKeyframes.setLink(stamped, null);
                    put(fixes, track, entry.getKey(), stamped);
                }
            }
        }
        for (Scratch track : model) {
            if (!track.isCamera() || nulls.containsValue(track)) {
                continue;
            }
            ParentLink first = firstLink(track);
            if (first == null) {
                continue;
            }
            Scratch nul = nulls.get(first.nullId());
            if (nul == null) {
                stampLinks(track, first.nullId(), fixes); // null deleted: keep the link so undo brings it back
            } else {
                syncChild(track, nul, first.nullId(), mapping, fixes);
            }
        }
        return fixes;
    }

    private static void stampLinks(Scratch track, String nullId, Map<Scratch, Map<Integer, Keyframe>> fixes) {
        for (Map.Entry<Integer, Keyframe> entry : new ArrayList<>(track.keys.entrySet())) {
            ParentLink link = ParentKeyframes.link(entry.getValue());
            if (link == null || !nullId.equals(link.nullId()) || ParentKeyframes.nullId(entry.getValue()) != null) {
                Keyframe stamped = entry.getValue().copy();
                ParentKeyframes.setLink(stamped, ParentLink.fresh(nullId));
                ParentKeyframes.setNullId(stamped, null);
                put(fixes, track, entry.getKey(), stamped);
            }
        }
    }

    private static void syncChild(Scratch track, Scratch nul, String nullId, @Nullable RealTimeMapping mapping,
                                  Map<Scratch, Map<Integer, Keyframe>> fixes) {
        boolean separate = ChannelKeyframes.isSeparate(track.type, track.keys);
        Map<Integer, CameraPose> nullPoses = new HashMap<>();
        Map<Integer, CameraPose> locals = new LinkedHashMap<>();
        Map<Integer, Set<String>> masks = new HashMap<>();
        // Pass 1: local values (kept, or converted from edited world values).
        for (Map.Entry<Integer, Keyframe> entry : track.keys.entrySet()) {
            if (!(entry.getValue() instanceof CameraKeyframe camera)) {
                return;
            }
            int tick = entry.getKey();
            ParentLink link = ParentKeyframes.link(camera);
            if (link != null && !nullId.equals(link.nullId())) {
                link = null;
            }
            CameraPose nullPose = ParentEval.nullPose(nul.keys, tick, mapping);
            nullPoses.put(tick, nullPose);
            ParentSyncLogic.LocalUpdate update = ParentSyncLogic.updateLocal(link, ParentKeyframes.pose(camera), nullPose);
            locals.put(tick, update.local());
            Set<String> mask = ChannelKeyframes.keyed(camera);
            if (separate && link != null && link.local() != null && link.world() != null) {
                // Changing a world position moves all three local position values (likewise rotation), so key them.
                Set<String> next = mask;
                if (update.positionEdited()) {
                    for (String channel : POSITION) {
                        next = ChannelMask.with(next, channel);
                    }
                }
                if (update.rotationEdited()) {
                    for (String channel : ROTATION) {
                        next = ChannelMask.with(next, channel);
                    }
                }
                mask = next;
            }
            masks.put(tick, mask);
        }
        // Pass 2: local keyframes as they will be, then each keyframe's world values = null pose * local value there.
        TreeMap<Integer, Keyframe> localKeys = new TreeMap<>();
        for (Map.Entry<Integer, Keyframe> entry : track.keys.entrySet()) {
            CameraKeyframe copy = (CameraKeyframe) entry.getValue().copy();
            ParentKeyframes.setPose(copy, locals.get(entry.getKey()));
            ParentKeyframes.setLink(copy, null);
            ParentKeyframes.setNullId(copy, null);
            ChannelKeyframes.setKeyed(copy, masks.get(entry.getKey()));
            localKeys.put(entry.getKey(), copy);
        }
        for (Map.Entry<Integer, Keyframe> entry : new ArrayList<>(track.keys.entrySet())) {
            int tick = entry.getKey();
            CameraKeyframe camera = (CameraKeyframe) entry.getValue();
            CameraPose local = ParentEval.localPose(localKeys, tick, mapping);
            if (local == null) {
                local = locals.get(tick);
            }
            CameraKeyframe next = (CameraKeyframe) camera.copy();
            ParentKeyframes.setPose(next, ParentTransform.toWorld(nullPoses.get(tick), local));
            CameraPose written = ParentKeyframes.pose(next); // angles rounded to floats, as stored
            ParentLink link = new ParentLink(nullId, local, written);
            Set<String> mask = masks.get(tick);
            if (!written.equals(ParentKeyframes.pose(camera)) || !link.equals(ParentKeyframes.link(camera))
                || !Objects.equals(mask, ChannelKeyframes.keyed(camera)) || ParentKeyframes.nullId(camera) != null) {
                ParentKeyframes.setLink(next, link);
                ParentKeyframes.setNullId(next, null);
                ChannelKeyframes.setKeyed(next, mask);
                put(fixes, track, tick, next);
            }
        }
    }

    private static void put(Map<Scratch, Map<Integer, Keyframe>> fixes, Scratch track, int tick, Keyframe keyframe) {
        track.keys.put(tick, keyframe);
        fixes.computeIfAbsent(track, k -> new TreeMap<>()).put(tick, keyframe);
    }

    @Nullable
    private static String firstNullId(Scratch track) {
        for (Keyframe keyframe : track.keys.values()) {
            String id = ParentKeyframes.nullId(keyframe);
            if (id != null) {
                return id;
            }
        }
        return null;
    }

    @Nullable
    private static ParentLink firstLink(Scratch track) {
        for (Keyframe keyframe : track.keys.values()) {
            ParentLink link = ParentKeyframes.link(keyframe);
            if (link != null) {
                return link;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ load, undo, redo

    /**
     * After a project loads: world values edited without Obsidian (stock Flashback) become the new local values, and
     * everything else is brought in line. Not an undo step (it's what the file means).
     */
    public static void normalizeOnLoad(EditorState state) {
        if (state == null) {
            return;
        }
        try {
            long stamp = state.acquireWrite();
            try {
                RealTimeMapping mapping = ((EditorStateAccessor) state).obsidian$getRealTimeMapping();
                for (EditorScene scene : state.getScenes(stamp)) {
                    List<Scratch> model = new ArrayList<>();
                    for (KeyframeTrack track : scene.keyframeTracks) {
                        model.add(new Scratch(track.keyframeType, new TreeMap<>(track.keyframesByTick), track.keyframesByTick));
                    }
                    if (!anyParenting(model)) {
                        continue;
                    }
                    Map<Scratch, Map<Integer, Keyframe>> fixes = fix(model, mapping);
                    int count = 0;
                    for (int index = 0; index < model.size(); index++) {
                        Map<Integer, Keyframe> changed = fixes.get(model.get(index));
                        if (changed != null) {
                            scene.keyframeTracks.get(index).keyframesByTick.putAll(changed);
                            count += changed.size();
                        }
                    }
                    if (count > 0) {
                        ObsidianClient.LOGGER.info("Null parenting: updated {} keyframe(s) after loading", count);
                    }
                    disableNulls(scene);
                }
            } finally {
                state.release(stamp);
            }
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("Could not check null parenting after loading", e);
        }
    }

    /**
     * Null tracks stay disabled, so stock Flashback (and Flashback's own playback loop) never uses a null as the
     * camera. Run after every change, undo and redo, since Flashback's undo recreates deleted tracks enabled.
     */
    public static void disableNulls(EditorScene scene) {
        for (KeyframeTrack track : scene.keyframeTracks) {
            if (track.enabled && ParentKeyframes.isNull(track)) {
                track.enabled = false;
            }
        }
    }
}
