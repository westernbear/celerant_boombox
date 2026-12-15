package io.github.singlerr.boombox.cinematic;

import java.util.Locale;

/** Interpolation curve applied to a segment from one camera keyframe to the next. */
public enum Easing {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    STEP;

    public double apply(double t) {
        double clamped = Math.max(0.0, Math.min(1.0, t));
        return switch (this) {
            case LINEAR -> clamped;
            case EASE_IN -> clamped * clamped;
            case EASE_OUT -> 1.0 - (1.0 - clamped) * (1.0 - clamped);
            case EASE_IN_OUT -> clamped < 0.5
                    ? 2.0 * clamped * clamped
                    : 1.0 - Math.pow(-2.0 * clamped + 2.0, 2.0) / 2.0;
            case STEP -> 0.0;
        };
    }

    public static Easing parse(String value, Easing fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        for (Easing easing : values()) {
            if (easing.name().toLowerCase(Locale.ROOT).equals(normalized)) {
                return easing;
            }
        }
        return fallback;
    }
}
