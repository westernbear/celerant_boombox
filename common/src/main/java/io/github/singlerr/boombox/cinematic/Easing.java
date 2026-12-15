package io.github.singlerr.boombox.cinematic;

import java.util.Locale;

/** Interpolation curve applied to a segment from one keyframe to the next. */
public enum Easing {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    STEP,
    SINE_IN_OUT,
    EXPO_IN_OUT,
    BACK_OUT,
    BOUNCE_OUT,
    ELASTIC_OUT;

    private static final double BACK_C1 = 1.70158;
    private static final double BACK_C3 = BACK_C1 + 1.0;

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
            case SINE_IN_OUT -> 0.5 - 0.5 * Math.cos(Math.PI * clamped);
            case EXPO_IN_OUT -> {
                if (clamped <= 0.0) {
                    yield 0.0;
                }
                if (clamped >= 1.0) {
                    yield 1.0;
                }
                yield clamped < 0.5
                        ? Math.pow(2.0, 20.0 * clamped - 10.0) / 2.0
                        : (2.0 - Math.pow(2.0, -20.0 * clamped + 10.0)) / 2.0;
            }
            case BACK_OUT -> 1.0 + BACK_C3 * Math.pow(clamped - 1.0, 3.0)
                    + BACK_C1 * Math.pow(clamped - 1.0, 2.0);
            case BOUNCE_OUT -> bounceOut(clamped);
            case ELASTIC_OUT -> {
                if (clamped <= 0.0) {
                    yield 0.0;
                }
                if (clamped >= 1.0) {
                    yield 1.0;
                }
                double c4 = (2.0 * Math.PI) / 3.0;
                yield Math.pow(2.0, -10.0 * clamped) * Math.sin((clamped * 10.0 - 0.75) * c4) + 1.0;
            }
        };
    }

    private static double bounceOut(double t) {
        double n1 = 7.5625;
        double d1 = 2.75;
        if (t < 1.0 / d1) {
            return n1 * t * t;
        }
        if (t < 2.0 / d1) {
            double u = t - 1.5 / d1;
            return n1 * u * u + 0.75;
        }
        if (t < 2.5 / d1) {
            double u = t - 2.25 / d1;
            return n1 * u * u + 0.9375;
        }
        double u = t - 2.625 / d1;
        return n1 * u * u + 0.984375;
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
