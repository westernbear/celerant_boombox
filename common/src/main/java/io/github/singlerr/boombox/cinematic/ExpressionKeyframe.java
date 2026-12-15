package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/**
 * VRM morph expression key.
 *
 * <p>Legacy keys ({@code duration == 0}) hold until the next legacy key and behave as a single
 * latest-key-wins baseline. Timed keys ({@code duration > 0}) are active over
 * {@code [time, time + duration]} with optional fade-in/fade-out envelopes, so expressions such as
 * emotion, blink and lip-sync can overlap on the timeline. An empty {@code name} or a weight of
 * zero on a legacy key clears the baseline expression.</p>
 */
public record ExpressionKeyframe(
        double time, String name, float weight, double duration, double fadeIn, double fadeOut) {

    public ExpressionKeyframe(double time, String name, float weight) {
        this(time, name, weight, 0.0, 0.0, 0.0);
    }

    public ExpressionKeyframe {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("Expression key time must be finite and >= 0");
        }
        if (name == null) {
            name = "";
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Expression weight must be within 0..1");
        }
        if (!Double.isFinite(duration) || duration < 0.0) {
            throw new IllegalArgumentException("Expression duration must be finite and >= 0");
        }
        if (!Double.isFinite(fadeIn) || fadeIn < 0.0) {
            throw new IllegalArgumentException("Expression fadeIn must be finite and >= 0");
        }
        if (!Double.isFinite(fadeOut) || fadeOut < 0.0) {
            throw new IllegalArgumentException("Expression fadeOut must be finite and >= 0");
        }
    }

    public boolean clears() {
        return name.isBlank() || weight <= 0.0F;
    }

    public boolean timed() {
        return duration > 0.0;
    }

    public double endTime() {
        return timed() ? time + duration : time;
    }

    /** Effective weight of a timed key at {@code sampleTime}; legacy keys use their fixed weight. */
    public float effectiveWeight(double sampleTime) {
        if (clears()) {
            return 0.0F;
        }
        if (!timed()) {
            return weight;
        }
        double elapsed = sampleTime - time;
        if (elapsed < 0.0 || elapsed > duration) {
            return 0.0F;
        }
        double factor = 1.0;
        if (fadeIn > 0.0) {
            factor = Math.min(factor, elapsed / fadeIn);
        }
        if (fadeOut > 0.0) {
            factor = Math.min(factor, (duration - elapsed) / fadeOut);
        }
        factor = Math.max(0.0, Math.min(1.0, factor));
        return (float) (weight * factor);
    }

    public ExpressionKeyframe withTime(double newTime) {
        return new ExpressionKeyframe(newTime, name, weight, duration, fadeIn, fadeOut);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("name", name);
        object.addProperty("weight", weight);
        if (duration > 0.0) {
            object.addProperty("duration", duration);
        }
        if (fadeIn > 0.0) {
            object.addProperty("fadeIn", fadeIn);
        }
        if (fadeOut > 0.0) {
            object.addProperty("fadeOut", fadeOut);
        }
        return object;
    }

    public static ExpressionKeyframe fromJson(JsonObject object) {
        return new ExpressionKeyframe(
                CameraKeyframe.requiredNumber(object, "time"),
                CameraKeyframe.optionalString(object, "name", ""),
                (float) CameraKeyframe.optionalNumber(object, "weight", 1.0),
                CameraKeyframe.optionalNumber(object, "duration", 0.0),
                CameraKeyframe.optionalNumber(object, "fadeIn", 0.0),
                CameraKeyframe.optionalNumber(object, "fadeOut", 0.0));
    }
}
