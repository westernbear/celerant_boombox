package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/**
 * Timed procedural ragdoll (limp-body + impulse) authoring key. The body settles from an
 * impulse-driven stumble into a limp pose while Celerant's spring-bone physics keeps running
 * on secondary chains (hair, cloth, accessories).
 */
public record RagdollKeyframe(
        double time, double duration, float weight,
        float impulseX, float impulseY, float impulseZ, int seed) {

    public RagdollKeyframe {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("Ragdoll key time must be finite and >= 0");
        }
        if (!Double.isFinite(duration) || duration <= 0.0) {
            throw new IllegalArgumentException("Ragdoll duration must be finite and > 0");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Ragdoll weight must be within 0..1");
        }
        if (!Float.isFinite(impulseX) || !Float.isFinite(impulseY) || !Float.isFinite(impulseZ)) {
            throw new IllegalArgumentException("Ragdoll impulse must be finite");
        }
    }

    public RagdollKeyframe(double time, double duration, float weight) {
        this(time, duration, weight, 0.0F, 0.0F, -0.4F, 1);
    }

    public double endTime() {
        return time + duration;
    }

    public float effectiveWeight(double sampleTime) {
        if (weight <= 0.0F) {
            return 0.0F;
        }
        double elapsed = sampleTime - time;
        if (elapsed < 0.0 || elapsed > duration) {
            return 0.0F;
        }
        double fade = Math.min(1.0, Math.min(elapsed / Math.min(0.15, duration * 0.25),
                (duration - elapsed) / Math.min(0.35, duration * 0.35)));
        return (float) (weight * Math.max(0.0, Math.min(1.0, fade)));
    }

    public RagdollKeyframe withTime(double newTime) {
        return new RagdollKeyframe(newTime, duration, weight, impulseX, impulseY, impulseZ, seed);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("duration", duration);
        object.addProperty("weight", weight);
        object.addProperty("impulseX", impulseX);
        object.addProperty("impulseY", impulseY);
        object.addProperty("impulseZ", impulseZ);
        object.addProperty("seed", seed);
        return object;
    }

    public static RagdollKeyframe fromJson(JsonObject object) {
        return new RagdollKeyframe(
                CameraKeyframe.requiredNumber(object, "time"),
                CameraKeyframe.requiredNumber(object, "duration"),
                (float) CameraKeyframe.optionalNumber(object, "weight", 1.0),
                (float) CameraKeyframe.optionalNumber(object, "impulseX", 0.0),
                (float) CameraKeyframe.optionalNumber(object, "impulseY", 0.0),
                (float) CameraKeyframe.optionalNumber(object, "impulseZ", -0.4),
                (int) CameraKeyframe.optionalNumber(object, "seed", 1.0));
    }
}
