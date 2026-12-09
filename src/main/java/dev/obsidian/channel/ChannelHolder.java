package dev.obsidian.channel;

import dev.obsidian.curve.CubicBezierEase;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;

/**
 * Implemented by Flashback keyframes through a mixin: separate-channel data ({@code docs/channels-plan.md}).
 *
 * <ul>
 *   <li>Keyed channels: which channel ids have a real key at this keyframe. {@code null} means every channel (linked
 *   tracks, and keyframes Flashback creates); a track is in separate mode when any keyframe has a non-null set.</li>
 *   <li>Channel curves: a channel's own timing curve for its outgoing segment, by channel id (never null).</li>
 * </ul>
 */
public interface ChannelHolder {

    @Nullable
    Set<String> obsidian$getKeyed();

    void obsidian$setKeyed(@Nullable Set<String> keyed);

    Map<String, CubicBezierEase> obsidian$getChannelEases();

    void obsidian$setChannelEases(Map<String, CubicBezierEase> eases);
}
