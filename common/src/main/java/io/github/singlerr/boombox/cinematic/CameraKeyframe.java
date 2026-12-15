package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

public record CameraKeyframe(
        double time, double x, double y, double z,
        float yaw, float pitch, float roll, float fov, Easing easing) {

    public CameraKeyframe {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("Keyframe time must be finite and >= 0");
        }
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Keyframe position must be finite");
        }
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch) || !Float.isFinite(roll) || !Float.isFinite(fov)) {
            throw new IllegalArgumentException("Keyframe angles and fov must be finite");
        }
        if (fov < 1.0F || fov > 179.0F) {
            throw new IllegalArgumentException("Keyframe fov must be within 1..179");
        }
        if (easing == null) {
            easing = Easing.LINEAR;
        }
    }

    public Vec3 position() {
        return new Vec3(x, y, z);
    }

    public CameraKeyframe withTime(double newTime) {
        return new CameraKeyframe(newTime, x, y, z, yaw, pitch, roll, fov, easing);
    }

    public CameraKeyframe withEasing(Easing newEasing) {
        return new CameraKeyframe(time, x, y, z, yaw, pitch, roll, fov, newEasing);
    }

    public CameraSample sample() {
        return new CameraSample(x, y, z, yaw, pitch, roll, fov);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("x", x);
        object.addProperty("y", y);
        object.addProperty("z", z);
        object.addProperty("yaw", yaw);
        object.addProperty("pitch", pitch);
        object.addProperty("roll", roll);
        object.addProperty("fov", fov);
        object.addProperty("easing", easing.name().toLowerCase(java.util.Locale.ROOT));
        return object;
    }

    public static CameraKeyframe fromJson(JsonObject object) {
        return new CameraKeyframe(
                requiredNumber(object, "time"),
                requiredNumber(object, "x"),
                requiredNumber(object, "y"),
                requiredNumber(object, "z"),
                (float) requiredNumber(object, "yaw"),
                (float) requiredNumber(object, "pitch"),
                (float) optionalNumber(object, "roll", 0.0),
                (float) optionalNumber(object, "fov", 70.0),
                Easing.parse(optionalString(object, "easing", "linear"), Easing.LINEAR));
    }

    static double requiredNumber(JsonObject object, String key) {
        if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
            throw new IllegalArgumentException("Missing numeric field: " + key);
        }
        try {
            return object.get(key).getAsDouble();
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid numeric field: " + key, exception);
        }
    }

    static double optionalNumber(JsonObject object, String key, double fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        return requiredNumber(object, key);
    }

    static String optionalString(JsonObject object, String key, String fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return object.get(key).getAsString();
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid string field: " + key, exception);
        }
    }

    static String requiredString(JsonObject object, String key) {
        String value = optionalString(object, key, null);
        if (value == null) {
            throw new IllegalArgumentException("Missing string field: " + key);
        }
        return value;
    }

    static boolean optionalBoolean(JsonObject object, String key, boolean fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return object.get(key).getAsBoolean();
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid boolean field: " + key, exception);
        }
    }
}
