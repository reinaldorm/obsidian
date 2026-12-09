package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.keyframe.Keyframe;
import dev.obsidian.channel.ChannelHolder;
import dev.obsidian.curve.CubicBezierEase;
import dev.obsidian.curve.EaseHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.Map;
import java.util.Set;

/**
 * Stores a custom timing curve and separate-channel data (keyed channels, per-channel curves) on every Flashback
 * keyframe. Transient so Flashback's reflection-based handling never
 * sees it; Obsidian saves it explicitly (see {@code MixinKeyframeTypeAdapter}).
 */
@Mixin(value = Keyframe.class, remap = false)
public abstract class MixinKeyframe implements EaseHolder, ChannelHolder {

    @Unique
    private transient CubicBezierEase obsidian$ease;

    @Unique
    private transient Set<String> obsidian$keyed;

    @Unique
    private transient Map<String, CubicBezierEase> obsidian$channelEases = Map.of();

    @Override
    public Set<String> obsidian$getKeyed() {
        return this.obsidian$keyed;
    }

    @Override
    public void obsidian$setKeyed(Set<String> keyed) {
        this.obsidian$keyed = keyed;
    }

    @Override
    public Map<String, CubicBezierEase> obsidian$getChannelEases() {
        return this.obsidian$channelEases == null ? Map.of() : this.obsidian$channelEases;
    }

    @Override
    public void obsidian$setChannelEases(Map<String, CubicBezierEase> eases) {
        this.obsidian$channelEases = eases == null ? Map.of() : eases;
    }

    @Override
    public CubicBezierEase obsidian$getEase() {
        return this.obsidian$ease;
    }

    @Override
    public void obsidian$setEase(CubicBezierEase ease) {
        this.obsidian$ease = ease;
    }
}
