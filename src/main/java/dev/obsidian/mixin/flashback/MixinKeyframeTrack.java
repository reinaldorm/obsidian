package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.client.curve.CurveKeyframes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies separate channels and custom timing curves where Flashback evaluates a track. Playback, export and the camera path preview all
 * go through this method, so they stay consistent. Ticks not inside a custom-curve segment fall through to Flashback.
 */
@Mixin(value = KeyframeTrack.class, remap = false)
public abstract class MixinKeyframeTrack {

    @Inject(method = "createKeyframeChange", at = @At("HEAD"), cancellable = true)
    private void obsidian$applyCustomCurve(float tick, RealTimeMapping realTimeMapping, CallbackInfoReturnable<KeyframeChange> cir) {
        KeyframeTrack track = (KeyframeTrack) (Object) this;
        CurveKeyframes.Result separate = ChannelKeyframes.evaluate(track, tick, realTimeMapping);
        if (separate.handled()) {
            cir.setReturnValue(separate.change());
            return;
        }
        CurveKeyframes.Result result = CurveKeyframes.evaluate((KeyframeTrack) (Object) this, tick, realTimeMapping);
        if (result.handled()) {
            cir.setReturnValue(result.change());
        }
    }
}
