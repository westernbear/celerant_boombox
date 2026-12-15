package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/**
 * VRM morph expression key. An empty {@code name} or a {@code weight} of zero clears the
 * active expression when this key becomes the latest one on the timeline.
 */
public record ExpressionKeyframe(double time, String name, float weight) {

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
    }

    public boolean clears() {
        return name.isBlank() || weight <= 0.0F;
    }

    public ExpressionKeyframe withTime(double newTime) {
        return new ExpressionKeyframe(newTime, name, weight);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("name", name);
        object.addProperty("weight", weight);
        return object;
    }

    public static ExpressionKeyframe fromJson(JsonObject object) {
        return new ExpressionKeyframe(
                CameraKeyframe.requiredNumber(object, "time"),
                CameraKeyframe.optionalString(object, "name", ""),
                (float) CameraKeyframe.optionalNumber(object, "weight", 1.0));
    }
}
