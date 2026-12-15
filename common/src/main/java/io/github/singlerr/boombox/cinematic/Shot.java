package io.github.singlerr.boombox.cinematic;

import java.util.Locale;

import com.google.gson.JsonObject;

/**
 * A camera clip on the sequence timeline (Unreal camera cut / Unity Cinemachine shot clip).
 * {@code blendIn} overlaps the start of this clip with the previous shot: zero is a hard cut,
 * positive blends the camera transforms over that many seconds.
 */
public record Shot(String camera, double start, double end, double blendIn, Easing blendEasing) {
    public Shot {
        if (camera == null || camera.isBlank()) {
            throw new IllegalArgumentException("Shot camera name is required");
        }
        if (!Double.isFinite(start) || start < 0.0) {
            throw new IllegalArgumentException("Shot start must be finite and >= 0");
        }
        if (!Double.isFinite(end) || end <= start) {
            throw new IllegalArgumentException("Shot end must be greater than start");
        }
        if (!Double.isFinite(blendIn) || blendIn < 0.0) {
            throw new IllegalArgumentException("Shot blendIn must be finite and >= 0");
        }
        blendIn = Math.min(blendIn, end - start);
        if (blendEasing == null) {
            blendEasing = Easing.EASE_IN_OUT;
        }
    }

    public Shot(String camera, double start, double end, double blendIn) {
        this(camera, start, end, blendIn, Easing.EASE_IN_OUT);
    }

    public double duration() {
        return end - start;
    }

    public Shot withStart(double newStart) {
        double clamped = Math.max(0.0, newStart);
        if (clamped >= end) {
            clamped = Math.max(0.0, end - 0.01);
        }
        return new Shot(camera, clamped, end, blendIn, blendEasing);
    }

    public Shot withEnd(double newEnd) {
        double clamped = Math.max(start + 0.01, newEnd);
        return new Shot(camera, start, clamped, blendIn, blendEasing);
    }

    public Shot withBlendIn(double newBlend) {
        return new Shot(camera, start, end, newBlend, blendEasing);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("camera", camera);
        object.addProperty("start", start);
        object.addProperty("end", end);
        object.addProperty("blendIn", blendIn);
        object.addProperty("blendEasing", blendEasing.name().toLowerCase(Locale.ROOT));
        return object;
    }

    public static Shot fromJson(JsonObject object) {
        return new Shot(
                CameraKeyframe.optionalString(object, "camera", "main"),
                CameraKeyframe.requiredNumber(object, "start"),
                CameraKeyframe.requiredNumber(object, "end"),
                CameraKeyframe.optionalNumber(object, "blendIn", 0.0),
                Easing.parse(CameraKeyframe.optionalString(object, "blendEasing", "ease_in_out"),
                        Easing.EASE_IN_OUT));
    }
}
