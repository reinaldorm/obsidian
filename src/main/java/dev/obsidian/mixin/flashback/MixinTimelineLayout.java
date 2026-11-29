package dev.obsidian.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import dev.obsidian.client.editor.GraphEditorWindow;
import dev.obsidian.client.editor.TimelineHeader;
import dev.obsidian.ui.ImColors;
import dev.obsidian.ui.TrackHeaderLayout;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiStyleVar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Timeline layout changes: the "Add Element" / scene row is pinned to the top of the track list (scene dropdown
 * stretching, accent "+" on the right), and the Timeline's dock node is remembered so extra tabs can join it.
 * <p>
 * The track list's vertical origin ({@code contentY}) feeds track names, keyframes, clicks and drags alike, so
 * pushing it down by the header height keeps them all aligned.
 */
@Mixin(value = TimelineWindow.class, remap = false)
public abstract class MixinTimelineLayout {

    @Inject(method = "render", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImGui;begin(Ljava/lang/String;I)Z", shift = At.Shift.AFTER))
    private static void obsidian$rememberDock(CallbackInfo ci) {
        GraphEditorWindow.setTimelineDockId(ImGui.getWindowDockID());
    }

    // Lets Flashback show the track scrollbar whenever the tracks plus the (taller) header overflow.
    @ModifyVariable(method = "renderInner", at = @At("STORE"), name = "totalTrackHeight")
    private static float obsidian$countHeader(float totalTrackHeight) {
        TimelineHeader.beginFrame();
        return TimelineHeader.layout().adjustTrackListHeight(totalTrackHeight, TimelineHeader.rowHeightWithSpacing());
    }

    @ModifyVariable(method = "renderInner", at = @At("STORE"), name = "contentY")
    private static float obsidian$makeRoomForHeader(float contentY) {
        return contentY + TimelineHeader.beginFrame();
    }

    // Keyframe area clip: start below the header so scrolled tracks don't show through it.
    @WrapOperation(method = "renderInner", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImDrawList;pushClipRect(FFFF)V", ordinal = 0))
    private static void obsidian$clipKeyframesBelowHeader(ImDrawList list, float x1, float y1, float x2, float y2,
                                                          Operation<Void> original) {
        original.call(list, x1, y1 + TimelineHeader.layout().height(), x2, y2);
    }

    @Inject(method = "renderKeyframeElements", at = @At("HEAD"))
    private static void obsidian$beginTracks(float x, float y, int cursorTicks, int middleX, CallbackInfo ci) {
        TimelineHeader.beginTracks(x, middleX);
    }

    @WrapOperation(method = "renderKeyframeElements", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImGui;smallButton(Ljava/lang/String;)Z"))
    private static boolean obsidian$plusButton(String label, Operation<Boolean> original) {
        return TimelineHeader.drawRow(ImColors.visibleLabel(label));
    }

    // Second setNextItemWidth in the method is the scene dropdown (the first is the track rename field).
    @WrapOperation(method = "renderKeyframeElements", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImGui;setNextItemWidth(F)V", ordinal = 1))
    private static void obsidian$dropdownWidth(float width, Operation<Void> original) {
        original.call(TimelineHeader.dropdownWidth());
    }

    // The scene dropdown pushes FramePadding (4, 0); give it the header's roomier padding.
    @WrapOperation(method = "renderKeyframeElements", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImGui;pushStyleVar(IFF)V"))
    private static void obsidian$dropdownPadding(int styleVar, float x, float y, Operation<Void> original) {
        if (styleVar == ImGuiStyleVar.FramePadding && x == 4 && y == 0) {
            TrackHeaderLayout layout = TimelineHeader.layout();
            original.call(styleVar, layout.framePadX(), layout.framePadY());
        } else {
            original.call(styleVar, x, y);
        }
    }
}
