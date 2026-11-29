package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.Flashback;
import dev.obsidian.ObsidianClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Smoke-test hook: proves mixins into Flashback apply. Flashback targets use remap = false
 * (they are not Minecraft classes, so there is nothing to remap).
 */
@Mixin(value = Flashback.class, remap = false)
public abstract class MixinFlashback {

    @Inject(method = "onInitializeClient", at = @At("TAIL"))
    private void obsidian$afterFlashbackClientInit(CallbackInfo ci) {
        ObsidianClient.LOGGER.info("Hooked into Flashback client init");
    }
}
