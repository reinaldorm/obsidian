package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.impl.AudioKeyframe;
import com.moulberry.flashback.keyframe.impl.BlockOverrideKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraOrbitKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraShakeKeyframe;
import com.moulberry.flashback.keyframe.impl.FOVKeyframe;
import com.moulberry.flashback.keyframe.impl.FreezeKeyframe;
import com.moulberry.flashback.keyframe.impl.TickrateKeyframe;
import com.moulberry.flashback.keyframe.impl.TimeOfDayKeyframe;
import com.moulberry.flashback.keyframe.impl.TimelapseKeyframe;
import com.moulberry.flashback.keyframe.impl.TrackEntityKeyframe;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.client.parent.ParentKeyframes;
import dev.obsidian.curve.EaseHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every Flashback keyframe type builds its own {@code copy()} (used by undo, dragging, copy/paste); carry the custom
 * curve, separate-channel and parenting data over in all of them so it is never silently dropped.
 */
@Mixin(value = {
    AudioKeyframe.class, BlockOverrideKeyframe.class, CameraKeyframe.class, CameraOrbitKeyframe.class,
    CameraShakeKeyframe.class, FOVKeyframe.class, FreezeKeyframe.class, TickrateKeyframe.class,
    TimeOfDayKeyframe.class, TimelapseKeyframe.class, TrackEntityKeyframe.class
}, remap = false)
public abstract class MixinKeyframeCopy {

    @Inject(method = "copy", at = @At("RETURN"))
    private void obsidian$copyEase(CallbackInfoReturnable<Keyframe> cir) {
        Keyframe copy = cir.getReturnValue();
        if (copy != null && copy != (Object) this) {
            ((EaseHolder) copy).obsidian$setEase(((EaseHolder) this).obsidian$getEase());
            ChannelKeyframes.copy((Keyframe) (Object) this, copy);
            ParentKeyframes.copy((Keyframe) (Object) this, copy);
        }
    }
}
