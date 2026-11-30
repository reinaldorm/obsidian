package dev.obsidian.curve;

/**
 * The curve to start from when a segment that uses a Flashback preset is customized for the first time: the closest
 * preset to what Flashback currently does there, so the motion doesn't jump when editing begins.
 *
 * <p>Flashback shapes a segment with the start keyframe's right side and the end keyframe's left side
 * ({@code SidedInterpolationType} names). An eased start is a slow departure, an eased end a slow arrival.
 */
public final class StartingCurve {

    private StartingCurve() {
    }

    /**
     * @param startRightSide the segment's start keyframe's right side
     * @param endLeftSide    the segment's end keyframe's left side
     */
    public static CubicBezierEase fromSides(String startRightSide, String endLeftSide) {
        boolean slowStart = "EASE".equals(startRightSide);
        boolean slowEnd = "EASE".equals(endLeftSide);
        if (slowStart && slowEnd) {
            return EasePreset.CUBIC_IN_OUT.curve();
        }
        if (slowStart) {
            return EasePreset.CUBIC_IN.curve();
        }
        if (slowEnd) {
            return EasePreset.CUBIC_OUT.curve();
        }
        if ("SMOOTH".equals(startRightSide) || "HERMITE".equals(startRightSide)) {
            return EasePreset.SINE_IN_OUT.curve(); // splines read as a gentle in-out between two keyframes
        }
        return CubicBezierEase.LINEAR;
    }
}
