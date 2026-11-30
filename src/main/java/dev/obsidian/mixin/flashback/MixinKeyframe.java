package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.keyframe.Keyframe;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.curve.EaseHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Stores a custom timing curve on every Flashback keyframe. Transient so Flashback's reflection-based handling never
 * sees it; Obsidian saves it explicitly (see {@code MixinKeyframeTypeAdapter}).
 */
@Mixin(value = Keyframe.class, remap = false)
public abstract class MixinKeyframe implements EaseHolder {

    @Unique
    private transient CubicBezierEase obsidian$ease;

    @Override
    public CubicBezierEase obsidian$getEase() {
        return this.obsidian$ease;
    }

    @Override
    public void obsidian$setEase(CubicBezierEase ease) {
        this.obsidian$ease = ease;
    }
}
