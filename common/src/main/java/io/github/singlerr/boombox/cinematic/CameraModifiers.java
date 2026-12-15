package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/**
 * Cinemachine-style procedural modifiers applied after a camera track's keyed pose:
 * follow (offset from a target), look-at (aim at a target + offset), stateful damping and
 * camera shake. Targets default to the acting player but can be entity UUIDs, nearest
 * entities or entity types.
 */
public final class CameraModifiers {
    private boolean follow;
    private double followX;
    private double followY;
    private double followZ;
    private float followWeight = 1.0F;
    private String followTarget = "player";
    private double followDamping = 0.0;

    private boolean lookAt;
    private boolean lookAtAnchored = true;
    private double lookAtX;
    private double lookAtY = 1.6;
    private double lookAtZ;
    private float lookAtWeight = 1.0F;
    private String lookAtTarget = "player";
    private double lookAtDamping = 0.0;

    private ShakeSettings shake = ShakeSettings.NONE;

    public boolean follow() {
        return follow;
    }

    public double followX() {
        return followX;
    }

    public double followY() {
        return followY;
    }

    public double followZ() {
        return followZ;
    }

    public float followWeight() {
        return followWeight;
    }

    public String followTarget() {
        return followTarget;
    }

    public double followDamping() {
        return followDamping;
    }

    public void setFollow(boolean enabled, double x, double y, double z, float weight) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Follow offset must be finite");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Follow weight must be within 0..1");
        }
        this.follow = enabled;
        this.followX = x;
        this.followY = y;
        this.followZ = z;
        this.followWeight = weight;
    }

    public void setFollowTarget(String target) {
        this.followTarget = normalizeTarget(target);
    }

    public void setFollowDamping(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0.0 || seconds > 5.0) {
            throw new IllegalArgumentException("Follow damping must be within 0..5 seconds");
        }
        this.followDamping = seconds;
    }

    public boolean lookAt() {
        return lookAt;
    }

    public boolean lookAtAnchored() {
        return lookAtAnchored;
    }

    public double lookAtX() {
        return lookAtX;
    }

    public double lookAtY() {
        return lookAtY;
    }

    public double lookAtZ() {
        return lookAtZ;
    }

    public float lookAtWeight() {
        return lookAtWeight;
    }

    public String lookAtTarget() {
        return lookAtTarget;
    }

    public double lookAtDamping() {
        return lookAtDamping;
    }

    public void setLookAt(boolean enabled, double x, double y, double z, float weight) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Look-at offset must be finite");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Look-at weight must be within 0..1");
        }
        this.lookAt = enabled;
        this.lookAtAnchored = true;
        this.lookAtX = x;
        this.lookAtY = y;
        this.lookAtZ = z;
        this.lookAtWeight = weight;
    }

    /** Aim at an absolute world-space waypoint instead of the acting player anchor. */
    public void setLookAtWorld(boolean enabled, double x, double y, double z, float weight) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Look-at target must be finite");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Look-at weight must be within 0..1");
        }
        this.lookAt = enabled;
        this.lookAtAnchored = false;
        this.lookAtX = x;
        this.lookAtY = y;
        this.lookAtZ = z;
        this.lookAtWeight = weight;
    }

    public void setLookAtTarget(String target) {
        this.lookAtTarget = normalizeTarget(target);
    }

    public void setLookAtDamping(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0.0 || seconds > 5.0) {
            throw new IllegalArgumentException("Look-at damping must be within 0..5 seconds");
        }
        this.lookAtDamping = seconds;
    }

    private static String normalizeTarget(String target) {
        if (target == null || target.isBlank()) {
            return "player";
        }
        String trimmed = target.trim();
        if (trimmed.length() > 96) {
            throw new IllegalArgumentException("Target specification is too long");
        }
        return trimmed;
    }

    public ShakeSettings shake() {
        return shake;
    }

    public void setShake(ShakeSettings shake) {
        this.shake = shake == null ? ShakeSettings.NONE : shake;
    }

    public void clear() {
        follow = false;
        followTarget = "player";
        followDamping = 0.0;
        lookAt = false;
        lookAtTarget = "player";
        lookAtDamping = 0.0;
        shake = ShakeSettings.NONE;
    }

    public boolean isDefault() {
        return !follow && !lookAt && !shake.enabled()
                && "player".equals(followTarget) && "player".equals(lookAtTarget)
                && followDamping <= 0.0 && lookAtDamping <= 0.0;
    }

    public CameraModifiers copy() {
        CameraModifiers copy = new CameraModifiers();
        copy.follow = follow;
        copy.followX = followX;
        copy.followY = followY;
        copy.followZ = followZ;
        copy.followWeight = followWeight;
        copy.followTarget = followTarget;
        copy.followDamping = followDamping;
        copy.lookAt = lookAt;
        copy.lookAtAnchored = lookAtAnchored;
        copy.lookAtX = lookAtX;
        copy.lookAtY = lookAtY;
        copy.lookAtZ = lookAtZ;
        copy.lookAtWeight = lookAtWeight;
        copy.lookAtTarget = lookAtTarget;
        copy.lookAtDamping = lookAtDamping;
        copy.shake = shake;
        return copy;
    }

    /** Copies every modifier field from {@code other}. */
    public void copyFrom(CameraModifiers other) {
        if (other == null) {
            return;
        }
        follow = other.follow;
        followX = other.followX;
        followY = other.followY;
        followZ = other.followZ;
        followWeight = other.followWeight;
        followTarget = other.followTarget;
        followDamping = other.followDamping;
        lookAt = other.lookAt;
        lookAtAnchored = other.lookAtAnchored;
        lookAtX = other.lookAtX;
        lookAtY = other.lookAtY;
        lookAtZ = other.lookAtZ;
        lookAtWeight = other.lookAtWeight;
        lookAtTarget = other.lookAtTarget;
        lookAtDamping = other.lookAtDamping;
        shake = other.shake;
    }

    /** Applies follow/look-at/shake to a keyed sample. Pure and deterministic. */
    public CameraSample apply(CameraSample sample, double time, PlayerAnchor anchor, double localTime) {
        return apply(sample, time, anchor, localTime, TargetProvider.anchored(anchor), null);
    }

    /** Applies modifiers with target resolution and optional stateful damping. */
    public CameraSample apply(CameraSample sample, double time, PlayerAnchor anchor, double localTime,
            TargetProvider provider, CameraModifierState state) {
        if (sample == null) {
            return null;
        }
        TargetProvider targets = provider == null ? TargetProvider.anchored(anchor) : provider;
        double x = sample.x();
        double y = sample.y();
        double z = sample.z();
        float yaw = sample.yaw();
        float pitch = sample.pitch();
        float roll = sample.roll();

        boolean damping = state != null && (followDamping > 0.0 || lookAtDamping > 0.0);
        double dt = 0.0;
        if (damping) {
            if (Double.isNaN(state.lastTime) || time < state.lastTime - 1e-6 || time - state.lastTime > 0.5) {
                state.followInitialized = false;
                state.lookAtInitialized = false;
            } else {
                dt = Math.max(0.0, time - state.lastTime);
            }
            state.lastTime = time;
        }

        if (follow && followWeight > 0.0F) {
            PlayerAnchor resolved = resolveTarget(targets, followTarget, anchor);
            if (resolved != null) {
                double tx = resolved.x() + followX;
                double ty = resolved.y() + followY;
                double tz = resolved.z() + followZ;
                if (damping && followDamping > 0.0) {
                    if (!state.followInitialized) {
                        state.followX = tx;
                        state.followY = ty;
                        state.followZ = tz;
                        state.followInitialized = true;
                    } else {
                        double alpha = 1.0 - Math.exp(-dt / Math.max(followDamping, 1e-4));
                        state.followX += (tx - state.followX) * alpha;
                        state.followY += (ty - state.followY) * alpha;
                        state.followZ += (tz - state.followZ) * alpha;
                    }
                    tx = state.followX;
                    ty = state.followY;
                    tz = state.followZ;
                }
                x += tx * followWeight;
                y += ty * followWeight;
                z += tz * followWeight;
            }
        }
        if (lookAt && lookAtWeight > 0.0F) {
            double tx = lookAtX;
            double ty = lookAtY;
            double tz = lookAtZ;
            boolean resolved = !lookAtAnchored;
            if (lookAtAnchored) {
                PlayerAnchor resolvedAnchor = resolveTarget(targets, lookAtTarget, anchor);
                if (resolvedAnchor != null) {
                    tx = resolvedAnchor.x() + lookAtX;
                    ty = resolvedAnchor.y() + lookAtY;
                    tz = resolvedAnchor.z() + lookAtZ;
                    resolved = true;
                }
            }
            if (resolved) {
                if (damping && lookAtDamping > 0.0) {
                    if (!state.lookAtInitialized) {
                        state.lookAtX = tx;
                        state.lookAtY = ty;
                        state.lookAtZ = tz;
                        state.lookAtInitialized = true;
                    } else {
                        double alpha = 1.0 - Math.exp(-dt / Math.max(lookAtDamping, 1e-4));
                        state.lookAtX += (tx - state.lookAtX) * alpha;
                        state.lookAtY += (ty - state.lookAtY) * alpha;
                        state.lookAtZ += (tz - state.lookAtZ) * alpha;
                    }
                    tx = state.lookAtX;
                    ty = state.lookAtY;
                    tz = state.lookAtZ;
                }
                double dx = tx - x;
                double dy = ty - y;
                double dz = tz - z;
                double horizontal = Math.sqrt(dx * dx + dz * dz);
                if (horizontal > 1e-4 || Math.abs(dy) > 1e-4) {
                    float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                    float targetPitch = (float) Math.toDegrees(-Math.atan2(dy, horizontal));
                    yaw = CinematicProject.wrapDegrees(yaw
                            + CinematicProject.wrapDegrees(targetYaw - yaw) * lookAtWeight);
                    pitch = pitch + (targetPitch - pitch) * lookAtWeight;
                }
            }
        }
        if (shake.enabled()) {
            double envelope;
            if (shake.mode() == ShakeSettings.ShakeMode.IMPACT) {
                envelope = Math.exp(-4.0 * Math.max(0.0, localTime));
            } else {
                envelope = 1.0;
            }
            double t = time * shake.frequency();
            double seed = shake.seed() * 0.7319;
            double nx = noise(t, seed, 0.0);
            double ny = noise(t, seed, 1.3);
            double nz = noise(t, seed, 2.6);
            double nYaw = noise(t * 0.9, seed, 4.1);
            double nPitch = noise(t * 1.1, seed, 5.7);
            double nRoll = noise(t * 0.7, seed, 7.3);
            double pa = shake.positionAmplitude() * envelope;
            double ra = shake.rotationDegrees() * envelope;
            x += nx * pa;
            y += ny * pa;
            z += nz * pa;
            yaw = CinematicProject.wrapDegrees(yaw + (float) (nYaw * ra));
            pitch = Math.max(-90.0F, Math.min(90.0F, pitch + (float) (nPitch * ra)));
            roll = roll + (float) (nRoll * ra);
        }
        return new CameraSample(x, y, z, yaw, pitch, roll, sample.fov());
    }

    private static PlayerAnchor resolveTarget(TargetProvider provider, String target, PlayerAnchor fallback) {
        if (target == null || target.isBlank() || "player".equalsIgnoreCase(target.trim())) {
            return fallback;
        }
        return provider == null ? null : provider.resolve(target);
    }

    private static double noise(double t, double seed, double channel) {
        double phase = t * Math.PI * 2.0 + seed + channel * 1.7;
        return 0.62 * Math.sin(phase) + 0.38 * Math.sin(phase * 1.93 + channel * 2.3);
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        if (follow) {
            JsonObject followObject = new JsonObject();
            if (!"player".equals(followTarget)) {
                followObject.addProperty("target", followTarget);
            }
            if (followDamping > 0.0) {
                followObject.addProperty("damping", followDamping);
            }
            followObject.addProperty("x", followX);
            followObject.addProperty("y", followY);
            followObject.addProperty("z", followZ);
            followObject.addProperty("weight", followWeight);
            root.add("follow", followObject);
        }
        if (lookAt) {
            JsonObject lookAtObject = new JsonObject();
            lookAtObject.addProperty("anchored", lookAtAnchored);
            if (lookAtAnchored && !"player".equals(lookAtTarget)) {
                lookAtObject.addProperty("target", lookAtTarget);
            }
            if (lookAtDamping > 0.0) {
                lookAtObject.addProperty("damping", lookAtDamping);
            }
            lookAtObject.addProperty("x", lookAtX);
            lookAtObject.addProperty("y", lookAtY);
            lookAtObject.addProperty("z", lookAtZ);
            lookAtObject.addProperty("weight", lookAtWeight);
            root.add("lookAt", lookAtObject);
        }
        if (shake.enabled()) {
            root.add("shake", shake.toJson());
        }
        return root;
    }

    public static CameraModifiers fromJson(JsonObject root) {
        CameraModifiers modifiers = new CameraModifiers();
        if (root == null) {
            return modifiers;
        }
        if (root.has("follow") && root.get("follow").isJsonObject()) {
            JsonObject followObject = root.getAsJsonObject("follow");
            modifiers.setFollow(true,
                    CameraKeyframe.optionalNumber(followObject, "x", 0.0),
                    CameraKeyframe.optionalNumber(followObject, "y", 0.0),
                    CameraKeyframe.optionalNumber(followObject, "z", 0.0),
                    (float) CameraKeyframe.optionalNumber(followObject, "weight", 1.0));
            modifiers.setFollowTarget(CameraKeyframe.optionalString(followObject, "target", "player"));
            modifiers.setFollowDamping(CameraKeyframe.optionalNumber(followObject, "damping", 0.0));
        }
        if (root.has("lookAt") && root.get("lookAt").isJsonObject()) {
            JsonObject lookAtObject = root.getAsJsonObject("lookAt");
            boolean anchored = CameraKeyframe.optionalBoolean(lookAtObject, "anchored", true);
            if (anchored) {
                modifiers.setLookAt(true,
                        CameraKeyframe.optionalNumber(lookAtObject, "x", 0.0),
                        CameraKeyframe.optionalNumber(lookAtObject, "y", 1.6),
                        CameraKeyframe.optionalNumber(lookAtObject, "z", 0.0),
                        (float) CameraKeyframe.optionalNumber(lookAtObject, "weight", 1.0));
                modifiers.setLookAtTarget(CameraKeyframe.optionalString(lookAtObject, "target", "player"));
            } else {
                modifiers.setLookAtWorld(true,
                        CameraKeyframe.optionalNumber(lookAtObject, "x", 0.0),
                        CameraKeyframe.optionalNumber(lookAtObject, "y", 1.6),
                        CameraKeyframe.optionalNumber(lookAtObject, "z", 0.0),
                        (float) CameraKeyframe.optionalNumber(lookAtObject, "weight", 1.0));
            }
            modifiers.setLookAtDamping(CameraKeyframe.optionalNumber(lookAtObject, "damping", 0.0));
        }
        if (root.has("shake") && root.get("shake").isJsonObject()) {
            modifiers.setShake(ShakeSettings.fromJson(root.getAsJsonObject("shake")));
        }
        return modifiers;
    }
}
