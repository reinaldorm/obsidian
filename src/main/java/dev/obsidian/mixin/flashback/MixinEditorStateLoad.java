package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.state.EditorState;
import dev.obsidian.client.channel.ChannelHistory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

/** After a project's editor state loads, keys separate-channel values that were edited without Obsidian. */
@Mixin(value = EditorState.class, remap = false)
public abstract class MixinEditorStateLoad {

    @Inject(method = "load", at = @At("RETURN"))
    private static void obsidian$normalizeChannels(Path path, CallbackInfoReturnable<EditorState> cir) {
        ChannelHistory.normalizeOnLoad(cir.getReturnValue());
    }
}
