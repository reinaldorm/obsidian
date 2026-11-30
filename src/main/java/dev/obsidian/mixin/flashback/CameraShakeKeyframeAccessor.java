package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.keyframe.impl.CameraShakeKeyframe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the Graph Editor change a camera shake keyframe's values (Flashback keeps them private). */
@Mixin(value = CameraShakeKeyframe.class, remap = false)
public interface CameraShakeKeyframeAccessor {

    @Accessor("splitParams")
    boolean obsidian$isSplit();

    @Accessor("frequencyX")
    void obsidian$setFrequencyX(float value);

    @Accessor("amplitudeX")
    void obsidian$setAmplitudeX(float value);

    @Accessor("frequencyY")
    void obsidian$setFrequencyY(float value);

    @Accessor("amplitudeY")
    void obsidian$setAmplitudeY(float value);
}
