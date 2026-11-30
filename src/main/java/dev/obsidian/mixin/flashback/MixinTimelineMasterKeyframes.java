package dev.obsidian.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.record.FlashbackMeta;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.client.editor.MasterKeyframeOverlay;
import dev.obsidian.timeline.MasterKeyframes;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiMouseButton;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeMap;

/**
 * Master keyframes in Flashback's timeline (see {@link MasterKeyframes}). Selection, dragging, deleting and copying
 * all go through Flashback's own code: a master click fills Flashback's selection with every keyframe at that tick
 * (on every track, including disabled/hidden ones) and starts Flashback's normal keyframe drag. Because the
 * selection is ordinary, dragging any selected keyframe afterwards moves them all, and Delete / Ctrl+C work too.
 */
@Mixin(value = TimelineWindow.class, remap = false)
public abstract class MixinTimelineMasterKeyframes {

    @Shadow private static float x;
    @Shadow private static float y;
    @Shadow private static float width;
    @Shadow private static float height;
    @Shadow private static float mouseX;
    @Shadow private static float mouseY;
    @Shadow private static int middleX;
    @Shadow private static EditorScene editorScene;
    @Shadow @Final private static List<SelectedKeyframes> selectedKeyframesList;
    @Shadow private static boolean grabbedKeyframe;
    @Shadow private static float grabbedKeyframeMouseX;
    @Shadow private static boolean enableKeyframeMovement;
    @Shadow private static int grabbedKeyframeTick;
    @Shadow private static int grabbedKeyframeTrack;
    @Shadow private static org.joml.Vector2f dragSelectOrigin;

    @Shadow
    private static int replayTickToTimelineX(int tick) {
        throw new AssertionError();
    }

    @Shadow
    private static void releaseGrabbed(ReplayServer replayServer, int totalTicks, float contentY) {
        throw new AssertionError();
    }

    @Shadow
    private static void performCopy(int totalTicks, boolean relativePosition, boolean relativeYaw, boolean relativePitch) {
        throw new AssertionError();
    }

    @Shadow
    private static void removeAllSelectedKeyframes() {
        throw new AssertionError();
    }

    // ------------------------------------------------------------------ collect live keyframe positions

    @Inject(method = "renderKeyframes", at = @At("HEAD"))
    private static void obsidian$beginMasterFrame(CallbackInfo ci) {
        MasterKeyframeOverlay.frame().clear();
    }

    // Selected keyframes are drawn at their live (dragged) tick, held in the local "newTick".
    @WrapOperation(method = "renderKeyframes", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/keyframe/Keyframe;drawOnTimeline(Limgui/moulberry90/ImDrawList;IFFIFFFILjava/util/TreeMap;)V",
        ordinal = 0))
    private static void obsidian$collectSelected(Keyframe keyframe, ImDrawList list, int size, float midX, float midY, int colour,
                                                 float scale, float minX, float maxX, int tick, TreeMap<Integer, Keyframe> times,
                                                 Operation<Void> original, @Local(name = "newTick") int newTick) {
        MasterKeyframeOverlay.frame().add(newTick, true);
        original.call(keyframe, list, size, midX, midY, colour, scale, minX, maxX, tick, times);
    }

    @WrapOperation(method = "renderKeyframes", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/keyframe/Keyframe;drawOnTimeline(Limgui/moulberry90/ImDrawList;IFFIFFFILjava/util/TreeMap;)V",
        ordinal = 1))
    private static void obsidian$collectUnselected(Keyframe keyframe, ImDrawList list, int size, float midX, float midY, int colour,
                                                   float scale, float minX, float maxX, int tick, TreeMap<Integer, Keyframe> times,
                                                   Operation<Void> original) {
        MasterKeyframeOverlay.frame().add(tick, false);
        original.call(keyframe, list, size, midX, midY, colour, scale, minX, maxX, tick, times);
    }

    // ------------------------------------------------------------------ draw

    @Inject(method = "renderInner", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lcom/moulberry/flashback/editor/ui/windows/TimelineWindow;renderKeyframes(FFFIFI)V"))
    private static void obsidian$drawMasters(ReplayServer replayServer, FlashbackMeta metadata, CallbackInfo ci) {
        MasterKeyframeOverlay.draw(x + middleX, x + width, y + height, tick -> x + replayTickToTimelineX(tick),
            mouseX, mouseY, grabbedKeyframe);
    }

    // ------------------------------------------------------------------ click / drag

    @Inject(method = "handleClick", at = @At("HEAD"), cancellable = true)
    private static void obsidian$clickMaster(ReplayServer replayServer, int totalTicks, float contentY, CallbackInfo ci) {
        if (editorScene == null || !MasterKeyframeOverlay.inStrip(mouseX, mouseY, x + middleX, x + width)) {
            return;
        }
        // The strip belongs to masters: never let the click fall through to Flashback's track hit test (it would
        // clamp to the first track).
        ci.cancel();
        releaseGrabbed(replayServer, totalTicks, contentY);

        boolean left = ImGui.isMouseClicked(ImGuiMouseButton.Left);
        boolean right = ImGui.isMouseClicked(ImGuiMouseButton.Right);
        int tick = MasterKeyframes.hitTest(MasterKeyframes.masterTicks(obsidian$trackTicks()),
            t -> x + replayTickToTimelineX(t), mouseX, MasterKeyframeOverlay.radius());

        if (tick < 0) {
            if (left) {
                // Empty spot in the strip: start Flashback's box selection here (Ctrl keeps the current selection).
                if (!ReplayUI.isCtrlOrCmdDown()) {
                    selectedKeyframesList.clear();
                }
                dragSelectOrigin = new org.joml.Vector2f(mouseX, mouseY);
            }
            return;
        }

        // ImGui only focuses a window on left click; focus the timeline for right click too, so keyboard shortcuts
        // (Delete, Ctrl+C, Ctrl+Z) reach it after using the master's menu.
        ImGui.setWindowFocus();

        if (right) {
            obsidian$selectAllAt(tick, false);
            MasterKeyframeOverlay.setMenuTick(tick);
            ImGui.openPopup(MasterKeyframeOverlay.MENU_ID);
        } else if (left) {
            boolean ctrl = ReplayUI.isCtrlOrCmdDown();
            boolean alreadySelected = obsidian$allSelectedAt(tick);
            if (ctrl && alreadySelected) {
                obsidian$deselectAllAt(tick); // Ctrl+click toggles, like Flashback does for keyframes
                return;
            }
            if (!alreadySelected) {
                obsidian$selectAllAt(tick, ctrl);
            }
            // When the master's keyframes are already selected, keep the whole selection (e.g. several masters) so
            // the drag moves all of it, just like grabbing an already-selected keyframe in Flashback.
            List<Integer> tracks = MasterKeyframes.tracksAt(tick, obsidian$trackTicks());
            // Start Flashback's own drag, exactly as if a selected keyframe at this tick was grabbed.
            grabbedKeyframe = true;
            grabbedKeyframeMouseX = mouseX;
            grabbedKeyframeTick = tick;
            grabbedKeyframeTrack = tracks.isEmpty() ? 0 : tracks.get(0);
            enableKeyframeMovement = false;
        }
    }

    // ------------------------------------------------------------------ right-click menu

    @Inject(method = "renderInner", at = @At("HEAD"))
    private static void obsidian$masterMenu(ReplayServer replayServer, FlashbackMeta metadata, CallbackInfo ci) {
        if (editorScene == null || !ImGui.beginPopup(MasterKeyframeOverlay.MENU_ID)) {
            return;
        }
        int tick = MasterKeyframeOverlay.menuTick();
        boolean hasKeyframes = tick >= 0 && !MasterKeyframes.tracksAt(tick, obsidian$trackTicks()).isEmpty();
        if (ImGui.menuItem("Delete all", MasterKeyframeOverlay.ICON_DELETE) && hasKeyframes) {
            obsidian$selectAllAt(tick, false);
            removeAllSelectedKeyframes();
            MasterKeyframeOverlay.setMenuTick(-1);
        }
        if (ImGui.menuItem("Copy all", MasterKeyframeOverlay.ICON_COPY) && hasKeyframes) {
            obsidian$selectAllAt(tick, false);
            performCopy(replayServer.getTotalReplayTicks(), false, false, false);
        }
        ImGui.endPopup();
    }

    // ------------------------------------------------------------------ helpers

    private static List<Collection<Integer>> obsidian$trackTicks() {
        List<Collection<Integer>> ticks = new ArrayList<>(editorScene.keyframeTracks.size());
        for (KeyframeTrack track : editorScene.keyframeTracks) {
            ticks.add(track.keyframesByTick.keySet());
        }
        return ticks;
    }

    /** Whether every keyframe at {@code tick} (all tracks) is currently selected. */
    private static boolean obsidian$allSelectedAt(int tick) {
        List<Integer> tracks = MasterKeyframes.tracksAt(tick, obsidian$trackTicks());
        if (tracks.isEmpty()) {
            return false;
        }
        for (int trackIndex : tracks) {
            boolean found = false;
            for (SelectedKeyframes selected : selectedKeyframesList) {
                if (selected.trackIndex() == trackIndex && selected.keyframeTicks().contains(tick)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static void obsidian$deselectAllAt(int tick) {
        for (SelectedKeyframes selected : selectedKeyframesList) {
            selected.keyframeTicks().remove(tick);
        }
        selectedKeyframesList.removeIf(selected -> selected.keyframeTicks().isEmpty());
    }

    /** Puts every keyframe at {@code tick} (all tracks) into Flashback's selection; {@code add} keeps the rest. */
    private static void obsidian$selectAllAt(int tick, boolean add) {
        if (!add) {
            selectedKeyframesList.clear();
        }
        for (int trackIndex : MasterKeyframes.tracksAt(tick, obsidian$trackTicks())) {
            KeyframeTrack track = editorScene.keyframeTracks.get(trackIndex);
            SelectedKeyframes existing = null;
            for (SelectedKeyframes selected : selectedKeyframesList) {
                if (selected.trackIndex() == trackIndex) {
                    existing = selected;
                    break;
                }
            }
            if (existing != null) {
                existing.keyframeTicks().add(tick);
            } else {
                IntOpenHashSet set = new IntOpenHashSet();
                set.add(tick);
                selectedKeyframesList.add(new SelectedKeyframes(track.keyframeType, trackIndex, set));
            }
        }
    }
}
