package dev.obsidian.client;

import com.google.gson.JsonElement;
import com.moulberry.flashback.FlashbackGson;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeCameraPosition;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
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
import dev.obsidian.client.parent.ParentEditing;
import dev.obsidian.client.parent.ParentEval;
import dev.obsidian.client.parent.NullMarkers;
import dev.obsidian.client.parent.ParentKeyframes;
import dev.obsidian.client.parent.ParentTimeline;
import dev.obsidian.parent.CameraPose;
import dev.obsidian.parent.ParentLink;
import dev.obsidian.parent.ParentTransform;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Development-only runtime check of null parenting (PR N1 of {@code docs/null-parenting-plan.md}) in a real Flashback
 * editor. Enabled with {@code OBSIDIAN_DEV_PARENT_TEST=1} in editor mode; results are logged as
 * {@code PARENT-TEST PASS/FAIL ...}. Adds a disabled "Parent test camera" track and a "Parent test null"; on later
 * launches checks that the parenting was saved and loaded back.
 */
public final class DevParentSelfTest {

    private static final String CAMERA_NAME = "Parent test camera";
    private static final String NULL_NAME = "Parent test null";

    private DevParentSelfTest() {
    }

    public static void run() {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) {
            check("editor state", false);
            return;
        }
        try {
            runChecks(state);
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("PARENT-TEST FAIL exception", e);
        }
    }

    private static void runChecks(EditorState state) {
        int camera = find(state, CAMERA_NAME);
        int nul = find(state, NULL_NAME);
        if (camera >= 0 && nul >= 0) {
            checkLoaded(state, camera, nul);
            checkTimeline(state, camera, nul);
            return;
        }
        camera = addCamera(state);
        TreeMap<Integer, CameraPose> before = worldAtKeys(state, camera);
        double[][] beforeSamples = sample(state, camera, 0, 40);

        // A null at (0, 70, 0) looking along +Z: no rotation, so parenting changes nothing yet.
        nul = ParentEditing.addNull(state, 0, new CameraKeyframe(new Vector3d(0, 70, 0), 0, 0, 0, InterpolationType.SMOOTH));
        name(state, nul, NULL_NAME);
        int nullIndex = nul;
        with(state, track -> {
            KeyframeTrack t = track.get(nullIndex);
            check("a new null is a Null track", ParentKeyframes.isNull(t));
            check("a null is saved disabled", !t.enabled);
        });

        check("parent the camera to the null", ParentEditing.parent(state, camera, nul));
        int cameraIndex = camera;
        with(state, tracks -> {
            KeyframeTrack t = tracks.get(cameraIndex);
            check("every keyframe is linked with local values", t.keyframesByTick.values().stream()
                .allMatch(k -> ParentKeyframes.link(k) != null && ParentKeyframes.link(k).local() != null));
            ParentLink link = ParentKeyframes.link(t.keyframesByTick.get(0));
            check("local values are relative to the null", link != null && Math.abs(link.local().x() - 10) < 1e-6
                && Math.abs(link.local().y()) < 1e-6 && Math.abs(link.local().z() - 10) < 1e-6);
        });
        check("parenting keeps the world motion at keyframes", maxPoseDiff(before, worldAtKeys(state, camera)) < 1e-3);
        check("parenting keeps the world motion between keyframes", maxDiff(beforeSamples, sample(state, camera, 0, 40)) < 1e-3);

        // Move and turn the null: the camera is carried along.
        editKeyframe(state, nul, 0, k -> {
            ((CameraKeyframe) k).position.x = 5;
            ((CameraKeyframe) k).yaw = 90;
        }, "Move null");
        with(state, tracks -> {
            KeyframeTrack t = tracks.get(cameraIndex);
            CameraKeyframe k0 = (CameraKeyframe) t.keyframesByTick.get(0);
            ParentLink link = ParentKeyframes.link(k0);
            // Local (10, 0, 10) under a null at (5, 70, 0) turned to yaw 90 -> world (5 - 10, 70, 10).
            check("turning the null swings the camera around it", Math.abs(k0.position.x - (-5)) < 1e-6
                && Math.abs(k0.position.z - 10) < 1e-6 && Math.abs(k0.yaw - 90) < 1e-3);
            check("local values unchanged by moving the null", link != null && Math.abs(link.local().x() - 10) < 1e-6);
            CameraPose played = pose(t.createKeyframeChange(0, null));
            check("playback matches the stored world keyframe", played != null && !played.positionDiffers(ParentKeyframes.pose(k0))
                && !played.rotationDiffers(ParentKeyframes.pose(k0)));
        });
        history(state, true);
        check("undo brings the camera back", maxPoseDiff(before, worldAtKeys(state, camera)) < 1e-3);
        history(state, false);
        with(state, tracks -> check("redo moves it again",
            Math.abs(((CameraKeyframe) tracks.get(cameraIndex).keyframesByTick.get(0)).position.x - (-5)) < 1e-6));

        // Animate the null past the camera's last keyframe: the camera rides along with it.
        addKeyframe(state, nul, 80, new CameraKeyframe(new Vector3d(5, 80, 0), 90, 0, 0, InterpolationType.LINEAR), "Null key");
        with(state, tracks -> {
            KeyframeTrack t = tracks.get(cameraIndex);
            CameraPose at60 = pose(t.createKeyframeChange(60, null));
            ParentLink last = ParentKeyframes.link(t.keyframesByTick.lastEntry().getValue());
            CameraPose expected = ParentTransform.toWorld(ParentEval.nullPose(tracks.get(nullIndex).keyframesByTick, 60, null), last.local());
            check("the camera follows the null after its own last keyframe", at60 != null && !at60.positionDiffers(expected));
            check("nothing plays after the null's last keyframe", t.createKeyframeChange(90, null) == null);
        });

        // Typing a world value (the keyframe popup) keeps that value and the relative rotation.
        editKeyframe(state, camera, 40, k -> ((CameraKeyframe) k).position.y += 3, "Type y");
        with(state, tracks -> {
            CameraKeyframe k40 = (CameraKeyframe) tracks.get(cameraIndex).keyframesByTick.get(40);
            CameraPose played = pose(tracks.get(cameraIndex).createKeyframeChange(40, null));
            check("a typed world value is kept", played != null && !played.positionDiffers(ParentKeyframes.pose(k40)));
        });

        // A new keyframe captured at the current view is converted to local values without moving.
        CameraKeyframe view = new CameraKeyframe(new Vector3d(-2, 72, 6), 100, 5, 0, InterpolationType.SMOOTH);
        addKeyframe(state, camera, 20, view, "Capture");
        with(state, tracks -> {
            Keyframe k20 = tracks.get(cameraIndex).keyframesByTick.get(20);
            CameraPose played = pose(tracks.get(cameraIndex).createKeyframeChange(20, null));
            check("a new keyframe gets local values", ParentKeyframes.link(k20) != null && ParentKeyframes.link(k20).local() != null);
            check("a new keyframe plays where it was captured", played != null && !played.positionDiffers(ParentKeyframes.pose(view))
                && !played.rotationDiffers(ParentKeyframes.pose(view)));
        });

        // Flashback's loop: a null never applies as the camera, a parented camera plays its composed values.
        // (applyKeyframes takes the editor lock itself, so it runs outside with(...).)
        with(state, tracks -> tracks.get(nullIndex).enabled = true);
        Capture onlyNull = apply(state, 10);
        with(state, tracks -> {
            tracks.get(nullIndex).enabled = false;
            tracks.get(cameraIndex).enabled = true;
        });
        Capture parented = apply(state, 10);
        with(state, tracks -> {
            tracks.get(cameraIndex).enabled = false;
            check("an enabled null still doesn't drive the camera", onlyNull.pose == null);
            CameraPose direct = pose(tracks.get(cameraIndex).createKeyframeChange(10, null));
            check("playback applies the composed camera", parented.pose != null && direct != null && !parented.pose.positionDiffers(direct));
        });

        // Export plays a copy of the editor state: the parented camera must find its null in that copy.
        with(state, tracks -> tracks.get(cameraIndex).enabled = true);
        EditorState copy = state.copy();
        with(state, tracks -> tracks.get(cameraIndex).enabled = false);
        Capture exported = apply(copy, 60);
        with(state, tracks -> {
            CameraPose direct = pose(tracks.get(cameraIndex).createKeyframeChange(60, null));
            check("export (a copied state) plays the parented camera", exported.pose != null && direct != null
                && !exported.pose.positionDiffers(direct));
        });

        // Saving: JSON and copy() keep the data.
        with(state, tracks -> {
            Keyframe k0 = tracks.get(cameraIndex).keyframesByTick.get(0);
            JsonElement json = FlashbackGson.COMPRESSED.toJsonTree(k0, Keyframe.class);
            Keyframe back = FlashbackGson.COMPRESSED.fromJson(json, Keyframe.class);
            check("JSON round trip keeps the parent link", json.getAsJsonObject().has(ParentKeyframes.JSON_PARENT)
                && ParentKeyframes.link(k0).equals(ParentKeyframes.link(back)));
            Keyframe n0 = tracks.get(nullIndex).keyframesByTick.get(0);
            Keyframe nullBack = FlashbackGson.COMPRESSED.fromJson(FlashbackGson.COMPRESSED.toJsonTree(n0, Keyframe.class), Keyframe.class);
            check("JSON round trip keeps the null id", ParentKeyframes.nullId(n0).equals(ParentKeyframes.nullId(nullBack)));
            check("copy() keeps the parenting data", ParentKeyframes.link(k0).equals(ParentKeyframes.link(k0.copy()))
                && ParentKeyframes.nullId(n0).equals(ParentKeyframes.nullId(n0.copy())));
        });

        // Deleting the null: the camera plays its world values; undo brings the null back, disabled.
        TreeMap<Integer, CameraPose> parentedWorld = worldAtKeys(state, camera);
        removeTrack(state, nul);
        int cameraAfter = nul < camera ? camera - 1 : camera;
        with(state, tracks -> {
            KeyframeTrack t = tracks.get(cameraAfter);
            check("without its null the camera keeps its link", ParentKeyframes.hasParentLinks(t.keyframesByTick));
            CameraPose played = pose(t.createKeyframeChange(20, null));
            check("without its null the camera plays its world keyframes", played != null
                && !played.positionDiffers(ParentKeyframes.pose((CameraKeyframe) t.keyframesByTick.get(20))));
        });
        history(state, true);
        with(state, tracks -> {
            check("undo restores the null", ParentKeyframes.isNull(tracks.get(nullIndex)));
            check("a restored null is disabled again", !tracks.get(nullIndex).enabled);
        });
        name(state, nul, NULL_NAME);
        check("world keyframes unchanged by delete + undo", maxPoseDiff(parentedWorld, worldAtKeys(state, camera)) < 1e-6);

        // Unparenting keeps the world values at keyframes.
        check("unparent", ParentEditing.unparent(state, camera));
        with(state, tracks -> check("unparenting removes the links", !ParentKeyframes.hasParentLinks(tracks.get(cameraIndex).keyframesByTick)));
        check("unparenting keeps world values at keyframes", maxPoseDiff(parentedWorld, worldAtKeys(state, camera)) < 1e-6);
        history(state, true);
        with(state, tracks -> check("undo of unparent restores the links", ParentKeyframes.hasParentLinks(tracks.get(cameraIndex).keyframesByTick)));
        checkTimeline(state, camera, nul);
        ObsidianClient.LOGGER.info("PARENT-TEST done (run again to check persistence)");
    }

    /** The Timeline's track-list items (PR N2): icons and names, the track menu edits, the path preview keys. */
    private static void checkTimeline(EditorState state, int camera, int nul) {
        with(state, tracks -> {
            KeyframeTrack cameraTrack = tracks.get(camera);
            KeyframeTrack nullTrack = tracks.get(nul);
            check("a null shows the null icon", ParentTimeline.ICON_NULL.equals(ParentTimeline.icon(nullTrack, "x")));
            check("a parented camera shows the parented icon", ParentTimeline.ICON_CHILD.equals(ParentTimeline.icon(cameraTrack, "x")));
            check("a null is drawn like an enabled track", ParentTimeline.drawnEnabled(nullTrack, nullTrack.enabled));
            check("a disabled camera is still drawn disabled", !ParentTimeline.drawnEnabled(cameraTrack, false));
            check("only cameras can be parented, to nulls", ParentEditing.canParent(cameraTrack, nullTrack)
                && !ParentEditing.canParent(nullTrack, nullTrack) && !ParentEditing.canParent(nullTrack, cameraTrack));
            check("a null can't be made a null again", !ParentEditing.canMakeNull(nullTrack));
            EditorScene scene = ((dev.obsidian.mixin.flashback.EditorStateAccessor) state).obsidian$currentScene();
            var ticks = NullMarkers.pathTicks(scene, cameraTrack);
            check("a parented camera's path preview covers its null's keyframes",
                ticks.keySet().containsAll(nullTrack.keyframesByTick.keySet()) && ticks.keySet().containsAll(cameraTrack.keyframesByTick.keySet()));
        });

        // Make null / Make camera on a spare camera track, parented first: a null can't also be parented.
        int spare = addSpareCamera(state);
        check("parent the spare camera", ParentEditing.parent(state, spare, nul));
        String id = ParentEditing.makeNull(state, spare);
        with(state, tracks -> {
            KeyframeTrack t = tracks.get(spare);
            check("Make null turns the track into a null", id != null && ParentKeyframes.isNull(t) && id.equals(ParentKeyframes.nullIdOf(t)));
            check("Make null gets a new id", !id.equals(ParentKeyframes.nullIdOf(tracks.get(nul))));
            check("Make null removes the parent link", !ParentKeyframes.hasParentLinks(t.keyframesByTick));
            check("Make null disables the track", !t.enabled);
        });
        check("Make camera", ParentEditing.makeCamera(state, spare));
        with(state, tracks -> check("Make camera removes the null mark", !ParentKeyframes.isNull(tracks.get(spare))));
        history(state, true);
        with(state, tracks -> check("undo of Make camera restores the null", ParentKeyframes.isNull(tracks.get(spare))));
        removeTrack(state, spare);
        with(state, tracks -> check("the parented camera keeps its null", ParentKeyframes.findNull(tracks,
            ParentKeyframes.parentIdOf(tracks.get(camera))) == tracks.get(nul)));
    }

    /**
     * Dev only ({@code OBSIDIAN_DEV_PARENT_VIEW=1}, for screenshots): shows the camera path, enables the test camera
     * (not saved) and moves the view to look at the test null and its camera.
     */
    public static void view() {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) {
            return;
        }
        int camera = find(state, CAMERA_NAME);
        if (camera < 0) {
            return;
        }
        state.replayVisuals.cameraPath = true;
        with(state, tracks -> tracks.get(camera).enabled = true);
        state.modCount++; // rebuild the camera path, without marking the replay for saving
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) {
            player.moveTo(0, 77, -12, 0, 22);
            ObsidianClient.LOGGER.info("PARENT-VIEW moved the view to (0, 77, -12)");
        }
    }

    private static void checkLoaded(EditorState state, int camera, int nul) {
        with(state, tracks -> {
            KeyframeTrack nullTrack = tracks.get(nul);
            KeyframeTrack cameraTrack = tracks.get(camera);
            check("null persisted", ParentKeyframes.isNull(nullTrack) && !nullTrack.enabled);
            check("parent link persisted", ParentKeyframes.nullIdOf(nullTrack).equals(ParentKeyframes.parentIdOf(cameraTrack)));
            boolean exact = true;
            for (Map.Entry<Integer, Keyframe> entry : cameraTrack.keyframesByTick.entrySet()) {
                CameraPose played = pose(cameraTrack.createKeyframeChange(entry.getKey(), null));
                CameraPose stored = ParentKeyframes.pose((CameraKeyframe) entry.getValue());
                exact &= played != null && !played.positionDiffers(stored) && !played.rotationDiffers(stored);
            }
            check("after loading, playback matches the saved world keyframes", exact);
        });
    }

    // ------------------------------------------------------------------ helpers

    private static int addCamera(EditorState state) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = new KeyframeTrack(CameraKeyframeType.INSTANCE);
            track.customName = CAMERA_NAME;
            track.enabled = false; // don't move the dev camera
            track.keyframesByTick.put(0, new CameraKeyframe(new Vector3d(10, 70, 10), 0, 0, 0, InterpolationType.SMOOTH));
            track.keyframesByTick.put(40, new CameraKeyframe(new Vector3d(14, 70, 10), 20, 10, 0, InterpolationType.SMOOTH));
            scene.keyframeTracks.add(track);
            state.markDirty();
            return scene.keyframeTracks.size() - 1;
        } finally {
            state.release(stamp);
        }
    }

    /** A camera track with two keyframes, added the way Flashback's Add Element does (one undo step), at the end. */
    private static int addSpareCamera(EditorState state) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            int index = scene.keyframeTracks.size();
            scene.push(new EditorSceneHistoryEntry(
                List.of(new EditorSceneHistoryAction.RemoveTrack(CameraKeyframeType.INSTANCE, index)),
                List.of(new EditorSceneHistoryAction.AddTrack(CameraKeyframeType.INSTANCE, index),
                    new EditorSceneHistoryAction.SetKeyframe(CameraKeyframeType.INSTANCE, index, 0,
                        new CameraKeyframe(new Vector3d(2, 71, 3), 10, 0, 0, InterpolationType.SMOOTH)),
                    new EditorSceneHistoryAction.SetKeyframe(CameraKeyframeType.INSTANCE, index, 20,
                        new CameraKeyframe(new Vector3d(3, 71, 3), 20, 0, 0, InterpolationType.SMOOTH))),
                "Spare camera"));
            scene.keyframeTracks.get(index).enabled = false;
            state.markDirty();
            return index;
        } finally {
            state.release(stamp);
        }
    }

    private static void name(EditorState state, int index, String name) {
        with(state, tracks -> tracks.get(index).customName = name);
    }

    private static int find(EditorState state, String name) {
        int[] found = {-1};
        with(state, tracks -> {
            for (int i = 0; i < tracks.size(); i++) {
                if (name.equals(tracks.get(i).customName)) {
                    found[0] = i;
                }
            }
        });
        return found[0];
    }

    private static void editKeyframe(EditorState state, int index, int tick, Consumer<Keyframe> change, String description) {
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

    private static void addKeyframe(EditorState state, int index, int tick, Keyframe keyframe, String description) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = scene.keyframeTracks.get(index);
            scene.push(new EditorSceneHistoryEntry(
                List.of(new EditorSceneHistoryAction.RemoveKeyframe(track.keyframeType, index, tick)),
                List.of(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, tick, keyframe)), description));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
    }

    /** Deletes a track the way Flashback's Timeline does (so undo recreates it from its keyframes). */
    private static void removeTrack(EditorState state, int index) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = scene.keyframeTracks.get(index);
            List<EditorSceneHistoryAction> undo = new ArrayList<>();
            undo.add(new EditorSceneHistoryAction.AddTrack(track.keyframeType, index));
            for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, entry.getKey(), entry.getValue().copy()));
            }
            scene.push(new EditorSceneHistoryEntry(undo,
                List.of(new EditorSceneHistoryAction.RemoveTrack(track.keyframeType, index)), "Delete track"));
            state.markDirty();
        } finally {
            state.release(stamp);
        }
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

    private static void with(EditorState state, Consumer<List<KeyframeTrack>> body) {
        long stamp = state.acquireRead();
        try {
            body.accept(state.getCurrentScene(stamp).keyframeTracks);
        } finally {
            state.release(stamp);
        }
    }

    private static TreeMap<Integer, CameraPose> worldAtKeys(EditorState state, int index) {
        TreeMap<Integer, CameraPose> out = new TreeMap<>();
        with(state, tracks -> tracks.get(index).keyframesByTick.forEach((tick, k) -> out.put(tick, ParentKeyframes.pose((CameraKeyframe) k))));
        return out;
    }

    private static double[][] sample(EditorState state, int index, int from, int to) {
        double[][] out = new double[to - from + 1][];
        with(state, tracks -> {
            for (int tick = from; tick <= to; tick++) {
                CameraPose pose = pose(tracks.get(index).createKeyframeChange(tick + 0.5f, null));
                out[tick - from] = pose == null ? new double[0] : pose.toArray();
            }
        });
        return out;
    }

    private static CameraPose pose(KeyframeChange change) {
        if (change instanceof KeyframeChangeCameraPosition camera) {
            return new CameraPose(camera.position().x, camera.position().y, camera.position().z, camera.yaw(), camera.pitch(), camera.roll());
        }
        return null;
    }

    private static double maxPoseDiff(TreeMap<Integer, CameraPose> a, TreeMap<Integer, CameraPose> b) {
        if (!a.keySet().equals(b.keySet())) {
            return Double.POSITIVE_INFINITY;
        }
        double max = 0;
        for (Map.Entry<Integer, CameraPose> entry : a.entrySet()) {
            double[] x = entry.getValue().toArray();
            double[] y = b.get(entry.getKey()).toArray();
            for (int i = 0; i < 6; i++) {
                max = Math.max(max, Math.abs(x[i] - y[i]));
            }
        }
        ObsidianClient.LOGGER.info("PARENT-TEST max difference {}", max);
        return max;
    }

    private static double maxDiff(double[][] a, double[][] b) {
        double max = 0;
        for (int i = 0; i < a.length; i++) {
            if (a[i].length != b[i].length) {
                return Double.POSITIVE_INFINITY;
            }
            for (int c = 0; c < a[i].length; c++) {
                max = Math.max(max, Math.abs(a[i][c] - b[i][c]));
            }
        }
        ObsidianClient.LOGGER.info("PARENT-TEST max difference {}", max);
        return max;
    }

    /** Records the camera position Flashback's keyframe loop applies. */
    private static final class Capture implements KeyframeHandler {
        CameraPose pose;

        @Override
        public boolean supportsKeyframeChange(Class<? extends KeyframeChange> clazz) {
            return clazz == KeyframeChangeCameraPosition.class;
        }

        @Override
        public void applyCameraPosition(Vector3d position, double yaw, double pitch, double roll) {
            this.pose = new CameraPose(position.x, position.y, position.z, yaw, pitch, roll);
        }
    }

    private static Capture apply(EditorState state, float tick) {
        Capture capture = new Capture();
        state.applyKeyframes(capture, tick);
        return capture;
    }

    private static void check(String what, boolean ok) {
        ObsidianClient.LOGGER.info("PARENT-TEST {} {}", ok ? "PASS" : "FAIL", what);
    }
}
