package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.editor.ui.ReplayUIDefaults;
import dev.obsidian.client.editor.ObsidianTheme;
import imgui.moulberry90.ImGuiStyle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the Obsidian editor theme on top of Flashback's default ImGui style. */
@Mixin(value = ReplayUIDefaults.class, remap = false)
public abstract class MixinReplayUIDefaults {

    @Inject(method = "applyStyle", at = @At("TAIL"))
    private static void obsidian$applyTheme(ImGuiStyle style, CallbackInfo ci) {
        ObsidianTheme.apply(style);
    }
}
