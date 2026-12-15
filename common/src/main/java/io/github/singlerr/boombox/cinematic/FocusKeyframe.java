package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/**
 * Depth-of-field focus key. {@code distance} is the focus distance from the camera in blocks,
 * {@code range} is the in-focus half-width in blocks, and {@code blur} is the maximum lens blur
 * radius in pixels at 1080p.
 */
public record FocusKeyframe(double time, double distance, double range, float blur, Easing easing) {
    public FocusKeyframe {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("Focus key time must be finite and >= 0");
        }
        if (!Double.isFinite(distance) || distance <= 0.0 || distance > 1024.0) {
            throw new IllegalArgumentException("Focus distance must be within 0.01..1024 blocks");
        }
        if (!Double.isFinite(range) || range <= 0.0 || range > 1024.0) {
            throw new IllegalArgumentException("Focus range must be within 0.01..1024 blocks");
        }
        if (!Float.isFinite(blur) || blur < 0.0F || blur > 16.0F) {
            throw new IllegalArgumentException("Focus blur must be within 0..16 pixels");
        }
        if (easing == null) {
            easing = Easing.LINEAR;
        }
    }

    public FocusKeyframe(double time, double distance, double range, float blur) {
        this(time, distance, range, blur, Easing.LINEAR);
    }

    public FocusKeyframe withTime(double newTime) {
        return new FocusKeyframe(newTime, distance, range, blur, easing);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("distance", distance);
        object.addProperty("range", range);
        object.addProperty("blur", blur);
        object.addProperty("easing", easing.name().toLowerCase(java.util.Locale.ROOT));
        return object;
    }

    public static FocusKeyframe fromJson(JsonObject object) {
        return new FocusKeyframe(
                CameraKeyframe.requiredNumber(object, "time"),
                CameraKeyframe.requiredNumber(object, "distance"),
                CameraKeyframe.optionalNumber(object, "range", 4.0),
                (float) CameraKeyframe.optionalNumber(object, "blur", 1.5),
                Easing.parse(CameraKeyframe.optionalString(object, "easing", "linear"), Easing.LINEAR));
    }
}
