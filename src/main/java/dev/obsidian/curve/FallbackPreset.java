package dev.obsidian.curve;

/**
 * Picks the Flashback interpolation preset a keyframe should carry alongside a custom curve, so the replay still
 * looks close when opened without Obsidian.
 *
 * <p>A Flashback preset has two sides: the left side shapes the segment arriving at the keyframe, the right side
 * the segment leaving it. A custom curve replaces the leaving segment, but Flashback shapes that segment's start
 * with this keyframe's right side and its end with the <em>next</em> keyframe's left side. Only this keyframe's
 * right side may follow the curve (eased when the curve starts slower than linear), and only when the left side can
 * stay exactly as it was: Flashback evaluates the arriving segment with it even when Obsidian is installed, so
 * changing it would visibly change the previous segment. Smooth, Hermite and Hold left sides can't be paired with a
 * linear/eased right side, so those keyframes keep their preset unchanged.
 *
 * <p>Names match Flashback's {@code InterpolationType} / {@code SidedInterpolationType} constants.
 */
public final class FallbackPreset {

    private FallbackPreset() {
    }

    /**
     * @param currentLeftSide the keyframe's current left side ({@code SMOOTH, LINEAR, EASE, HOLD, HERMITE})
     * @param curve           the custom curve for the keyframe's outgoing segment
     * @return the {@code InterpolationType} name to store ({@code LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT}), or null
     *         to keep the keyframe's current preset
     */
    public static String choose(String currentLeftSide, CubicBezierEase curve) {
        CubicBezierEase.Shape shape = curve.shape();
        boolean rightEased = shape == CubicBezierEase.Shape.EASE_IN || shape == CubicBezierEase.Shape.EASE_IN_OUT;
        if ("EASE".equals(currentLeftSide)) {
            return rightEased ? "EASE_IN_OUT" : "EASE_IN";
        }
        if ("LINEAR".equals(currentLeftSide)) {
            return rightEased ? "EASE_OUT" : "LINEAR";
        }
        return null;
    }
}
