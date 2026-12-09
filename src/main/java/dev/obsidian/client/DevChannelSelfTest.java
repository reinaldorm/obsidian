package dev.obsidian.client;

import com.google.gson.JsonElement;
import com.moulberry.flashback.FlashbackGson;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.ObsidianClient;
import dev.obsidian.channel.ChannelMask;
import dev.obsidian.channel.KeyMoves;
import dev.obsidian.client.channel.ChannelEditing;
import dev.obsidian.client.channel.ChannelHistory;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.client.graph.ValueChannels;
import dev.obsidian.curve.EasePreset;
import org.joml.Vector3d;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Development-only runtime check of separate channels (PR F1 of {@code docs/channels-plan.md}) in a real Flashback
 * editor. Enabled with {@code OBSIDIAN_DEV_CHANNEL_TEST=1} in editor mode; results are logged as
 * {@code CHANNEL-TEST PASS/FAIL ...}. Adds a disabled "Channel test" camera track; on later launches checks that its
 * separate-channel data was saved and loaded back.
 */
public final class DevChannelSelfTest {

    private static final String TRACK_NAME = "Channel test";
    private static final List<ValueChannels.Channel> CHANNELS = ValueChannels.of(CameraKeyframeType.INSTANCE);

    private DevChannelSelfTest() {
    }

    public static void run() {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) {
            fail("no editor state");
            return;
        }
        try {
            runChecks(state);
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("CHANNEL-TEST FAIL exception", e);
        }
    }

    private static void runChecks(EditorState state) {
        int index = findTrack(state);
        if (index >= 0) {
            withTrack(state, index, track -> {
                check("separate mode persisted in the saved editor state", ChannelKeyframes.isSeparate(track));
                Keyframe k60 = track.keyframesByTick.get(60);
                check("keyed mark persisted (x unkeyed at 60)", k60 != null && !ChannelKeyframes.isKeyed(k60, "x"));
                Keyframe k30 = track.keyframesByTick.get(30);
                check("channel curve persisted", k30 != null && EasePreset.EXPO_IN.curve().equals(ChannelKeyframes.eases(k30).get("pitch")));
            });
            return;
        }
        index = addTrack(state);

        double[][] linked = sample(state, index);
        check("switch to separate", ChannelHistory.setSeparate(state, index, true));
        withTrack(state, index, track -> check("every keyframe keyed for every channel",
            track.keyframesByTick.values().stream().allMatch(k -> Set.copyOf(ValueChannels.ids(CameraKeyframeType.INSTANCE)).equals(ChannelKeyframes.keyed(k)))));
        check("separate with every channel keyed evaluates exactly like linked", maxDiff(linked, sample(state, index)) < 1e-3);

        // Unkey x at 60: its stored x must be rebaked to x's own curve through its remaining keys.
        edit(state, index, 60, k -> ChannelKeyframes.setKeyed(k, ChannelMask.without(ChannelKeyframes.keyed(k), ValueChannels.ids(CameraKeyframeType.INSTANCE), "x")), "Unkey x");
        withTrack(state, index, track -> {
            Keyframe k = track.keyframesByTick.get(60);
            double expected = ChannelKeyframes.channelValue(track.keyframeType, track.keyframesByTick, CHANNELS.get(0), 60, null);
            check("unkeyed x rebaked to its own curve", Math.abs(CHANNELS.get(0).storedIn(k) - expected) < 1e-3 && Math.abs(expected - 12) > 0.5);
            check("other channels untouched by the rebake", Math.abs(CHANNELS.get(1).storedIn(k) - 71) < 1e-3);
            double evaluated = CHANNELS.get(0).valueOf(track.createKeyframeChange(60, null));
            check("evaluation at 60 matches the filled-in x", Math.abs(evaluated - expected) < 1e-3);
        });
        undo(state);
        withTrack(state, index, track -> {
            Keyframe k = track.keyframesByTick.get(60);
            check("undo restores the key and the value", ChannelKeyframes.isKeyed(k, "x") && Math.abs(CHANNELS.get(0).storedIn(k) - 12) < 1e-3);
        });
        redo(state);
        withTrack(state, index, track -> check("redo unkeys again", !ChannelKeyframes.isKeyed(track.keyframesByTick.get(60), "x")));

        // Self-heal: editing an unkeyed value in place keys it.
        edit(state, index, 60, k -> ((CameraKeyframe) k).position.x = 20, "Edit x like the keyframe popup");
        withTrack(state, index, track -> {
            Keyframe k = track.keyframesByTick.get(60);
            check("an edited unkeyed value becomes keyed", ChannelKeyframes.isKeyed(k, "x") && Math.abs(CHANNELS.get(0).storedIn(k) - 20) < 1e-3);
        });
        undo(state);

        // A channel's own curve shapes only that channel.
        edit(state, index, 30, k -> ChannelKeyframes.setEases(k, Map.of("pitch", EasePreset.EXPO_IN.curve())), "Pitch curve");
        withTrack(state, index, track -> {
            double pitch = CHANNELS.get(4).valueOf(track.createKeyframeChange(45, null));
            double expected = -5 + (15 - -5) * EasePreset.EXPO_IN.curve().apply(0.5);
            check("channel curve shapes its channel", Math.abs(pitch - expected) < 1e-2);
            Keyframe copy = track.keyframesByTick.get(30).copy();
            check("copy() keeps channel data", EasePreset.EXPO_IN.curve().equals(ChannelKeyframes.eases(copy).get("pitch"))
                && ChannelKeyframes.keyed(copy) != null);
            JsonElement json = FlashbackGson.COMPRESSED.toJsonTree(track.keyframesByTick.get(60), Keyframe.class);
            Keyframe back = FlashbackGson.COMPRESSED.fromJson(json, Keyframe.class);
            check("JSON round trip keeps the keyed mark", json.getAsJsonObject().has(ChannelKeyframes.JSON_KEYED)
                && ChannelKeyframes.keyed(track.keyframesByTick.get(60)).equals(ChannelKeyframes.keyed(back)));
            Keyframe back30 = FlashbackGson.COMPRESSED.fromJson(FlashbackGson.COMPRESSED.toJsonTree(track.keyframesByTick.get(30), Keyframe.class), Keyframe.class);
            check("JSON round trip keeps channel curves", EasePreset.EXPO_IN.curve().equals(ChannelKeyframes.eases(back30).get("pitch")));
        });

        keyEdits(state, index);

        keyAll(state, index);

        // Back to linked: exact at every keyframe.
        double[][] separateAtKeys = sampleAtKeys(state, index);
        check("switch back to linked", ChannelHistory.setSeparate(state, index, false));
        withTrack(state, index, track -> check("linking removes marks and channel curves",
            track.keyframesByTick.values().stream().allMatch(k -> ChannelKeyframes.keyed(k) == null && ChannelKeyframes.eases(k).isEmpty())));
        check("linked values match separate values at every keyframe", maxDiff(separateAtKeys, sampleAtKeys(state, index)) < 1e-3);
        undo(state);
        withTrack(state, index, track -> check("undo of linking restores separate mode", ChannelKeyframes.isSeparate(track)));
        // Left separate (x unkeyed at 60, pitch curve at 30) so the next launch can check persistence.
        ObsidianClient.LOGGER.info("CHANNEL-TEST done (run again to check persistence)");
    }

    /** PR F2: moving, adding and deleting single-channel keys; each step is undone afterwards. */
    private static void keyEdits(EditorState state, int index) {
        ValueChannels.Channel yaw = CHANNELS.get(3);

        // Move yaw's key at 90 by +10: a new keyframe at 100 keyed for yaw only, carrying its value.
        List<KeyMoves.Move> moves = ChannelEditing.plannedMoves(state, index, Map.of(90, Set.of("yaw")), 10);
        check("a free move is planned", moves != null && moves.size() == 1);
        check("move yaw 90 -> 100", moves != null && ChannelEditing.moveKeys(state, index, moves, 10));
        withTrack(state, index, track -> {
            Keyframe k100 = track.keyframesByTick.get(100);
            Keyframe k90 = track.keyframesByTick.get(90);
            check("moved key lands keyed for yaw only", k100 != null && Set.of("yaw").equals(ChannelKeyframes.keyed(k100)));
            check("moved key keeps its value", k100 != null && Math.abs(yaw.storedIn(k100) - 120) < 1e-3);
            check("source keyframe stays for the other channels", k90 != null && !ChannelKeyframes.isKeyed(k90, "yaw")
                && ChannelKeyframes.isKeyed(k90, "x"));
            check("evaluation reaches the moved key", Math.abs(yaw.valueOf(track.createKeyframeChange(100, null)) - 120) < 1e-3);
        });
        undo(state);
        withTrack(state, index, track -> check("undo of a move restores the keys",
            !track.keyframesByTick.containsKey(100) && ChannelKeyframes.isKeyed(track.keyframesByTick.get(90), "yaw")));

        // A key carries its own curve when it moves.
        List<KeyMoves.Move> pitch = ChannelEditing.plannedMoves(state, index, Map.of(30, Set.of("pitch")), 5);
        check("move pitch 30 -> 35", pitch != null && ChannelEditing.moveKeys(state, index, pitch, 5));
        withTrack(state, index, track -> check("the channel curve moves with its key",
            EasePreset.EXPO_IN.curve().equals(ChannelKeyframes.eases(track.keyframesByTick.get(35)).get("pitch"))
                && !ChannelKeyframes.eases(track.keyframesByTick.get(30)).containsKey("pitch")));
        undo(state);

        check("a move onto another key of the channel is refused",
            ChannelEditing.plannedMoves(state, index, Map.of(90, Set.of("yaw")), 30) == null
                && !ChannelEditing.moveKeys(state, index, List.of(new KeyMoves.Move("yaw", 90)), 30));

        // Adding a key on the curve changes nothing that plays back.
        double[][] before = sample(state, index);
        check("add a roll key at 45", ChannelEditing.addKey(state, index, "roll", 45));
        withTrack(state, index, track -> check("added key is keyed for roll only",
            Set.of("roll").equals(ChannelKeyframes.keyed(track.keyframesByTick.get(45)))));
        check("adding a key keeps every value where it was", maxDiff(before, sample(state, index)) < 1e-3);
        check("adding an existing key does nothing", !ChannelEditing.addKey(state, index, "roll", 45));
        undo(state);
        withTrack(state, index, track -> check("undo removes the added keyframe", !track.keyframesByTick.containsKey(45)));

        // Deleting.
        check("delete yaw's key at 90", ChannelEditing.deleteKeys(state, index, Map.of(90, Set.of("yaw"))) == ChannelEditing.DeleteResult.DELETED);
        withTrack(state, index, track -> check("deleted key leaves the keyframe for the others",
            track.keyframesByTick.containsKey(90) && !ChannelKeyframes.isKeyed(track.keyframesByTick.get(90), "yaw")));
        undo(state);
        Map<Integer, Set<String>> everyRoll = new java.util.HashMap<>();
        withTrack(state, index, track -> track.keyframesByTick.keySet().forEach(tick -> everyRoll.put(tick, Set.of("roll"))));
        check("a channel's last key can't be deleted",
            ChannelEditing.deleteKeys(state, index, everyRoll) == ChannelEditing.DeleteResult.LAST_KEY);
        withTrack(state, index, track -> check("the refused delete changed nothing", track.keyframesByTick.size() == 6
            && track.keyframesByTick.values().stream().allMatch(k -> ChannelKeyframes.isKeyed(k, "roll"))));
    }

    /** PR F3: "Key all values here" keys every value on a partly keyed keyframe at the value it has there. */
    private static void keyAll(EditorState state, int index) {
        withTrack(state, index, track -> check("keyframe 60 is partly keyed",
            ChannelKeyframes.isPartial(track.keyframesByTick.get(60), track.keyframeType)));
        double[][] before = sampleAtKeys(state, index);
        var selection = List.of(new com.moulberry.flashback.editor.SelectedKeyframes(CameraKeyframeType.INSTANCE, index,
            new it.unimi.dsi.fastutil.ints.IntOpenHashSet(new int[] {0, 60})));
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            check("key-all offered for a partly keyed keyframe", ChannelEditing.anyPartial(scene, selection));
            EditorSceneHistoryEntry entry = ChannelEditing.keyAllEntry(scene, selection);
            check("key-all touches only the partly keyed keyframe", entry != null && entry.redo().size() == 1);
            if (entry != null) {
                scene.push(entry);
            }
        } finally {
            state.release(stamp);
        }
        withTrack(state, index, track -> check("key-all keys every value",
            !ChannelKeyframes.isPartial(track.keyframesByTick.get(60), track.keyframeType)
                && ChannelKeyframes.isKeyed(track.keyframesByTick.get(60), "x")));
        check("key-all keeps every value at every keyframe", maxDiff(before, sampleAtKeys(state, index)) < 1e-3);
        undo(state);
        withTrack(state, index, track -> check("undo of key-all restores the partial key",
            ChannelKeyframes.isPartial(track.keyframesByTick.get(60), track.keyframeType)));
    }

    private static int addTrack(EditorState state) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = new KeyframeTrack(CameraKeyframeType.INSTANCE);
            track.customName = TRACK_NAME;
            track.enabled = false; // don't move the dev camera
            track.keyframesByTick.put(0, new CameraKeyframe(new Vector3d(0, 70, 0), 0, 10, 0, InterpolationType.SMOOTH));
            track.keyframesByTick.put(30, new CameraKeyframe(new Vector3d(8, 74, 3), 60, -5, 0, InterpolationType.LINEAR));
            CameraKeyframe k60 = new CameraKeyframe(new Vector3d(12, 71, 10), 90, 15, 5, InterpolationType.LINEAR);
            CurveKeyframes.set(k60, EasePreset.BACK_OUT.curve());
            track.keyframesByTick.put(60, k60);
            track.keyframesByTick.put(90, new CameraKeyframe(new Vector3d(4, 72, 14), 120, 0, 0, InterpolationType.EASE_IN_OUT));
            track.keyframesByTick.put(120, new CameraKeyframe(new Vector3d(0, 76, 8), 100, -10, 0, InterpolationType.HOLD));
            track.keyframesByTick.put(150, new CameraKeyframe(new Vector3d(2, 70, 2), 80, 0, 0, InterpolationType.LINEAR));
            scene.keyframeTracks.add(track);
            state.markDirty();
            return scene.keyframeTracks.size() - 1;
        } finally {
            state.release(stamp);
        }
    }

    private static int findTrack(EditorState state) {
        long stamp = state.acquireRead();
        try {
            List<KeyframeTrack> tracks = state.getCurrentScene(stamp).keyframeTracks;
            for (int i = 0; i < tracks.size(); i++) {
                if (TRACK_NAME.equals(tracks.get(i).customName)) {
                    return i;
                }
            }
            return -1;
        } finally {
            state.release(stamp);
        }
    }

    /** One undoable edit of the keyframe at {@code tick}, the way Obsidian and Flashback push edits. */
    private static void edit(EditorState state, int index, int tick, Consumer<Keyframe> change, String description) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = scene.keyframeTracks.get(index);
            Keyframe before = track.keyframesByTick.get(tick);
            Keyframe after = before.copy();
            change.accept(after);
            scene.push(new EditorSceneHistoryEntry(
                List.of(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, tick, before.copy())),
                List.of(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, tick, after)), description));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
    }

    private static void undo(EditorState state) {
        history(state, true);
    }

    private static void redo(EditorState state) {
        history(state, false);
    }

    private static void history(EditorState state, boolean undo) {
        long stamp = state.acquireWrite();
        try {
            if (undo) {
                state.getCurrentScene(stamp).undo(s -> { });
            } else {
                state.getCurrentScene(stamp).redo(s -> { });
            }
            state.markDirty();
        } finally {
            state.release(stamp);
        }
    }

    private static void withTrack(EditorState state, int index, Consumer<KeyframeTrack> body) {
        long stamp = state.acquireRead();
        try {
            body.accept(state.getCurrentScene(stamp).keyframeTracks.get(index));
        } finally {
            state.release(stamp);
        }
    }

    private static double[][] sample(EditorState state, int index) {
        double[][] out = new double[61][];
        withTrack(state, index, track -> {
            for (int i = 0; i <= 60; i++) {
                out[i] = values(track, i * 2.5f);
            }
        });
        return out;
    }

    private static double[][] sampleAtKeys(EditorState state, int index) {
        double[][][] holder = new double[1][][];
        withTrack(state, index, track -> holder[0] = track.keyframesByTick.keySet().stream()
            .map(tick -> values(track, tick)).toArray(double[][]::new));
        return holder[0];
    }

    private static double[] values(KeyframeTrack track, float tick) {
        var change = track.createKeyframeChange(tick, null);
        double[] values = new double[CHANNELS.size()];
        for (int c = 0; c < values.length; c++) {
            values[c] = CHANNELS.get(c).valueOf(change);
        }
        return values;
    }

    private static double maxDiff(double[][] a, double[][] b) {
        double max = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            for (int c = 0; c < a[i].length; c++) {
                if (Double.isNaN(a[i][c]) != Double.isNaN(b[i][c])) {
                    return Double.POSITIVE_INFINITY;
                }
                if (!Double.isNaN(a[i][c])) {
                    max = Math.max(max, Math.abs(a[i][c] - b[i][c]));
                }
            }
        }
        if (a.length != b.length) {
            return Double.POSITIVE_INFINITY;
        }
        ObsidianClient.LOGGER.info("CHANNEL-TEST max difference {}", max);
        return max;
    }

    private static void check(String what, boolean ok) {
        ObsidianClient.LOGGER.info("CHANNEL-TEST {} {}", ok ? "PASS" : "FAIL", what);
    }

    private static void fail(String what) {
        check(what, false);
    }
}
