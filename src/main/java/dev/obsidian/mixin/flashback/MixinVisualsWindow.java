package dev.obsidian.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.editor.ui.windows.VisualsWindow;
import dev.obsidian.client.editor.ObsidianWidgets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Visuals panel in the reference layout: each "separator with text" becomes a section card, each checkbox a
 * pill toggle. Scoped to this window only; everything else keeps stock widgets.
 */
@Mixin(value = VisualsWindow.class, remap = false)
public abstract class MixinVisualsWindow {

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/editor/ui/ImGuiHelper;separatorWithText(Ljava/lang/String;)V"))
    private static void obsidian$sectionCard(String text, Operation<Void> original) {
        ObsidianWidgets.section(text);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
        target = "Limgui/moulberry90/ImGui;checkbox(Ljava/lang/String;Z)Z"))
    private static boolean obsidian$toggle(String label, boolean value, Operation<Boolean> original) {
        return ObsidianWidgets.toggle(label, value);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Limgui/moulberry90/ImGui;end()V"))
    private static void obsidian$closeCards(Operation<Void> original) {
        ObsidianWidgets.endSections();
        original.call();
    }
}
