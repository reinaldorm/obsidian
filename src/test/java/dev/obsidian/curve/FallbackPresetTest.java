package dev.obsidian.curve;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FallbackPresetTest {

    @Test
    void linearLeftSideStaysLinear() {
        // Flashback's EASE_OUT = (left LINEAR, right EASE): leaving the keyframe slowly.
        assertEquals("EASE_OUT", FallbackPreset.choose("LINEAR", EasePreset.CUBIC_IN.curve()));
        assertEquals("EASE_OUT", FallbackPreset.choose("LINEAR", EasePreset.EXPO_IN_OUT.curve()));
        assertEquals("LINEAR", FallbackPreset.choose("LINEAR", EasePreset.CUBIC_OUT.curve()));
        assertEquals("LINEAR", FallbackPreset.choose("LINEAR", CubicBezierEase.LINEAR));
    }

    @Test
    void easedLeftSideStaysEased() {
        assertEquals("EASE_IN", FallbackPreset.choose("EASE", EasePreset.SINE_OUT.curve()));
        assertEquals("EASE_IN_OUT", FallbackPreset.choose("EASE", EasePreset.SINE_IN.curve()));
        assertEquals("EASE_IN_OUT", FallbackPreset.choose("EASE", EasePreset.EASE.curve()));
    }

    @Test
    void leftSidesThatCantBePreservedKeepTheirPreset() {
        assertNull(FallbackPreset.choose("SMOOTH", EasePreset.CUBIC_IN.curve()));
        assertNull(FallbackPreset.choose("HERMITE", EasePreset.BACK_OUT.curve()));
        assertNull(FallbackPreset.choose("HOLD", CubicBezierEase.LINEAR));
    }
}
