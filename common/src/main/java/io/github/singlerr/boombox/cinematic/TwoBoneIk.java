package io.github.singlerr.boombox.cinematic;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Analytic two-bone IK solver (shoulder-elbow-hand / hip-knee-foot) that produces parent-rest
 * space Euler deltas compatible with Celerant's {@code rotationXYZ} pose override.
 *
 * <p>The avatar is modelled with approximate humanoid proportions derived from the acting
 * player's feet position and yaw. The solved local rotations are added onto any pose-track
 * deltas, so IK can be blended with gestures and aim IK.</p>
 */
public final class TwoBoneIk {
    public static final float SHOULDER_HEIGHT = 1.42F;
    public static final float SHOULDER_HALF_WIDTH = 0.18F;
    public static final float HIP_HEIGHT = 0.85F;
    public static final float HIP_HALF_WIDTH = 0.10F;
    public static final float UPPER_ARM_LENGTH = 0.28F;
    public static final float LOWER_ARM_LENGTH = 0.26F;
    public static final float UPPER_LEG_LENGTH = 0.42F;
    public static final float LOWER_LEG_LENGTH = 0.42F;
    private static final float[] REST_DIRECTION = {0.0F, -1.0F, 0.0F};

    public record Solution(float upperX, float upperY, float upperZ,
            float lowerX, float lowerY, float lowerZ, float reach, float targetDistance) {
    }

    /** Rest geometry of one two-bone chain in canonical avatar-local space (x right, y up, z forward). */
    public record ChainRest(float rootX, float rootY, float rootZ,
            float upperLength, float lowerLength,
            float upperDirX, float upperDirY, float upperDirZ,
            float lowerDirX, float lowerDirY, float lowerDirZ) {
    }

    /** Actual per-chain rest geometry; defaults reproduce the original approximate humanoid. */
    public record SkeletonProfile(Map<String, ChainRest> chains) {
        public static final SkeletonProfile DEFAULT = defaultProfile();

        public SkeletonProfile {
            LinkedHashMap<String, ChainRest> copy = new LinkedHashMap<>();
            if (chains != null) {
                copy.putAll(chains);
            }
            chains = Map.copyOf(copy);
        }

        public ChainRest chain(IkTarget target) {
            if (target == null) {
                return DEFAULT.chain("rightHand");
            }
            return chain(target.chain());
        }

        public ChainRest chain(String chain) {
            ChainRest rest = chains.get(chain);
            if (rest != null) {
                return rest;
            }
            rest = DEFAULT.chains.get(chain);
            return rest != null ? rest : DEFAULT.chain("rightHand");
        }

        /**
         * Builds a profile from Celerant's canonical rest joint positions (VRM bone name -> [x,y,z])
         * scaled by the avatar scale, falling back to the default geometry for missing chains.
         */
        public static SkeletonProfile fromJoints(Map<String, float[]> joints, float scale) {
            if (joints == null || joints.isEmpty()) {
                return DEFAULT;
            }
            float safeScale = Float.isFinite(scale) && scale > 0.0F ? scale : 1.0F;
            LinkedHashMap<String, ChainRest> result = new LinkedHashMap<>(DEFAULT.chains);
            String[][] definitions = {
                    {"rightHand", "rightUpperArm", "rightLowerArm", "rightHand"},
                    {"leftHand", "leftUpperArm", "leftLowerArm", "leftHand"},
                    {"rightFoot", "rightUpperLeg", "rightLowerLeg", "rightFoot"},
                    {"leftFoot", "leftUpperLeg", "leftLowerLeg", "leftFoot"}
            };
            for (String[] definition : definitions) {
                float[] root = joints.get(definition[1]);
                float[] mid = joints.get(definition[2]);
                float[] end = joints.get(definition[3]);
                if (root == null || mid == null || end == null) {
                    continue;
                }
                float[] r = {root[0] * safeScale, root[1] * safeScale, root[2] * safeScale};
                float[] m = {mid[0] * safeScale, mid[1] * safeScale, mid[2] * safeScale};
                float[] e = {end[0] * safeScale, end[1] * safeScale, end[2] * safeScale};
                float[] upper = subtract(m, r);
                float[] lower = subtract(e, m);
                float l1 = length(upper);
                float l2 = length(lower);
                if (l1 < 1e-4F || l2 < 1e-4F) {
                    continue;
                }
                float[] u = normalize(upper);
                float[] l = normalize(lower);
                result.put(definition[0], new ChainRest(r[0], r[1], r[2], l1, l2,
                        u[0], u[1], u[2], l[0], l[1], l[2]));
            }
            return new SkeletonProfile(result);
        }

        private static SkeletonProfile defaultProfile() {
            LinkedHashMap<String, ChainRest> chains = new LinkedHashMap<>();
            for (boolean right : new boolean[]{true, false}) {
                String side = right ? "right" : "left";
                float sign = right ? 1.0F : -1.0F;
                chains.put(side + "Hand", new ChainRest(
                        sign * SHOULDER_HALF_WIDTH, SHOULDER_HEIGHT, 0.0F,
                        UPPER_ARM_LENGTH, LOWER_ARM_LENGTH,
                        0.0F, -1.0F, 0.0F, 0.0F, -1.0F, 0.0F));
                chains.put(side + "Foot", new ChainRest(
                        sign * HIP_HALF_WIDTH, HIP_HEIGHT, 0.0F,
                        UPPER_LEG_LENGTH, LOWER_LEG_LENGTH,
                        0.0F, -1.0F, 0.0F, 0.0F, -1.0F, 0.0F));
            }
            return new SkeletonProfile(chains);
        }
    }

    private TwoBoneIk() {
    }

    /** Solves one chain in avatar-local space (x right, y up, z forward) with feet at the origin. */
    public static Solution solveLocal(boolean right, boolean hand, double targetX, double targetY, double targetZ,
            float weight) {
        return solveLocal(right, hand, targetX, targetY, targetZ, weight,
                SkeletonProfile.DEFAULT.chain((right ? "right" : "left") + (hand ? "Hand" : "Foot")));
    }

    /** Solves one chain using an explicit rest geometry (for example a real VRM skeleton profile). */
    public static Solution solveLocal(boolean right, boolean hand, double targetX, double targetY, double targetZ,
            float weight, ChainRest rest) {
        ChainRest geometry = rest == null
                ? SkeletonProfile.DEFAULT.chain((right ? "right" : "left") + (hand ? "Hand" : "Foot")) : rest;
        float rootX = geometry.rootX();
        float rootY = geometry.rootY();
        float rootZ = geometry.rootZ();
        float l1 = geometry.upperLength();
        float l2 = geometry.lowerLength();
        float[] restUpper = normalize(new float[]{geometry.upperDirX(), geometry.upperDirY(), geometry.upperDirZ()});
        float[] restLower = normalize(new float[]{geometry.lowerDirX(), geometry.lowerDirY(), geometry.lowerDirZ()});
        float[] root = {rootX, rootY, rootZ};
        double dx = targetX - root[0];
        double dy = targetY - root[1];
        double dz = targetZ - root[2];
        double rawDistance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double minReach = Math.abs(l1 - l2) + 1e-4;
        double maxReach = l1 + l2 - 1e-4;
        double distance = Math.max(minReach, Math.min(maxReach, rawDistance));
        float[] direction;
        if (rawDistance < 1e-7) {
            direction = new float[]{0.0F, -1.0F, 0.0F};
        } else {
            direction = normalize(new float[]{(float) (dx / rawDistance), (float) (dy / rawDistance),
                    (float) (dz / rawDistance)});
        }
        double cosRoot = (l1 * l1 + distance * distance - l2 * l2) / (2.0 * l1 * distance);
        cosRoot = Math.max(-1.0, Math.min(1.0, cosRoot));
        double sinRoot = Math.sqrt(Math.max(0.0, 1.0 - cosRoot * cosRoot));

        // Pole hint: elbows bend outwards/backwards, knees bend forwards.
        float[] pole = hand
                ? new float[]{(right ? 0.75F : -0.75F), -0.35F, -0.55F}
                : new float[]{0.0F, 0.0F, 1.0F};
        float poleDot = dot(pole, direction);
        float[] perpendicular = {
                pole[0] - direction[0] * poleDot,
                pole[1] - direction[1] * poleDot,
                pole[2] - direction[2] * poleDot};
        if (length(perpendicular) < 1e-5F) {
            perpendicular = new float[]{right ? 1.0F : -1.0F, 0.0F, 0.0F};
        } else {
            perpendicular = normalize(perpendicular);
        }
        float[] upperDirection = normalize(new float[]{
                (float) (direction[0] * cosRoot + perpendicular[0] * sinRoot),
                (float) (direction[1] * cosRoot + perpendicular[1] * sinRoot),
                (float) (direction[2] * cosRoot + perpendicular[2] * sinRoot)});
        float midX = root[0] + upperDirection[0] * l1;
        float midY = root[1] + upperDirection[1] * l1;
        float midZ = root[2] + upperDirection[2] * l1;
        float[] end = {
                root[0] + (float) (direction[0] * distance),
                root[1] + (float) (direction[1] * distance),
                root[2] + (float) (direction[2] * distance)};
        float[] lowerDirection = normalize(new float[]{end[0] - midX, end[1] - midY, end[2] - midZ});

        float[] q1 = rotationBetween(restUpper, upperDirection);
        float[] q1Inverse = conjugate(q1);
        float[] lowerInParent = rotate(q1Inverse, lowerDirection);
        float[] q2 = rotationBetween(restLower, lowerInParent);
        q1 = slerpIdentity(q1, weight);
        q2 = slerpIdentity(q2, weight);
        float[] euler1 = quatToEulerXYZ(q1);
        float[] euler2 = quatToEulerXYZ(q2);
        float reachedX = root[0] + upperDirection[0] * l1 + lowerDirection[0] * l2;
        float reachedY = root[1] + upperDirection[1] * l1 + lowerDirection[1] * l2;
        float reachedZ = root[2] + upperDirection[2] * l1 + lowerDirection[2] * l2;
        float error = (float) Math.sqrt(
                Math.pow(reachedX - targetX, 2) + Math.pow(reachedY - targetY, 2)
                        + Math.pow(reachedZ - targetZ, 2));
        return new Solution(euler1[0], euler1[1], euler1[2], euler2[0], euler2[1], euler2[2],
                error, (float) rawDistance);
    }

    /** Adds the solved chain deltas to {@code bones} for a world-space IK target. */
    public static void apply(Map<String, float[]> bones, IkTarget target, PlayerAnchor anchor,
            float playerYawDegrees) {
        apply(bones, target, anchor, playerYawDegrees, SkeletonProfile.DEFAULT);
    }

    /** Adds the solved chain deltas using an avatar-specific rest geometry profile. */
    public static void apply(Map<String, float[]> bones, IkTarget target, PlayerAnchor anchor,
            float playerYawDegrees, SkeletonProfile profile) {
        if (bones == null || target == null || anchor == null || target.weight() <= 0.001F) {
            return;
        }
        SkeletonProfile useProfile = profile == null ? SkeletonProfile.DEFAULT : profile;
        double dx = target.x() - anchor.x();
        double dy = target.y() - anchor.y();
        double dz = target.z() - anchor.z();
        double yaw = Math.toRadians(playerYawDegrees);
        // Minecraft yaw 0 faces +Z; yaw 90 faces -X. Local x = right, z = forward.
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);
        double localX = dx * rightX + dz * rightZ;
        double localZ = dx * forwardX + dz * forwardZ;
        Solution solution = solveLocal(target.right(), target.hand(), localX, dy, localZ, target.weight(),
                useProfile.chain(target));
        float[] upper = {solution.upperX(), solution.upperY(), solution.upperZ()};
        float[] lower = {solution.lowerX(), solution.lowerY(), solution.lowerZ()};
        add(bones, target.upperBone(), upper);
        add(bones, target.lowerBone(), lower);
    }

    /** Returns a copy of {@code bones} with all project IK targets applied. */
    public static Map<String, float[]> applyAll(Map<String, float[]> source,
            Iterable<IkTarget> targets, PlayerAnchor anchor, float playerYawDegrees) {
        return applyAll(source, targets, anchor, playerYawDegrees, SkeletonProfile.DEFAULT);
    }

    public static Map<String, float[]> applyAll(Map<String, float[]> source,
            Iterable<IkTarget> targets, PlayerAnchor anchor, float playerYawDegrees, SkeletonProfile profile) {
        LinkedHashMap<String, float[]> copy = new LinkedHashMap<>();
        for (Map.Entry<String, float[]> entry : source.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().clone());
        }
        if (targets != null && anchor != null) {
            for (IkTarget target : targets) {
                apply(copy, target, anchor, playerYawDegrees, profile);
            }
        }
        return copy;
    }

    private static void add(Map<String, float[]> bones, String bone, float[] delta) {
        float[] existing = bones.get(bone);
        if (existing == null) {
            bones.put(bone, new float[]{delta[0], delta[1], delta[2]});
        } else {
            existing[0] += delta[0];
            existing[1] += delta[1];
            existing[2] += delta[2];
        }
    }

    /** Forward kinematics helper used by tests: applies Euler deltas to the rest chain. */
    public static float[] forwardKinematics(boolean right, boolean hand, Solution solution) {
        return forwardKinematics(right, hand, solution,
                SkeletonProfile.DEFAULT.chain((right ? "right" : "left") + (hand ? "Hand" : "Foot")));
    }

    public static float[] forwardKinematics(boolean right, boolean hand, Solution solution, ChainRest rest) {
        ChainRest geometry = rest == null
                ? SkeletonProfile.DEFAULT.chain((right ? "right" : "left") + (hand ? "Hand" : "Foot")) : rest;
        float rootX = geometry.rootX();
        float rootY = geometry.rootY();
        float rootZ = geometry.rootZ();
        float l1 = geometry.upperLength();
        float l2 = geometry.lowerLength();
        float[] restUpper = normalize(new float[]{geometry.upperDirX(), geometry.upperDirY(), geometry.upperDirZ()});
        float[] restLower = normalize(new float[]{geometry.lowerDirX(), geometry.lowerDirY(), geometry.lowerDirZ()});
        float[] q1 = eulerXYZToQuat(solution.upperX(), solution.upperY(), solution.upperZ());
        float[] q2 = eulerXYZToQuat(solution.lowerX(), solution.lowerY(), solution.lowerZ());
        float[] upper = rotate(q1, restUpper);
        float[] lowerLocal = rotate(q2, restLower);
        float[] lower = rotate(q1, lowerLocal);
        return new float[]{
                rootX + upper[0] * l1 + lower[0] * l2,
                rootY + upper[1] * l1 + lower[1] * l2,
                rootZ + upper[2] * l1 + lower[2] * l2};
    }

    private static float[] rotationBetween(float[] from, float[] to) {
        float[] f = normalize(from);
        float[] t = normalize(to);
        float dot = dot(f, t);
        if (dot > 0.999999F) {
            return new float[]{0.0F, 0.0F, 0.0F, 1.0F};
        }
        if (dot < -0.999999F) {
            float[] axis = normalize(cross(f, new float[]{0.0F, 0.0F, 1.0F}));
            if (length(axis) < 1e-4F) {
                axis = normalize(cross(f, new float[]{1.0F, 0.0F, 0.0F}));
            }
            return new float[]{axis[0], axis[1], axis[2], 0.0F};
        }
        float[] axis = cross(f, t);
        float[] q = {axis[0], axis[1], axis[2], 1.0F + dot};
        return normalizeQuat(q);
    }

    private static float[] slerpIdentity(float[] q, float weight) {
        if (weight >= 0.9999F) {
            return q;
        }
        if (weight <= 0.0001F) {
            return new float[]{0.0F, 0.0F, 0.0F, 1.0F};
        }
        double dot = q[3];
        float[] target = dot < 0.0 ? new float[]{-q[0], -q[1], -q[2], -q[3]} : q;
        double absDot = Math.abs(dot);
        double theta0 = Math.acos(Math.min(1.0, absDot));
        double sinTheta0 = Math.sin(theta0);
        double s0 = Math.sin((1.0 - weight) * theta0) / sinTheta0;
        double s1 = Math.sin(weight * theta0) / sinTheta0;
        return normalizeQuat(new float[]{
                (float) (s1 * target[0]),
                (float) (s1 * target[1]),
                (float) (s1 * target[2]),
                (float) (s0 + s1 * target[3])});
    }

    private static float[] rotate(float[] q, float[] v) {
        float[] qv = {q[0], q[1], q[2]};
        float[] t = cross(qv, v);
        t[0] *= 2.0F;
        t[1] *= 2.0F;
        t[2] *= 2.0F;
        float[] c = cross(qv, t);
        return new float[]{
                v[0] + t[0] * q[3] + c[0],
                v[1] + t[1] * q[3] + c[1],
                v[2] + t[2] * q[3] + c[2]};
    }

    private static float[] conjugate(float[] q) {
        return new float[]{-q[0], -q[1], -q[2], q[3]};
    }

    /** Quaternion to Euler for JOML's {@code rotationXYZ} (q = qX * qY * qZ). */
    public static float[] quatToEulerXYZ(float[] quat) {
        float[] q = normalizeQuat(quat);
        float x = q[0];
        float y = q[1];
        float z = q[2];
        float w = q[3];
        float m02 = 2.0F * (x * z + y * w);
        float m12 = 2.0F * (y * z - x * w);
        float m22 = 1.0F - 2.0F * (x * x + y * y);
        float m01 = 2.0F * (x * y - z * w);
        float m00 = 1.0F - 2.0F * (y * y + z * z);
        float sinY = Math.max(-1.0F, Math.min(1.0F, m02));
        float ey = (float) Math.asin(sinY);
        float ex = (float) Math.atan2(-m12, m22);
        float ez = (float) Math.atan2(-m01, m00);
        return new float[]{ex, ey, ez};
    }

    public static float[] eulerXYZToQuat(float ex, float ey, float ez) {
        double sx = Math.sin(ex * 0.5F);
        double cx = Math.cos(ex * 0.5F);
        double sy = Math.sin(ey * 0.5F);
        double cy = Math.cos(ey * 0.5F);
        double sz = Math.sin(ez * 0.5F);
        double cz = Math.cos(ez * 0.5F);
        double qx = sx * cy * cz + cx * sy * sz;
        double qy = cx * sy * cz - sx * cy * sz;
        double qz = cx * cy * sz + sx * sy * cz;
        double qw = cx * cy * cz - sx * sy * sz;
        return normalizeQuat(new float[]{(float) qx, (float) qy, (float) qz, (float) qw});
    }

    private static float[] normalizeQuat(float[] q) {
        float length = (float) Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
        if (length < 1e-8F) {
            return new float[]{0.0F, 0.0F, 0.0F, 1.0F};
        }
        return new float[]{q[0] / length, q[1] / length, q[2] / length, q[3] / length};
    }

    private static float[] subtract(float[] a, float[] b) {
        return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static float[] normalize(float[] v) {
        float length = length(v);
        if (length < 1e-8F) {
            return new float[]{0.0F, -1.0F, 0.0F};
        }
        return new float[]{v[0] / length, v[1] / length, v[2] / length};
    }

    private static float length(float[] v) {
        return (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[]{
                a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0]};
    }
}
