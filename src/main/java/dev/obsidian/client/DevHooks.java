package dev.obsidian.client;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.keyframe.impl.FOVKeyframe;
import com.moulberry.flashback.keyframe.types.FOVKeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.client.editor.CurveEditorWindow;
import dev.obsidian.client.editor.GraphEditorWindow;
import dev.obsidian.client.editor.TimelineDock;
import com.moulberry.flashback.screen.select_replay.SelectReplayScreen;
import dev.obsidian.ObsidianClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Development-only automation for screenshotting UI in a headless client. Does nothing unless the
 * {@code OBSIDIAN_DEV_SCREEN} environment variable is set, which only happens in local runClient sessions.
 *
 * <ul>
 *   <li>{@code OBSIDIAN_DEV_SCREEN=replays}: open the replay browser from the title screen (through Flashback's
 *       own screen, so the replacement mixin is exercised).</li>
 *   <li>{@code OBSIDIAN_DEV_SCREEN=editor}: open the Flashback editor on {@code flashback/replays/obsidian-dev.zip}.
 *       If that replay doesn't exist yet, create a test world, record a few seconds, save it and quit; the next
 *       launch then opens it.</li>
 *   <li>{@code OBSIDIAN_DEV_TRACKS=n}: in editor mode, add {@code n} test FOV tracks with keyframes.</li>
 *   <li>{@code OBSIDIAN_DEV_TAB=curve|graph|timeline}: in editor mode, open the Curve Editor, show the Graph Editor
 *   (adds a test camera track and selects every keyframe) or select the Timeline tab.</li>
 *   <li>{@code OBSIDIAN_DEV_CURVE_TEST=1}: in editor mode, run {@link DevCurveSelfTest} (logs CURVE-TEST lines).</li>
 *   <li>{@code OBSIDIAN_DEV_CHANNEL_TEST=1}: in editor mode, run {@link DevChannelSelfTest} (logs CHANNEL-TEST lines).</li>
 *   <li>{@code OBSIDIAN_DEV_PARENT_TEST=1}: in editor mode, run {@link DevParentSelfTest} (logs PARENT-TEST lines).</li>
 *   <li>{@code OBSIDIAN_DEV_PARENT_VIEW=1}: in editor mode, look at the parent test null with the camera path shown.</li>
 *   <li>{@code OBSIDIAN_DEV_DOWN=n}: press the down arrow {@code n} times once the replay browser has loaded.</li>
 * </ul>
 */
public final class DevHooks {

    private static final String DEV_REPLAY = "obsidian-dev.zip";
    private static final String DEV_WORLD = "obsidian-dev";

    private enum Phase { WAIT_TITLE, IN_WORLD, RECORDING, SAVING, OPENING, DONE }

    private static Phase phase = Phase.WAIT_TITLE;
    private static int ticks;
    private static long lastSize = -1;

    private DevHooks() {
    }

    public static void register() {
        String screen = System.getenv("OBSIDIAN_DEV_SCREEN");
        if ("replays".equals(screen)) {
            registerReplayBrowser(parseInt(System.getenv("OBSIDIAN_DEV_DOWN")));
        } else if ("editor".equals(screen)) {
            ObsidianClient.LOGGER.info("Dev hook active: opening editor");
            ClientTickEvents.END_CLIENT_TICK.register(DevHooks::tickEditor);
        }
    }

    private static void registerReplayBrowser(int presses) {
        ObsidianClient.LOGGER.info("Dev hook active: opening replay browser");
        int[] count = {-1};
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (count[0] < 0) {
                if (client.screen instanceof TitleScreen title) {
                    client.setScreen(new SelectReplayScreen(title));
                    ObsidianClient.LOGGER.info("Dev hook: replay browser opened");
                    count[0] = 0;
                }
                return;
            }
            count[0]++;
            if (count[0] == 40 && client.screen != null) {
                for (int i = 0; i < presses; i++) {
                    client.screen.keyPressed(GLFW.GLFW_KEY_DOWN, 0, 0);
                }
            }
        });
    }

    private static void tickEditor(Minecraft client) {
        Path devReplay = Flashback.getReplayFolder().resolve(DEV_REPLAY);
        ticks++;
        switch (phase) {
            case WAIT_TITLE -> {
                if (!(client.screen instanceof TitleScreen)) {
                    return;
                }
                if (Files.exists(devReplay)) {
                    ObsidianClient.LOGGER.info("Dev hook: opening {}", devReplay);
                    Flashback.openReplayWorld(devReplay);
                    phase = Phase.OPENING;
                } else {
                    createOrOpenWorld(client);
                    phase = Phase.IN_WORLD;
                }
                ticks = 0;
            }
            case IN_WORLD -> {
                if (client.player == null || client.level == null || client.screen != null) {
                    ticks = 0;
                    return;
                }
                if (ticks == 100) {
                    ObsidianClient.LOGGER.info("Dev hook: recording test replay");
                    Flashback.startRecordingReplay();
                    phase = Phase.RECORDING;
                    ticks = 0;
                }
            }
            case RECORDING -> {
                if (client.player != null) {
                    client.player.setYRot(client.player.getYRot() + 0.6f); // slow pan so the clip has motion
                }
                if (ticks == 160) {
                    Flashback.getConfig().recordingControls.quicksave = true;
                    Flashback.finishRecordingReplay();
                    phase = Phase.SAVING;
                    ticks = 0;
                }
            }
            case SAVING -> {
                // Wait for Flashback's exporter to finish writing, then store the clip and quit. Disconnecting
                // from the world right after recording can hang, so the screenshot script relaunches instead.
                if (ticks % 20 != 0) {
                    return;
                }
                Optional<Path> newest = newestReplay();
                if (newest.isEmpty()) {
                    return;
                }
                long size = newest.get().toFile().length();
                if (size > 0 && size == lastSize) {
                    try {
                        Files.move(newest.get(), devReplay, StandardCopyOption.REPLACE_EXISTING);
                        ObsidianClient.LOGGER.info("Dev hook: test replay saved, quitting");
                    } catch (IOException e) {
                        ObsidianClient.LOGGER.error("Dev hook: could not store test replay", e);
                    }
                    phase = Phase.DONE;
                    client.stop();
                }
                lastSize = size;
            }
            case OPENING -> {
                if (Flashback.isInReplay() && client.screen == null && ticks > 40) {
                    addTestTracks(parseInt(System.getenv("OBSIDIAN_DEV_TRACKS")));
                    if ("1".equals(System.getenv("OBSIDIAN_DEV_CURVE_TEST"))) {
                        DevCurveSelfTest.run();
                    }
                    if ("1".equals(System.getenv("OBSIDIAN_DEV_CHANNEL_TEST"))) {
                        DevChannelSelfTest.run();
                    }
                    if ("1".equals(System.getenv("OBSIDIAN_DEV_PARENT_TEST"))) {
                        DevParentSelfTest.run();
                    }
                    if ("1".equals(System.getenv("OBSIDIAN_DEV_PARENT_VIEW"))) {
                        DevParentSelfTest.view();
                    }
                    String tab = System.getenv("OBSIDIAN_DEV_TAB");
                    if ("curve".equals(tab)) {
                        CurveEditorWindow.requestFocus();
                    } else if ("graph".equals(tab)) {
                        addGraphTestTrack();
                        GraphEditorWindow.requestFocus();
                    } else if ("timeline".equals(tab)) {
                        TimelineDock.requestTimelineFocus();
                    }
                    ObsidianClient.LOGGER.info("Dev hook: editor opened");
                    phase = Phase.DONE;
                }
            }
            case DONE -> {
            }
        }
    }

    /** A camera track with a varied path (Linear, Ease, Hold and a custom curve), then selects every keyframe. */
    private static void addGraphTestTrack() {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            KeyframeTrack track = new KeyframeTrack(com.moulberry.flashback.keyframe.types.CameraKeyframeType.INSTANCE);
            track.customName = "Camera test";
            track.keyframesByTick.put(10, new com.moulberry.flashback.keyframe.impl.CameraKeyframe(
                new org.joml.Vector3d(0, 70, 0), 0, 10, 0, com.moulberry.flashback.keyframe.interpolation.InterpolationType.LINEAR));
            track.keyframesByTick.put(50, new com.moulberry.flashback.keyframe.impl.CameraKeyframe(
                new org.joml.Vector3d(8, 74, 3), 60, -5, 0, com.moulberry.flashback.keyframe.interpolation.InterpolationType.EASE_IN_OUT));
            com.moulberry.flashback.keyframe.impl.CameraKeyframe third = new com.moulberry.flashback.keyframe.impl.CameraKeyframe(
                new org.joml.Vector3d(12, 71, 10), 90, 15, 5, com.moulberry.flashback.keyframe.interpolation.InterpolationType.SMOOTH);
            dev.obsidian.client.curve.CurveKeyframes.set(third, dev.obsidian.curve.EasePreset.BACK_OUT.curve());
            track.keyframesByTick.put(90, third);
            track.keyframesByTick.put(130, new com.moulberry.flashback.keyframe.impl.CameraKeyframe(
                new org.joml.Vector3d(4, 72, 14), 120, 0, 0, com.moulberry.flashback.keyframe.interpolation.InterpolationType.HOLD));
            track.keyframesByTick.put(150, new com.moulberry.flashback.keyframe.impl.CameraKeyframe(
                new org.joml.Vector3d(0, 76, 8), 100, -10, 0, com.moulberry.flashback.keyframe.interpolation.InterpolationType.LINEAR));
            scene.keyframeTracks.add(0, track);
            java.util.List<com.moulberry.flashback.editor.SelectedKeyframes> selected =
                dev.obsidian.mixin.flashback.TimelineWindowAccessor.obsidian$getSelected();
            selected.clear();
            for (int i = 0; i < Math.min(2, scene.keyframeTracks.size()); i++) {
                KeyframeTrack t = scene.keyframeTracks.get(i);
                selected.add(new com.moulberry.flashback.editor.SelectedKeyframes(t.keyframeType, i,
                    new it.unimi.dsi.fastutil.ints.IntOpenHashSet(t.keyframesByTick.keySet())));
            }
            state.markDirty();
        } finally {
            state.release(stamp);
        }
    }

    private static void addTestTracks(int count) {
        EditorState state = EditorStateManager.getCurrent();
        if (count <= 0 || state == null) {
            return;
        }
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (int i = 0; i < count; i++) {
                KeyframeTrack track = new KeyframeTrack(FOVKeyframeType.INSTANCE);
                track.customName = "Test track " + (i + 1);
                // Shared ticks (20 on every track, 60 on every other one) exercise master keyframes.
                track.keyframesByTick.put(20, new FOVKeyframe(60 + i));
                if (i % 2 == 0) {
                    track.keyframesByTick.put(60, new FOVKeyframe(70));
                }
                track.keyframesByTick.put(90 + i * 6, new FOVKeyframe(80 - i));
                scene.keyframeTracks.add(track);
            }
            state.markDirty();
        } finally {
            state.release(stamp);
        }
    }

    private static void createOrOpenWorld(Minecraft client) {
        if (client.getLevelSource().levelExists(DEV_WORLD)) {
            client.createWorldOpenFlows().openWorld(DEV_WORLD, () -> client.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures());
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        LevelSettings settings = new LevelSettings(DEV_WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
            rules, WorldDataConfiguration.DEFAULT);
        client.createWorldOpenFlows().createFreshLevel(DEV_WORLD, settings, new WorldOptions(20261129L, true, false),
            WorldPresets::createNormalWorldDimensions, new TitleScreen());
    }

    private static Optional<Path> newestReplay() {
        try (Stream<Path> files = Files.list(Flashback.getReplayFolder())) {
            return files.filter(p -> p.getFileName().toString().endsWith(".zip"))
                .filter(p -> !p.getFileName().toString().equals(DEV_REPLAY))
                .max(Comparator.comparingLong(p -> p.toFile().lastModified()));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private static int parseInt(String value) {
        try {
            return value == null ? 0 : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
