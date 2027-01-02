package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.state.EditorState;
import dev.obsidian.client.parent.ParentEval;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells null parenting which editor state is being played while Flashback applies keyframes: export plays a copy of
 * the editor's state, so a parented camera must find its null there, not in the open editor.
 */
@Mixin(value = EditorState.class, remap = false)
public abstract class MixinEditorStateApply {

    @Inject(method = "applyKeyframes(Lcom/moulberry/flashback/keyframe/handler/KeyframeHandler;FJ)V", at = @At("HEAD"))
    private void obsidian$beginApply(KeyframeHandler handler, float tick, long stamp, CallbackInfo ci) {
        ParentEval.beginApply((EditorState) (Object) this);
    }

    @Inject(method = "applyKeyframes(Lcom/moulberry/flashback/keyframe/handler/KeyframeHandler;FJ)V", at = @At("RETURN"))
    private void obsidian$endApply(KeyframeHandler handler, float tick, long stamp, CallbackInfo ci) {
        ParentEval.endApply();
    }
}
