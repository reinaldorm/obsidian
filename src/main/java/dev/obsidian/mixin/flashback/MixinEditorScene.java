package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.state.EditorScene;
import dev.obsidian.client.editor.HistoryBatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts undo steps recorded while a {@link HistoryBatch} is open (TAIL is only reached when a step was pushed). */
@Mixin(value = EditorScene.class, remap = false)
public abstract class MixinEditorScene {

    @Inject(method = "push", at = @At("TAIL"))
    private void obsidian$countPush(CallbackInfo ci) {
        HistoryBatch.onPush();
    }
}
