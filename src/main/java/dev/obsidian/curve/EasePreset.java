package dev.obsidian.curve;

/**
 * Ready-made timing curves for the graph editor. Values are the common cubic-bezier fits of the standard easing
 * functions (as listed on easings.net); "back" curves overshoot.
 */
public enum EasePreset {
    LINEAR("Linear", Family.BASIC, 0, 0, 1, 1),
    EASE("Ease", Family.BASIC, 0.25, 0.1, 0.25, 1),

    SINE_IN("Sine in", Family.SINE, 0.12, 0, 0.39, 0),
    SINE_OUT("Sine out", Family.SINE, 0.61, 1, 0.88, 1),
    SINE_IN_OUT("Sine in-out", Family.SINE, 0.37, 0, 0.63, 1),

    CUBIC_IN("Cubic in", Family.CUBIC, 0.32, 0, 0.67, 0),
    CUBIC_OUT("Cubic out", Family.CUBIC, 0.33, 1, 0.68, 1),
    CUBIC_IN_OUT("Cubic in-out", Family.CUBIC, 0.65, 0, 0.35, 1),

    QUINT_IN("Quint in", Family.QUINT, 0.64, 0, 0.78, 0),
    QUINT_OUT("Quint out", Family.QUINT, 0.22, 1, 0.36, 1),
    QUINT_IN_OUT("Quint in-out", Family.QUINT, 0.83, 0, 0.17, 1),

    EXPO_IN("Expo in", Family.EXPO, 0.7, 0, 0.84, 0),
    EXPO_OUT("Expo out", Family.EXPO, 0.16, 1, 0.3, 1),
    EXPO_IN_OUT("Expo in-out", Family.EXPO, 0.87, 0, 0.13, 1),

    BACK_IN("Back in", Family.BACK, 0.36, 0, 0.66, -0.56),
    BACK_OUT("Back out", Family.BACK, 0.34, 1.56, 0.64, 1),
    BACK_IN_OUT("Back in-out", Family.BACK, 0.68, -0.6, 0.32, 1.6);

    /** Preset groups, for laying out the preset buttons. */
    public enum Family {
        BASIC, SINE, CUBIC, QUINT, EXPO, BACK
    }

    private final String label;
    private final Family family;
    private final CubicBezierEase curve;

    EasePreset(String label, Family family, double x1, double y1, double x2, double y2) {
        this.label = label;
        this.family = family;
        this.curve = new CubicBezierEase(x1, y1, x2, y2);
    }

    public String label() {
        return this.label;
    }

    public Family family() {
        return this.family;
    }

    public CubicBezierEase curve() {
        return this.curve;
    }

    /** The preset with exactly these control points (within 1e-6), or null for a hand-made curve. */
    public static EasePreset match(CubicBezierEase curve) {
        for (EasePreset preset : values()) {
            CubicBezierEase c = preset.curve;
            if (Math.abs(c.x1() - curve.x1()) < 1e-6 && Math.abs(c.y1() - curve.y1()) < 1e-6
                && Math.abs(c.x2() - curve.x2()) < 1e-6 && Math.abs(c.y2() - curve.y2()) < 1e-6) {
                return preset;
            }
        }
        return null;
    }
}
