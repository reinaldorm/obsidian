package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import dev.obsidian.client.channel.ChannelHistory;
import dev.obsidian.client.editor.HistoryBatch;
import dev.obsidian.client.parent.ParentSync;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * Counts undo steps recorded while a {@link HistoryBatch} is open (TAIL is only reached when a step was pushed), and
 * lets separate-channel tracks ({@link ChannelHistory}) and null parenting ({@link ParentSync}) add their fixes to each
 * step before it is applied. Null tracks are kept disabled after every change, undo and redo.
 */
@Mixin(value = EditorScene.class, remap = false)
public abstract class MixinEditorScene {

    @ModifyVariable(method = "push", at = @At("HEAD"), argsOnly = true)
    private EditorSceneHistoryEntry obsidian$updateSeparateChannels(EditorSceneHistoryEntry entry) {
        EditorScene scene = (EditorScene) (Object) this;
        return ParentSync.rewrite(scene, ChannelHistory.rewrite(scene, entry));
    }

    @Inject(method = "push", at = @At("TAIL"))
    private void obsidian$countPush(CallbackInfo ci) {
        HistoryBatch.onPush();
        ParentSync.disableNulls((EditorScene) (Object) this);
    }

    @Inject(method = {"undo", "redo"}, at = @At("TAIL"))
    private void obsidian$keepNullsDisabled(Consumer<String> descriptionConsumer, CallbackInfo ci) {
        ParentSync.disableNulls((EditorScene) (Object) this);
    }
}
