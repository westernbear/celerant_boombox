package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/** Named timeline marker; playback shows {@code message} (or the label) once when it is crossed. */
public record Marker(double time, String label, String message) {
    public Marker {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("Marker time must be finite and >= 0");
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("Marker label is required");
        }
        if (label.length() > 80) {
            throw new IllegalArgumentException("Marker label must be at most 80 characters");
        }
        if (message == null) {
            message = "";
        }
        if (message.length() > 500) {
            throw new IllegalArgumentException("Marker message must be at most 500 characters");
        }
    }

    public Marker(double time, String label) {
        this(time, label, "");
    }

    public String displayMessage() {
        return message.isBlank() ? label : message;
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("label", label);
        if (!message.isBlank()) {
            object.addProperty("message", message);
        }
        return object;
    }

    public static Marker fromJson(JsonObject object) {
        return new Marker(
                CameraKeyframe.requiredNumber(object, "time"),
                CameraKeyframe.optionalString(object, "label", "marker"),
                CameraKeyframe.optionalString(object, "message", ""));
    }
}
