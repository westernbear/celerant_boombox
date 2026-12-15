package io.github.singlerr.boombox.cinematic;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Timed body-pose key. {@code preset} selects a built-in {@link PoseLibrary} gesture and
 * {@code bones} may supply custom humanoid Euler deltas in radians (humanoid bone name to
 * {@code [x, y, z]}). {@code translations} supply optional per-bone local translation deltas
 * in model units (for example VMD center/root motion). Overlapping pose keys are blended by
 * weight, like timed expression keys.
 */
public record PoseKeyframe(
        double time, String preset, float weight, double duration, double fadeIn, double fadeOut,
        Map<String, float[]> bones, Map<String, float[]> translations) {

    public PoseKeyframe(double time, String preset, float weight, double duration, double fadeIn,
            double fadeOut, Map<String, float[]> bones) {
        this(time, preset, weight, duration, fadeIn, fadeOut, bones, Map.of());
    }

    public PoseKeyframe {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("Pose key time must be finite and >= 0");
        }
        if (preset == null || preset.isBlank()) {
            preset = "idle";
        }
        if (preset.length() > 64) {
            throw new IllegalArgumentException("Pose preset name must be at most 64 characters");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Pose weight must be within 0..1");
        }
        if (!Double.isFinite(duration) || duration <= 0.0) {
            throw new IllegalArgumentException("Pose duration must be finite and > 0");
        }
        if (!Double.isFinite(fadeIn) || fadeIn < 0.0 || !Double.isFinite(fadeOut) || fadeOut < 0.0) {
            throw new IllegalArgumentException("Pose fades must be finite and >= 0");
        }
        bones = copyVectors(bones, "Pose bone rotation must be finite: ");
        translations = copyVectors(translations, "Pose bone translation must be finite: ");
    }

    private static Map<String, float[]> copyVectors(Map<String, float[]> source, String errorPrefix) {
        LinkedHashMap<String, float[]> copy = new LinkedHashMap<>();
        if (source != null) {
            for (Map.Entry<String, float[]> entry : source.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null
                        || entry.getValue().length < 3) {
                    continue;
                }
                float[] xyz = entry.getValue();
                if (!Float.isFinite(xyz[0]) || !Float.isFinite(xyz[1]) || !Float.isFinite(xyz[2])) {
                    throw new IllegalArgumentException(errorPrefix + entry.getKey());
                }
                copy.put(entry.getKey(), new float[]{xyz[0], xyz[1], xyz[2]});
            }
        }
        return Collections.unmodifiableMap(copy);
    }

    public static PoseKeyframe ofPreset(double time, String preset, float weight, double duration,
            double fadeIn, double fadeOut) {
        return new PoseKeyframe(time, preset, weight, duration, fadeIn, fadeOut, Map.of(), Map.of());
    }

    public double endTime() {
        return time + duration;
    }

    public boolean usesCustomBones() {
        return !bones.isEmpty();
    }

    public boolean usesCustomTranslations() {
        return !translations.isEmpty();
    }

    public float effectiveWeight(double sampleTime) {
        if (weight <= 0.0F) {
            return 0.0F;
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
        return (float) (weight * Math.max(0.0, Math.min(1.0, factor)));
    }

    public PoseKeyframe withTime(double newTime) {
        return new PoseKeyframe(newTime, preset, weight, duration, fadeIn, fadeOut, bones, translations);
    }

    @Override
    public Map<String, float[]> bones() {
        return cloneMap(bones);
    }

    @Override
    public Map<String, float[]> translations() {
        return cloneMap(translations);
    }

    private static Map<String, float[]> cloneMap(Map<String, float[]> source) {
        LinkedHashMap<String, float[]> copy = new LinkedHashMap<>();
        for (Map.Entry<String, float[]> entry : source.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().clone());
        }
        return Collections.unmodifiableMap(copy);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("preset", preset);
        object.addProperty("weight", weight);
        object.addProperty("duration", duration);
        if (fadeIn > 0.0) {
            object.addProperty("fadeIn", fadeIn);
        }
        if (fadeOut > 0.0) {
            object.addProperty("fadeOut", fadeOut);
        }
        if (!bones.isEmpty()) {
            object.add("bones", vectorsToJson(bones));
        }
        if (!translations.isEmpty()) {
            object.add("translations", vectorsToJson(translations));
        }
        return object;
    }

    private static JsonObject vectorsToJson(Map<String, float[]> vectors) {
        JsonObject output = new JsonObject();
        for (Map.Entry<String, float[]> entry : vectors.entrySet()) {
            JsonArray xyz = new JsonArray();
            xyz.add(entry.getValue()[0]);
            xyz.add(entry.getValue()[1]);
            xyz.add(entry.getValue()[2]);
            output.add(entry.getKey(), xyz);
        }
        return output;
    }

    public static PoseKeyframe fromJson(JsonObject object) {
        Map<String, float[]> bones = vectorsFromJson(object, "bones");
        Map<String, float[]> translations = vectorsFromJson(object, "translations");
        return new PoseKeyframe(
                CameraKeyframe.requiredNumber(object, "time"),
                CameraKeyframe.optionalString(object, "preset", "idle"),
                (float) CameraKeyframe.optionalNumber(object, "weight", 1.0),
                CameraKeyframe.optionalNumber(object, "duration", 1.0),
                CameraKeyframe.optionalNumber(object, "fadeIn", 0.0),
                CameraKeyframe.optionalNumber(object, "fadeOut", 0.0),
                bones, translations);
    }

    private static Map<String, float[]> vectorsFromJson(JsonObject object, String field) {
        Map<String, float[]> vectors = new LinkedHashMap<>();
        if (object.has(field) && object.get(field).isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject(field).entrySet()) {
                if (!entry.getValue().isJsonArray()) {
                    throw new IllegalArgumentException("Pose " + field + " entry must be [x, y, z]: "
                            + entry.getKey());
                }
                JsonArray array = entry.getValue().getAsJsonArray();
                if (array.size() < 3) {
                    throw new IllegalArgumentException("Pose " + field + " entry must be [x, y, z]: "
                            + entry.getKey());
                }
                vectors.put(entry.getKey(), new float[]{
                        array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()});
            }
        }
        return vectors;
    }
}
