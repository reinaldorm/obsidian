package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import dev.obsidian.client.channel.ChannelHistory;
import dev.obsidian.client.editor.HistoryBatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Counts undo steps recorded while a {@link HistoryBatch} is open (TAIL is only reached when a step was pushed), and
 * lets separate-channel tracks add their fixes to each step before it is applied ({@link ChannelHistory}).
 */
@Mixin(value = EditorScene.class, remap = false)
public abstract class MixinEditorScene {

    @ModifyVariable(method = "push", at = @At("HEAD"), argsOnly = true)
    private EditorSceneHistoryEntry obsidian$updateSeparateChannels(EditorSceneHistoryEntry entry) {
        return ChannelHistory.rewrite((EditorScene) (Object) this, entry);
    }

    @Inject(method = "push", at = @At("TAIL"))
    private void obsidian$countPush(CallbackInfo ci) {
        HistoryBatch.onPush();
    }
}
