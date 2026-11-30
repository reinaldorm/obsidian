package dev.obsidian.curve;

/**
 * Implemented by Flashback keyframes through a mixin: the custom timing curve for the segment that starts at the
 * keyframe (its outgoing segment), or null when the keyframe uses its normal Flashback preset.
 */
public interface EaseHolder {

    CubicBezierEase obsidian$getEase();

    void obsidian$setEase(CubicBezierEase ease);
}
