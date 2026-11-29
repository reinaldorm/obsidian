package dev.obsidian.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * Recolors the timeline's hard-coded accents (orange selection and export range, cyan zoom handles, white
 * playhead, red drag preview) to the Obsidian accent. Constants are ImGui ABGR values from Flashback 0.39.9.
 */
@Mixin(value = TimelineWindow.class, remap = false)
public abstract class MixinTimelineWindow {

    // Drag-select rectangle fill and outline.
    @ModifyConstant(method = "renderInner", constant = @Constant(intValue = 0x80DD6000))
    private static int obsidian$dragSelectFill(int original) {
        return abgr(Palette.ACCENT, 0x50);
    }

    @ModifyConstant(method = "renderInner", constant = @Constant(intValue = 0xFFDD6000))
    private static int obsidian$dragSelectOutline(int original) {
        return abgr(Palette.ACCENT);
    }

    // Zoom bar resize handles.
    @ModifyConstant(method = "renderInner", constant = @Constant(intValue = 0xFFAAAA00))
    private static int obsidian$zoomHandles(int original) {
        return abgr(Palette.ACCENT);
    }

    // Export range overlay and its edges.
    @ModifyConstant(method = "renderExportBar", constant = @Constant(intValue = 0x60FFAA00))
    private static int obsidian$exportRangeFill(int original) {
        return abgr(Palette.ACCENT, 0x50);
    }

    @ModifyConstant(method = "renderExportBar", constant = @Constant(intValue = 0xFFFFAA00))
    private static int obsidian$exportRangeEdge(int original) {
        return abgr(Palette.ACCENT);
    }

    // Playhead: current position in accent, "behind the replay" in dimmed accent.
    @ModifyConstant(method = "renderPlaybackHead", constant = @Constant(intValue = -1))
    private static int obsidian$playhead(int original) {
        return abgr(Palette.ACCENT_HOVER);
    }

    @ModifyConstant(method = "renderPlaybackHead", constant = @Constant(intValue = 0x80FFFFFF))
    private static int obsidian$playheadBehind(int original) {
        return abgr(Palette.ACCENT_HOVER, 0x80);
    }

    // Keyframes being dragged (were red).
    @ModifyConstant(method = "renderKeyframes", constant = @Constant(intValue = 0xFF0000FF))
    private static int obsidian$draggedKeyframe(int original) {
        return abgr(Palette.ACCENT_HOVER);
    }

    @ModifyConstant(method = "renderKeyframes", constant = @Constant(intValue = 0x800000FF))
    private static int obsidian$draggedKeyframeDisabled(int original) {
        return abgr(Palette.ACCENT_HOVER, 0x80);
    }

    // Structural lines (track list divider, ruler baseline, end-of-replay line) were pure white.
    @WrapOperation(method = "renderInner", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImDrawList;addLine(FFFFI)V"))
    private static void obsidian$structureLines(ImDrawList list, float x1, float y1, float x2, float y2, int colour,
                                               Operation<Void> original) {
        original.call(list, x1, y1, x2, y2, colour == -1 ? abgr(Palette.LINE_GRID_STRONG) : colour);
    }

    // Ruler ticks and timestamps.
    @WrapOperation(method = "renderSeparators", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImDrawList;addLine(FFFFI)V"))
    private static void obsidian$rulerTicks(ImDrawList list, float x1, float y1, float x2, float y2, int colour,
                                           Operation<Void> original) {
        original.call(list, x1, y1, x2, y2, colour == -1 ? abgr(Palette.TEXT_MUTED) : colour);
    }

    @WrapOperation(method = "renderSeparators", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImDrawList;addText(FFILjava/lang/String;)V"))
    private static void obsidian$rulerText(ImDrawList list, float x, float y, int colour, String text, Operation<Void> original) {
        int themed = colour == -1 ? abgr(Palette.TEXT_BODY) : colour == 0xFF808080 ? abgr(Palette.TEXT_MUTED) : colour;
        original.call(list, x, y, themed, text);
    }

    // Zoom bar pill (was solid white).
    @WrapOperation(method = "renderInner", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImDrawList;addRectFilled(FFFFII)V"))
    private static void obsidian$zoomBar(ImDrawList list, float x1, float y1, float x2, float y2, int colour, int rounding,
                                       Operation<Void> original) {
        int themed = colour == -1 ? abgr(Palette.BG_RAISED_HOVER) : colour == 0xFF404040 ? abgr(Palette.BG_RAISED) : colour;
        original.call(list, x1, y1, x2, y2, themed, rounding);
    }
}
