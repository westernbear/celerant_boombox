package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/** Procedural camera shake layer (Unreal-style camera shake, deterministic for export). */
public record ShakeSettings(ShakeMode mode, float positionAmplitude, float rotationDegrees, float frequency, int seed) {
    public static final ShakeSettings NONE = new ShakeSettings(ShakeMode.NONE, 0.0F, 0.0F, 1.0F, 0);

    public ShakeSettings {
        if (mode == null) {
            mode = ShakeMode.NONE;
        }
        if (!Float.isFinite(positionAmplitude) || positionAmplitude < 0.0F || positionAmplitude > 10.0F) {
            throw new IllegalArgumentException("Shake position amplitude must be within 0..10 blocks");
        }
        if (!Float.isFinite(rotationDegrees) || rotationDegrees < 0.0F || rotationDegrees > 90.0F) {
            throw new IllegalArgumentException("Shake rotation amplitude must be within 0..90 degrees");
        }
        if (!Float.isFinite(frequency) || frequency < 0.05F || frequency > 20.0F) {
            throw new IllegalArgumentException("Shake frequency must be within 0.05..20 Hz");
        }
        if (mode == ShakeMode.NONE) {
            positionAmplitude = 0.0F;
            rotationDegrees = 0.0F;
        }
    }

    public static ShakeSettings handheld(float positionAmplitude, float rotationDegrees, float frequency, int seed) {
        return new ShakeSettings(ShakeMode.HANDHELD, positionAmplitude, rotationDegrees, frequency, seed);
    }

    public static ShakeSettings impact(float positionAmplitude, float rotationDegrees, float frequency, int seed) {
        return new ShakeSettings(ShakeMode.IMPACT, positionAmplitude, rotationDegrees, frequency, seed);
    }

    public boolean enabled() {
        return mode != ShakeMode.NONE && (positionAmplitude > 0.0F || rotationDegrees > 0.0F);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("mode", mode.name().toLowerCase(java.util.Locale.ROOT));
        object.addProperty("positionAmplitude", positionAmplitude);
        object.addProperty("rotationDegrees", rotationDegrees);
        object.addProperty("frequency", frequency);
        object.addProperty("seed", seed);
        return object;
    }

    public static ShakeSettings fromJson(JsonObject object) {
        if (object == null) {
            return NONE;
        }
        ShakeMode mode = ShakeMode.parse(CameraKeyframe.optionalString(object, "mode", "none"));
        return new ShakeSettings(mode,
                (float) CameraKeyframe.optionalNumber(object, "positionAmplitude", 0.0),
                (float) CameraKeyframe.optionalNumber(object, "rotationDegrees", 0.0),
                (float) CameraKeyframe.optionalNumber(object, "frequency", 1.0),
                (int) CameraKeyframe.optionalNumber(object, "seed", 0.0));
    }

    public enum ShakeMode {
        NONE,
        HANDHELD,
        IMPACT;

        public static ShakeMode parse(String value) {
            if (value == null) {
                return NONE;
            }
            String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
            for (ShakeMode mode : values()) {
                if (mode.name().equals(normalized)) {
                    return mode;
                }
            }
            return NONE;
        }
    }
}
