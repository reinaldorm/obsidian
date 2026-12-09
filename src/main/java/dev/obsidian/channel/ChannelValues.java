package dev.obsidian.channel;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Keeps a separate track's filled-in values right ({@code docs/channels-plan.md}): unkeyed channels on a keyframe store
 * the value their own curve passes through there, so the track still plays in stock Flashback.
 */
public final class ChannelValues {

    /** Relative tolerance for "the same value" (stored floats vs. evaluated doubles). */
    public static final double TOLERANCE = 1e-4;

    private ChannelValues() {
    }

    /** A separate track as the rebake sees it; channel values are in display units ({@code ValueChannels}). */
    public interface TrackModel {
        int[] ticks();

        /** Keyed channels of the keyframe at {@code ticks()[index]}; null = all. */
        Set<String> keyed(int index);

        /** The value stored on the keyframe. */
        double stored(int index, String channel);

        /** The channel's value at {@code tick} from its keyed keyframes only (NaN if it has none). */
        double evaluate(String channel, int tick);
    }

    /** One filled-in value to rewrite. */
    public record Fix(int index, String channel, double value) {
    }

    public static boolean differs(double a, double b) {
        if (Double.isNaN(a) || Double.isNaN(b)) {
            return false;
        }
        return Math.abs(a - b) > TOLERANCE * Math.max(1, Math.max(Math.abs(a), Math.abs(b)));
    }

    /** Filled-in values that don't match their channel's curve. */
    public static List<Fix> rebake(TrackModel track, List<String> channels) {
        List<Fix> fixes = new ArrayList<>();
        int[] ticks = track.ticks();
        for (int i = 0; i < ticks.length; i++) {
            Set<String> keyed = track.keyed(i);
            if (keyed == null) {
                continue;
            }
            for (String channel : channels) {
                if (keyed.contains(channel)) {
                    continue;
                }
                double value = track.evaluate(channel, ticks[i]);
                if (Double.isFinite(value) && differs(track.stored(i, channel), value)) {
                    fixes.add(new Fix(i, channel, value));
                }
            }
        }
        return fixes;
    }

    /**
     * Channels to key after someone else edited a keyframe in place: an unkeyed channel whose stored value changed
     * was set on purpose (e.g. in Flashback's keyframe popup), so it becomes keyed instead of being overwritten.
     */
    public static List<String> editedUnkeyed(Set<String> keyed, List<String> channels, double[] before, double[] after) {
        List<String> edited = new ArrayList<>();
        for (int c = 0; c < channels.size(); c++) {
            if (!keyed.contains(channels.get(c)) && differs(before[c], after[c])) {
                edited.add(channels.get(c));
            }
        }
        return edited;
    }
}
