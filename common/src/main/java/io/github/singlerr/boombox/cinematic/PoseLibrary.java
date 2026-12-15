package io.github.singlerr.boombox.cinematic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Built-in humanoid pose gestures and blending for {@link PoseKeyframe}s. Euler deltas are in
 * radians and are composed in each VRM humanoid bone's parent-rest space by Celerant.
 */
public final class PoseLibrary {
    private record Pose(float weight, String preset, Map<String, float[]> boneDeltas) {
    }

    private static final Map<String, Map<String, float[]>> PRESETS;

    static {
        LinkedHashMap<String, Map<String, float[]>> presets = new LinkedHashMap<>();
        presets.put("idle", Map.of());
        presets.put("wave", pose(
                "rightUpperArm", -72, 0, 26,
                "rightLowerArm", 0, 0, 48,
                "leftUpperArm", 0, 0, -4,
                "spine", 0, 3, -3,
                "head", 0, 5, 4));
        presets.put("bow", pose(
                "spine", 36, 0, 0,
                "chest", 18, 0, 0,
                "head", 12, 0, 0,
                "leftUpperArm", 0, 0, -8,
                "rightUpperArm", 0, 0, 8));
        presets.put("cheer", pose(
                "leftUpperArm", -82, 0, -22,
                "rightUpperArm", -82, 0, 22,
                "leftLowerArm", 0, 0, -10,
                "rightLowerArm", 0, 0, 10,
                "spine", -6, 0, 0,
                "head", -8, 0, 0));
        presets.put("point", pose(
                "rightUpperArm", -84, 0, 10,
                "rightLowerArm", 0, 0, 3,
                "spine", 0, 10, 0,
                "head", 0, 12, 0));
        presets.put("think", pose(
                "rightUpperArm", -32, 0, -20,
                "rightLowerArm", -78, 0, 10,
                "spine", 6, 0, 0,
                "head", 7, 7, 3));
        presets.put("dramatic", pose(
                "leftUpperArm", -34, 0, -46,
                "rightUpperArm", -86, 0, 30,
                "spine", 14, 9, 0,
                "head", -12, -9, 3,
                "leftUpperLeg", -14, 0, 0,
                "rightUpperLeg", 12, 0, 0));
        presets.put("dance", pose(
                "leftUpperArm", -50, 0, -32,
                "rightUpperArm", -38, 0, 26,
                "leftLowerArm", -22, 0, -12,
                "rightLowerArm", -26, 0, 12,
                "spine", 4, 0, -6,
                "head", 0, 0, 8,
                "leftUpperLeg", 12, 0, 0,
                "rightUpperLeg", -12, 0, 0,
                "leftLowerLeg", 22, 0, 0,
                "rightLowerLeg", 10, 0, 0));
        PRESETS = Collections.unmodifiableMap(presets);
    }

    private PoseLibrary() {
    }

    public static List<String> presetNames() {
        return List.copyOf(PRESETS.keySet());
    }

    public static boolean hasPreset(String name) {
        return name != null && PRESETS.containsKey(name.trim().toLowerCase(Locale.ROOT));
    }

    public static Map<String, float[]> baseDeltas(PoseKeyframe key) {
        if (key.usesCustomBones()) {
            return key.bones();
        }
        return PRESETS.getOrDefault(key.preset().trim().toLowerCase(Locale.ROOT), Map.of());
    }

    /**
     * Adds a small time-varying loop for expressive presets (waving, dancing, cheering) so a
     * single timed pose key reads as motion instead of a frozen mannequin.
     */
    public static void addProceduralMotion(String preset, double timeSeconds, Map<String, float[]> target) {
        if (preset == null) {
            return;
        }
        String id = preset.trim().toLowerCase(Locale.ROOT);
        double t = Math.max(0.0, timeSeconds);
        switch (id) {
            case "wave" -> {
                add(target, "rightLowerArm", 0, 0, (float) (Math.sin(t * 7.0) * 0.32));
                add(target, "rightUpperArm", 0, 0, (float) (Math.sin(t * 3.5) * 0.10));
                add(target, "head", 0, 0, (float) (Math.sin(t * 1.6) * 0.04));
            }
            case "cheer" -> {
                add(target, "leftUpperArm", 0, 0, (float) (Math.sin(t * 5.0) * 0.08));
                add(target, "rightUpperArm", 0, 0, (float) (-Math.sin(t * 5.0) * 0.08));
                add(target, "spine", (float) (Math.sin(t * 5.0) * 0.04), 0, 0);
            }
            case "dance" -> {
                add(target, "hips", 0, (float) (Math.sin(t * 3.6) * 0.16), 0);
                add(target, "spine", 0, (float) (-Math.sin(t * 3.6) * 0.10), (float) (Math.sin(t * 1.8) * 0.06));
                add(target, "leftUpperArm", (float) (Math.sin(t * 3.6) * 0.15), 0, 0);
                add(target, "rightUpperArm", (float) (-Math.sin(t * 3.6) * 0.15), 0, 0);
                add(target, "leftUpperLeg", (float) (Math.sin(t * 3.6) * 0.12), 0, 0);
                add(target, "rightUpperLeg", (float) (-Math.sin(t * 3.6) * 0.12), 0, 0);
            }
            case "bow" -> add(target, "head", (float) (Math.sin(t * 2.0) * 0.02), 0, 0);
            default -> {
                // static preset
            }
        }
    }

    /** Evaluates weighted overlapping pose keys at {@code time}. */
    public static PoseState sample(List<PoseKeyframe> keys, double time) {
        if (keys == null || keys.isEmpty()) {
            return PoseState.EMPTY;
        }
        PatternAccumulator accumulator = new PatternAccumulator();
        double totalWeight = 0.0;
        for (PoseKeyframe key : keys) {
            if (key == null) {
                continue;
            }
            float weight = key.effectiveWeight(time);
            if (weight <= 0.0F) {
                continue;
            }
            Map<String, float[]> deltas = new LinkedHashMap<>();
            for (Map.Entry<String, float[]> entry : baseDeltas(key).entrySet()) {
                deltas.put(entry.getKey(), entry.getValue().clone());
            }
            if (!key.usesCustomBones()) {
                addProceduralMotion(key.preset(), time, deltas);
            }
            Map<String, float[]> translationDeltas = new LinkedHashMap<>();
            for (Map.Entry<String, float[]> entry : key.translations().entrySet()) {
                translationDeltas.put(entry.getKey(), entry.getValue().clone());
            }
            accumulator.add(deltas, translationDeltas, weight);
            totalWeight += weight;
        }
        return accumulator.toState(totalWeight);
    }

    private static Map<String, float[]> pose(Object... entries) {
        LinkedHashMap<String, float[]> result = new LinkedHashMap<>();
        for (int i = 0; i + 3 < entries.length; i += 4) {
            String bone = (String) entries[i];
            float x = (float) Math.toRadians(((Number) entries[i + 1]).doubleValue());
            float y = (float) Math.toRadians(((Number) entries[i + 2]).doubleValue());
            float z = (float) Math.toRadians(((Number) entries[i + 3]).doubleValue());
            result.put(bone, new float[]{x, y, z});
        }
        return Collections.unmodifiableMap(result);
    }

    private static void add(Map<String, float[]> target, String bone, float x, float y, float z) {
        float[] current = target.get(bone);
        if (current == null) {
            target.put(bone, new float[]{x, y, z});
        } else {
            current[0] += x;
            current[1] += y;
            current[2] += z;
        }
    }

    private static final class PatternAccumulator {
        private final Map<String, double[]> sums = new TreeMap<>();
        private final Map<String, double[]> translationSums = new TreeMap<>();

        void add(Map<String, float[]> deltas, Map<String, float[]> translations, float weight) {
            accumulate(sums, deltas, weight);
            accumulate(translationSums, translations, weight);
        }

        private static void accumulate(Map<String, double[]> target, Map<String, float[]> source, float weight) {
            for (Map.Entry<String, float[]> entry : source.entrySet()) {
                float[] xyz = entry.getValue();
                if (xyz == null || xyz.length < 3) {
                    continue;
                }
                double[] sum = target.computeIfAbsent(entry.getKey(), ignored -> new double[3]);
                sum[0] += xyz[0] * weight;
                sum[1] += xyz[1] * weight;
                sum[2] += xyz[2] * weight;
            }
        }

        PoseState toState(double totalWeight) {
            LinkedHashMap<String, float[]> result = average(sums, totalWeight);
            LinkedHashMap<String, float[]> translations = average(translationSums, totalWeight);
            if (result.isEmpty() && translations.isEmpty()) {
                return PoseState.EMPTY;
            }
            return new PoseState(result, translations, (float) Math.min(1.0, totalWeight));
        }

        private static LinkedHashMap<String, float[]> average(Map<String, double[]> sums, double totalWeight) {
            LinkedHashMap<String, float[]> result = new LinkedHashMap<>();
            if (totalWeight <= 0.0) {
                return result;
            }
            double denominator = Math.max(1.0, totalWeight);
            for (Map.Entry<String, double[]> entry : sums.entrySet()) {
                double[] sum = entry.getValue();
                float x = (float) (sum[0] / denominator);
                float y = (float) (sum[1] / denominator);
                float z = (float) (sum[2] / denominator);
                if (Math.abs(x) < 1e-6F && Math.abs(y) < 1e-6F && Math.abs(z) < 1e-6F) {
                    continue;
                }
                result.put(entry.getKey(), new float[]{x, y, z});
            }
            return result;
        }
    }
}
