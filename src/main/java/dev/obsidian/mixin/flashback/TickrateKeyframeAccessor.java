package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.keyframe.impl.TickrateKeyframe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the Graph Editor change a speed keyframe's value (Flashback keeps it private). */
@Mixin(value = TickrateKeyframe.class, remap = false)
public interface TickrateKeyframeAccessor {

    @Accessor("tickrate")
    void obsidian$setTickrate(float tickrate);
}
