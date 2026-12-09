package dev.obsidian.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.state.EditorScene;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.client.editor.CurveEditorWindow;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.curve.EaseHolder;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.TreeMap;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * Timeline hooks for custom curves: an "Edit curve" button in the keyframe popup (opens the Curve Editor), picking a
 * Flashback preset in that popup removes the custom curve, and keyframes with a curve show a tiny preview of it.
 */
@Mixin(value = TimelineWindow.class, remap = false)
public abstract class MixinTimelineCurves {

    @Shadow private static float y;
    @Shadow private static float mouseY;
    @Shadow private static EditorScene editorScene;
    @Shadow private static int editingKeyframeTrack;
    @Shadow private static int editingKeyframeTick;

    // ------------------------------------------------------------------ tab strip clicks

    // Flashback treats any click in the timeline's horizontal span as a timeline click, including clicks on the tab
    // strip above it, which cleared the selection when switching to the Graph Editor tab. Ignore clicks above the
    // timeline's content.
    @org.spongepowered.asm.mixin.injection.Inject(method = "handleClick", at = @At("HEAD"), cancellable = true)
    private static void obsidian$ignoreTabStripClicks(com.moulberry.flashback.playback.ReplayServer replayServer, int totalTicks,
                                                      float contentY, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (mouseY < y) {
            ci.cancel();
        }
    }

    // ------------------------------------------------------------------ keyframe popup

    @WrapOperation(method = "renderKeyframeOptionsPopup", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/editor/ui/ImGuiHelper;combo(Ljava/lang/String;[I[Ljava/lang/String;)Z"))
    private static boolean obsidian$curveControls(String label, int[] type, String[] names, Operation<Boolean> original) {
        boolean changed = original.call(label, type, names);
        if (obsidian$editingHasCurve()) {
            ImGui.textDisabled("Custom curve, edited in the Curve Editor");
        }
        if (ImGui.button("Edit curve")) {
            CurveEditorWindow.requestFocus();
            ImGui.closeCurrentPopup();
        }
        return changed;
    }

    // Flashback copies each selected keyframe and sets the chosen preset on the copy; drop the custom curve there,
    // since choosing a Flashback preset means "use this preset".
    @WrapOperation(method = "renderKeyframeOptionsPopup", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/keyframe/Keyframe;interpolationType(Lcom/moulberry/flashback/keyframe/interpolation/InterpolationType;)V"))
    private static void obsidian$presetClearsCurve(Keyframe keyframe, InterpolationType type, Operation<Void> original) {
        original.call(keyframe, type);
        ((EaseHolder) keyframe).obsidian$setEase(null);
    }

    private static boolean obsidian$editingHasCurve() {
        if (editorScene == null || editingKeyframeTrack < 0 || editingKeyframeTrack >= editorScene.keyframeTracks.size()) {
            return false;
        }
        Keyframe keyframe = editorScene.keyframeTracks.get(editingKeyframeTrack).keyframesByTick.get(editingKeyframeTick);
        return keyframe != null && CurveKeyframes.get(keyframe) != null;
    }

    // ------------------------------------------------------------------ curve marker

    @WrapOperation(method = "renderKeyframes", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/keyframe/Keyframe;drawOnTimeline(Limgui/moulberry90/ImDrawList;IFFIFFFILjava/util/TreeMap;)V",
        ordinal = 0))
    private static void obsidian$markerSelected(Keyframe keyframe, ImDrawList list, int size, float midX, float midY, int colour,
                                                float scale, float minX, float maxX, int tick, TreeMap<Integer, Keyframe> times,
                                                Operation<Void> original) {
        original.call(keyframe, list, size, midX, midY, colour, scale, minX, maxX, tick, times);
        obsidian$drawMarker(keyframe, list, size, midX, midY, true);
    }

    @WrapOperation(method = "renderKeyframes", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/keyframe/Keyframe;drawOnTimeline(Limgui/moulberry90/ImDrawList;IFFIFFFILjava/util/TreeMap;)V",
        ordinal = 1))
    private static void obsidian$markerUnselected(Keyframe keyframe, ImDrawList list, int size, float midX, float midY, int colour,
                                                  float scale, float minX, float maxX, int tick, TreeMap<Integer, Keyframe> times,
                                                  Operation<Void> original) {
        original.call(keyframe, list, size, midX, midY, colour, scale, minX, maxX, tick, times);
        obsidian$drawMarker(keyframe, list, size, midX, midY, false);
    }

    /** A tiny preview of the keyframe's curve just right of it, pointing towards the segment it shapes. */
    private static void obsidian$drawMarker(Keyframe keyframe, ImDrawList list, int size, float midX, float midY, boolean selected) {
        dev.obsidian.client.channel.TimelineChannelMarks.draw(keyframe, list, size, midX, midY, selected);
        CubicBezierEase ease = CurveKeyframes.get(keyframe);
        if (ease == null) {
            return;
        }
        float w = size * 1.8f;
        float h = size * 1.3f;
        float left = midX + size * 1.35f;
        float bottom = midY + h / 2f;
        float y1 = (float) Math.max(-0.35, Math.min(1.35, ease.y1()));
        float y2 = (float) Math.max(-0.35, Math.min(1.35, ease.y2()));
        int color = abgr(selected ? Palette.ACCENT_HOVER : Palette.ACCENT);
        list.addBezierCubic(left, bottom,
            left + (float) ease.x1() * w, bottom - y1 * h,
            left + (float) ease.x2() * w, bottom - y2 * h,
            left + w, bottom - h, color, Math.max(1.5f, size * 0.22f));
    }
}
