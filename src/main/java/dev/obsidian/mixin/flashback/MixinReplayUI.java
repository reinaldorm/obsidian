package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.editor.ui.ReplayUI;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.obsidian.client.editor.EditorFonts;
import dev.obsidian.client.editor.MasterKeyframeOverlay;
import imgui.moulberry90.ImFontGlyphRangesBuilder;
import dev.obsidian.client.editor.CurveEditorWindow;
import dev.obsidian.client.editor.GraphEditorWindow;
import dev.obsidian.client.editor.TimelineDock;
import dev.obsidian.client.editor.ObsidianTheme;
import dev.obsidian.ui.ImColors;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Swaps the editor's main font (Inter) for Sora, and keeps the theme's sizes in step when the UI scale changes
 * (Flashback rebuilds fonts on a scale change but doesn't re-apply its style).
 */
@Mixin(value = ReplayUI.class, remap = false)
public abstract class MixinReplayUI {

    @Shadow
    private static String languageCode;

    @Inject(method = "loadFont", at = @At("HEAD"), cancellable = true)
    private static void obsidian$useSora(String name, CallbackInfoReturnable<byte[]> cir) {
        if ("inter-medium.ttf".equals(name) && EditorFonts.supportsLanguage(languageCode)) {
            byte[] sora = EditorFonts.sora();
            if (sora != null) {
                cir.setReturnValue(sora);
            }
        }
    }

    // initFonts can run outside the editor's ImGui context (e.g. on a language reload), so only mark the theme
    // stale here and apply it at the start of the next editor frame, where the context is current.
    @Inject(method = "initFonts", at = @At("TAIL"))
    private static void obsidian$markThemeStale(String languageCode, CallbackInfo ci) {
        ObsidianTheme.markStale();
    }

    @Inject(method = "drawOverlayInternal", at = @At(value = "INVOKE", target = "Limgui/moulberry90/ImGui;newFrame()V"))
    private static void obsidian$refreshTheme(CallbackInfo ci) {
        ObsidianTheme.applyIfStale(ImGui.getStyle());
    }

    // Focus outline around the game view (was blue).
    @ModifyConstant(method = "drawOverlayInternal", constant = @Constant(intValue = 0xFFC25823))
    private static int obsidian$viewportFocusOutline(int original) {
        return ImColors.abgr(Palette.ACCENT);
    }

    // Extra timeline tabs render right after the Timeline, so they can dock into its node.
    @Inject(method = "drawOverlayInternal", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/editor/ui/windows/TimelineWindow;render()V", shift = At.Shift.AFTER))
    private static void obsidian$renderTimelineTabs(CallbackInfo ci) {
        GraphEditorWindow.render();
        TimelineDock.applyRequests();
        CurveEditorWindow.render();
    }

    // Flashback only bakes the icon glyphs it uses; add the ones Obsidian's menus need.
    @WrapOperation(method = "buildMaterialIconRanges", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImFontGlyphRangesBuilder;buildRanges()[S"))
    private static short[] obsidian$addIcons(ImFontGlyphRangesBuilder builder, Operation<short[]> original) {
        builder.addChar(MasterKeyframeOverlay.ICON_COPY.charAt(0));
        builder.addChar(MasterKeyframeOverlay.ICON_DELETE.charAt(0));
        builder.addChar(CurveEditorWindow.ICON_RESET.charAt(0));
        builder.addChar(dev.obsidian.client.editor.GraphEditorWindow.ICON_LINK.charAt(0));
        builder.addChar(dev.obsidian.client.editor.GraphEditorWindow.ICON_UNLINK.charAt(0));
        builder.addChar(dev.obsidian.client.parent.ParentTimeline.ICON_NULL.charAt(0));
        builder.addChar(dev.obsidian.client.parent.ParentTimeline.ICON_CHILD.charAt(0));
        return original.call(builder);
    }
}
