package dev.obsidian.client;

import com.google.gson.JsonElement;
import com.moulberry.flashback.FlashbackGson;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeFov;
import com.moulberry.flashback.keyframe.impl.FOVKeyframe;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.keyframe.types.FOVKeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.ObsidianClient;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.curve.EasePreset;

/**
 * Development-only runtime check of custom curves inside a real Flashback editor (unit tests can't exercise the
 * mixins). Enabled with {@code OBSIDIAN_DEV_CURVE_TEST=1} in editor mode; results are logged as
 * {@code CURVE-TEST PASS/FAIL ...}. It adds a "Curve test" FOV track to the dev replay; on later launches it checks
 * that the track's curve was saved and loaded back.
 */
public final class DevCurveSelfTest {

    private static final String TRACK_NAME = "Curve test";

    private DevCurveSelfTest() {
    }

    public static void run() {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) {
            fail("no editor state");
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack existing = null;
            for (KeyframeTrack track : scene.keyframeTracks) {
                if (TRACK_NAME.equals(track.customName)) {
                    existing = track;
                }
            }
            if (existing != null) {
                Keyframe first = existing.keyframesByTick.get(0);
                CubicBezierEase loaded = first == null ? null : CurveKeyframes.get(first);
                check("curve persisted in the saved editor state", EasePreset.BACK_OUT.curve().equals(loaded));
                checkTrack(existing);
                return;
            }

            KeyframeTrack track = new KeyframeTrack(FOVKeyframeType.INSTANCE);
            track.customName = TRACK_NAME;
            track.enabled = false; // don't change the dev camera
            FOVKeyframe a = new FOVKeyframe(30, InterpolationType.LINEAR);
            FOVKeyframe b = new FOVKeyframe(90, InterpolationType.LINEAR);
            FOVKeyframe c = new FOVKeyframe(50, InterpolationType.LINEAR);
            CurveKeyframes.set(a, EasePreset.BACK_OUT.curve());
            track.keyframesByTick.put(0, a);
            track.keyframesByTick.put(40, b);
            track.keyframesByTick.put(80, c);
            scene.keyframeTracks.add(track);
            state.markDirty();

            check("fallback preset keeps the linear incoming side", a.interpolationType() == InterpolationType.LINEAR);
            checkTrack(track);

            Keyframe copy = a.copy();
            check("copy() keeps the curve", EasePreset.BACK_OUT.curve().equals(CurveKeyframes.get(copy)));
            check("copy() of a keyframe without a curve has none", CurveKeyframes.get(b.copy()) == null);

            JsonElement json = FlashbackGson.COMPRESSED.toJsonTree(a, Keyframe.class);
            check("JSON has obsidian_ease", json.getAsJsonObject().has(CurveKeyframes.JSON_KEY));
            Keyframe back = FlashbackGson.COMPRESSED.fromJson(json, Keyframe.class);
            check("JSON round trip keeps the curve", EasePreset.BACK_OUT.curve().equals(CurveKeyframes.get(back)));
            JsonElement plain = FlashbackGson.COMPRESSED.toJsonTree(b, Keyframe.class);
            check("JSON of a keyframe without a curve is unchanged", !plain.getAsJsonObject().has(CurveKeyframes.JSON_KEY));

            // Editor states are saved as maps of keyframes, where Gson uses each keyframe's own adapter.
            String saved = FlashbackGson.COMPRESSED.toJson(state, EditorState.class);
            check("editor state JSON contains the curve", saved.contains("\"" + CurveKeyframes.JSON_KEY + "\""));
            EditorState reloaded = FlashbackGson.COMPRESSED.fromJson(saved, EditorState.class);
            boolean found = false;
            for (KeyframeTrack t : reloaded.getCurrentScene(reloaded.acquireRead()).keyframeTracks) {
                if (TRACK_NAME.equals(t.customName) && t.keyframesByTick.get(0) != null) {
                    found = EasePreset.BACK_OUT.curve().equals(CurveKeyframes.get(t.keyframesByTick.get(0)));
                }
            }
            check("editor state round trip keeps the curve", found);
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("CURVE-TEST FAIL: exception", e);
        } finally {
            state.release(stamp);
        }
    }

    private static void checkTrack(KeyframeTrack track) {
        check("start value exact", Math.abs(fov(track, 0) - 30) < 1e-3);
        check("end value exact", Math.abs(fov(track, 40) - 90) < 1e-3);

        // Back-out overshoots past the target value before settling on it.
        float peak = 0;
        for (int t = 1; t < 40; t++) {
            peak = Math.max(peak, fov(track, t));
        }
        check("curved segment overshoots (peak " + peak + " > 90)", peak > 90.5f);

        // Same segment evaluated the way Flashback does without a curve (linear preset, linear progress).
        double expectedLinearMid = new KeyframeChangeFov(30).interpolate(new KeyframeChangeFov(90), 0.5) instanceof KeyframeChangeFov f ? f.fov() : 0;
        double eased = EasePreset.BACK_OUT.curve().apply(0.5);
        double expectedCurvedMid = new KeyframeChangeFov(30).interpolate(new KeyframeChangeFov(90), eased) instanceof KeyframeChangeFov f ? f.fov() : 0;
        check("mid value follows the curve, not Flashback's linear", Math.abs(fov(track, 20) - expectedCurvedMid) < 1e-3
            && Math.abs(fov(track, 20) - expectedLinearMid) > 1);

        // Second segment has no curve: Flashback's own linear evaluation.
        double expectedSecondMid = new KeyframeChangeFov(90).interpolate(new KeyframeChangeFov(50), 0.5) instanceof KeyframeChangeFov f ? f.fov() : 0;
        check("segment without a curve still uses Flashback", Math.abs(fov(track, 60) - expectedSecondMid) < 1e-3);
    }

    private static float fov(KeyframeTrack track, float tick) {
        KeyframeChange change = track.createKeyframeChange(tick, null);
        return change instanceof KeyframeChangeFov f ? f.fov() : Float.NaN;
    }

    private static void check(String what, boolean ok) {
        if (ok) {
            ObsidianClient.LOGGER.info("CURVE-TEST PASS: {}", what);
        } else {
            fail(what);
        }
    }

    private static void fail(String what) {
        ObsidianClient.LOGGER.error("CURVE-TEST FAIL: {}", what);
    }
}
