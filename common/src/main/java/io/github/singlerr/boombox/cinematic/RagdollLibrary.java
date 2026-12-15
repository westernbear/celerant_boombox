package io.github.singlerr.boombox.cinematic;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Deterministic procedural ragdoll animation. Each active {@link RagdollKeyframe} drives the
 * body from an impulse-driven stumble into a limp settling pose using damped oscillations;
 * because it is a pure function of timeline time it exports deterministically.
 */
public final class RagdollLibrary {
    private RagdollLibrary() {
    }

    public static PoseState sample(List<RagdollKeyframe> keys, double time) {
        if (keys == null || keys.isEmpty()) {
            return PoseState.EMPTY;
        }
        Map<String, double[]> sums = new TreeMap<>();
        double totalWeight = 0.0;
        for (RagdollKeyframe key : keys) {
            if (key == null) {
                continue;
            }
            float weight = key.effectiveWeight(time);
            if (weight <= 0.0F) {
                continue;
            }
            double t = Math.max(0.0, time - key.time());
            double settle = 1.0 - Math.exp(-3.0 * t);
            double impact = Math.exp(-2.4 * t);
            double phase = key.seed() * 0.6180339887;
            double wobble = Math.sin(t * 7.5 + phase) * impact;
            double wobble2 = Math.sin(t * 5.3 + phase * 1.7) * impact;
            double impulse = Math.max(-2.5, Math.min(2.5, Math.hypot(key.impulseX(), key.impulseZ())));
            double forward = key.impulseZ() < 0.0 || key.impulseZ() == 0.0 ? 1.0 : -1.0;
            double fall = settle * 0.95;
            add(sums, "hips", (float) (fall * 0.12 * forward), 0.0F,
                    (float) (wobble * 0.05 * impulse));
            add(sums, "spine", (float) (fall * 0.62 * forward + wobble2 * 0.08 * impulse), 0.0F,
                    (float) (wobble * 0.10));
            add(sums, "chest", (float) (fall * 0.30 * forward + wobble * 0.05), 0.0F,
                    (float) (wobble2 * 0.08));
            add(sums, "neck", (float) (fall * -0.18 * forward + wobble * 0.10), 0.0F,
                    (float) (wobble2 * 0.12));
            add(sums, "head", (float) (fall * -0.25 * forward + wobble2 * 0.12), 0.0F,
                    (float) (wobble * 0.18 + (key.impulseX() * 0.15)));
            add(sums, "leftUpperArm", (float) (fall * 0.55 * forward + wobble * 0.35 * impulse),
                    (float) (wobble2 * 0.18), (float) (-fall * 0.55 - wobble * 0.25 * impulse));
            add(sums, "rightUpperArm", (float) (fall * 0.42 * forward - wobble2 * 0.35 * impulse),
                    (float) (-wobble * 0.18), (float) (fall * 0.55 + wobble2 * 0.25 * impulse));
            add(sums, "leftLowerArm", (float) (-fall * 0.28 - wobble * 0.22 * impulse), 0.0F,
                    (float) (wobble2 * 0.15));
            add(sums, "rightLowerArm", (float) (-fall * 0.34 + wobble2 * 0.22 * impulse), 0.0F,
                    (float) (-wobble * 0.15));
            add(sums, "leftUpperLeg", (float) (-fall * 0.48 + wobble * 0.15 * impulse), 0.0F,
                    (float) (fall * 0.12));
            add(sums, "rightUpperLeg", (float) (-fall * 0.30 - wobble2 * 0.15 * impulse), 0.0F,
                    (float) (-fall * 0.08));
            add(sums, "leftLowerLeg", (float) (fall * 0.72 + wobble * 0.10), 0.0F, 0.0F);
            add(sums, "rightLowerLeg", (float) (fall * 0.58 - wobble2 * 0.10), 0.0F, 0.0F);
            totalWeight += weight;
        }
        if (sums.isEmpty() || totalWeight <= 0.0) {
            return PoseState.EMPTY;
        }
        double denominator = Math.max(1.0, totalWeight);
        LinkedHashMap<String, float[]> bones = new LinkedHashMap<>();
        for (Map.Entry<String, double[]> entry : sums.entrySet()) {
            double[] sum = entry.getValue();
            float x = (float) (sum[0] / denominator);
            float y = (float) (sum[1] / denominator);
            float z = (float) (sum[2] / denominator);
            if (Math.abs(x) < 1e-6F && Math.abs(y) < 1e-6F && Math.abs(z) < 1e-6F) {
                continue;
            }
            bones.put(entry.getKey(), new float[]{x, y, z});
        }
        if (bones.isEmpty()) {
            return PoseState.EMPTY;
        }
        return new PoseState(bones, (float) Math.min(1.0, totalWeight));
    }

    private static void add(Map<String, double[]> sums, String bone, float x, float y, float z) {
        double[] sum = sums.computeIfAbsent(bone, ignored -> new double[3]);
        sum[0] += x;
        sum[1] += y;
        sum[2] += z;
    }
}
