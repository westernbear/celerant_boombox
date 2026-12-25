package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/** How fast the world runs from {@code time} on: 1 is normal, 0.2 slow motion, 0 stands still. Keys blend linearly. */
public record SpeedKeyframe(double time, double speed) {
    public static final double MAX_SPEED = 4.0;

    public SpeedKeyframe {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("Speed key time must be finite and >= 0");
        }
        if (!Double.isFinite(speed) || speed < 0.0 || speed > MAX_SPEED) {
            throw new IllegalArgumentException("World speed must be within 0.." + MAX_SPEED);
        }
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("speed", speed);
        return object;
    }

    public static SpeedKeyframe fromJson(JsonObject object) {
        return new SpeedKeyframe(CameraKeyframe.requiredNumber(object, "time"),
                CameraKeyframe.requiredNumber(object, "speed"));
    }
}
