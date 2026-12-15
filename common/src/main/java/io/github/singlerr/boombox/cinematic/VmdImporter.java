package io.github.singlerr.boombox.cinematic;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Imports MikuMikuDance (VMD) camera, morph and bone keyframes into a Boombox project.
 *
 * <p>VMD files are little-endian. Camera keys are converted to linear camera keys (30 fps),
 * morph keys to timed VRM expression keys and bone keys to sampled humanoid pose keys (one
 * pose key per 30 fps sample, slerped between VMD keys). MMD bone names and morph names are
 * mapped onto VRM humanoid bones and VRM expression names.</p>
 */
public final class VmdImporter {
    public static final double VMD_FPS = 30.0;
    /** MMD model units (~20 units tall) to VRM/Minecraft meters (~1.6m tall). */
    public static final float VMD_POSITION_SCALE = 0.08F;
    private static final int MAX_RECORDS = 1_000_000;
    private static final int MAX_POSE_SAMPLES = 10_000;

    /** Cubic Bezier easing curve with control points (0,0), (x1,y1), (x2,y2), (1,1). */
    public record BezierCurve(float x1, float y1, float x2, float y2) {
        public static final BezierCurve LINEAR = new BezierCurve(0.0F, 0.0F, 1.0F, 1.0F);

        public float apply(float time) {
            double t = Math.max(0.0, Math.min(1.0, time));
            if (t <= 0.0 || t >= 1.0 || isLinear()) {
                return (float) t;
            }
            double u = t;
            for (int i = 0; i < 12; i++) {
                double x = bezier(u, x1, x2);
                double derivative = bezierDerivative(u, x1, x2);
                if (Math.abs(derivative) < 1e-7) {
                    break;
                }
                double next = u - (x - t) / derivative;
                next = Math.max(0.0, Math.min(1.0, next));
                if (Math.abs(next - u) < 1e-7) {
                    u = next;
                    break;
                }
                u = next;
            }
            double value = bezier(u, y1, y2);
            return (float) Math.max(0.0, Math.min(1.0, value));
        }

        private boolean isLinear() {
            return Math.abs(x1 - y1) < 1e-4F && Math.abs(x2 - y2) < 1e-4F;
        }

        private static double bezier(double u, double p1, double p2) {
            double inv = 1.0 - u;
            return 3.0 * inv * inv * u * p1 + 3.0 * inv * u * u * p2 + u * u * u;
        }

        private static double bezierDerivative(double u, double p1, double p2) {
            double inv = 1.0 - u;
            return 3.0 * inv * inv * p1 + 6.0 * inv * u * (p2 - p1) + 3.0 * u * u * (1.0 - p2);
        }
    }

    /** Per-channel VMD bone interpolation curves (x/y/z translation and rotation). */
    public record Interpolation(BezierCurve x, BezierCurve y, BezierCurve z, BezierCurve rotation) {
        public static final Interpolation LINEAR = new Interpolation(
                BezierCurve.LINEAR, BezierCurve.LINEAR, BezierCurve.LINEAR, BezierCurve.LINEAR);

        public Interpolation {
            x = x == null ? BezierCurve.LINEAR : x;
            y = y == null ? BezierCurve.LINEAR : y;
            z = z == null ? BezierCurve.LINEAR : z;
            rotation = rotation == null ? BezierCurve.LINEAR : rotation;
        }

        public static Interpolation fromBytes(byte[] bytes) {
            if (bytes == null || bytes.length < 64) {
                return LINEAR;
            }
            boolean allZero = true;
            for (int i = 0; i < 64; i++) {
                if (bytes[i] != 0) {
                    allZero = false;
                    break;
                }
            }
            if (allZero) {
                return LINEAR;
            }
            return new Interpolation(
                    curve(bytes, 0), curve(bytes, 16), curve(bytes, 32), curve(bytes, 48));
        }

        private static BezierCurve curve(byte[] bytes, int offset) {
            float x1 = (bytes[offset] & 0xFF) / 127.0F;
            float y1 = (bytes[offset + 4] & 0xFF) / 127.0F;
            float x2 = (bytes[offset + 8] & 0xFF) / 127.0F;
            float y2 = (bytes[offset + 12] & 0xFF) / 127.0F;
            if (x1 > 1.0F || y1 > 1.0F || x2 > 1.0F || y2 > 1.0F) {
                return BezierCurve.LINEAR;
            }
            return new BezierCurve(x1, y1, x2, y2);
        }
    }

    public record CameraKey(int frame, float distance, float px, float py, float pz,
            float rx, float ry, float rz, int fov, boolean perspective) {
    }

    public record BoneKey(String bone, int frame, float px, float py, float pz,
            float qx, float qy, float qz, float qw, Interpolation interpolation) {
        public BoneKey(String bone, int frame, float px, float py, float pz,
                float qx, float qy, float qz, float qw) {
            this(bone, frame, px, py, pz, qx, qy, qz, qw, Interpolation.LINEAR);
        }

        public BoneKey {
            interpolation = interpolation == null ? Interpolation.LINEAR : interpolation;
        }
    }

    private record BoneSample(float[] euler, float[] translation) {
    }

    public record MorphKey(String name, int frame, float weight) {
    }

    public record VmdFile(List<CameraKey> cameraKeys, List<BoneKey> boneKeys, List<MorphKey> morphKeys) {
        public VmdFile {
            cameraKeys = List.copyOf(cameraKeys);
            boneKeys = List.copyOf(boneKeys);
            morphKeys = List.copyOf(morphKeys);
        }

        public double durationSeconds() {
            int maxFrame = 0;
            for (CameraKey key : cameraKeys) {
                maxFrame = Math.max(maxFrame, key.frame());
            }
            for (BoneKey key : boneKeys) {
                maxFrame = Math.max(maxFrame, key.frame());
            }
            for (MorphKey key : morphKeys) {
                maxFrame = Math.max(maxFrame, key.frame());
            }
            return maxFrame / VMD_FPS;
        }
    }

    public record ImportSummary(int cameraKeys, int poseKeys, int expressionKeys,
            int importedBones, double duration) {
    }

    private VmdImporter() {
    }

    public static Path resolvePath(Path gameDirectory, String file) throws IOException {
        if (file == null || file.isBlank()) {
            throw new IOException("VMD file is required");
        }
        String normalizedName = file.replace('\\', '/');
        if (normalizedName.startsWith("/") || normalizedName.matches("^[A-Za-z]:/.*")) {
            throw new IOException("VMD path must be relative to boombox/vmd: " + file);
        }
        Path base = gameDirectory.resolve("boombox").resolve("vmd").toAbsolutePath().normalize();
        Path path = base.resolve(normalizedName).normalize();
        if (!path.startsWith(base)) {
            throw new IOException("VMD path escapes boombox/vmd: " + file);
        }
        return path;
    }

    public static VmdFile read(Path path) throws IOException {
        return parse(Files.readAllBytes(path));
    }

    public static VmdFile parse(byte[] bytes) {
        if (bytes == null) {
            throw new IllegalArgumentException("VMD data is required");
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        byte[] headerBytes = new byte[30];
        if (buffer.remaining() < 30) {
            throw new IllegalArgumentException("VMD header is truncated");
        }
        buffer.get(headerBytes);
        String header = ascii(headerBytes).trim();
        if (!header.startsWith("Vocaloid Motion Data")) {
            throw new IllegalArgumentException("Not a VMD file (bad header): " + header);
        }
        int modelNameLength = header.contains("0001") ? 10 : 20;
        if (buffer.remaining() < modelNameLength) {
            throw new IllegalArgumentException("VMD model name is truncated");
        }
        buffer.position(buffer.position() + modelNameLength);

        long boneCount = readCount(buffer, "bone");
        List<BoneKey> boneKeys = new ArrayList<>();
        for (long i = 0; i < boneCount; i++) {
            if (buffer.remaining() < 111) {
                throw new IllegalArgumentException("VMD bone section is truncated");
            }
            String bone = readFixedString(buffer, 15);
            int frame = buffer.getInt();
            float px = buffer.getFloat();
            float py = buffer.getFloat();
            float pz = buffer.getFloat();
            float qx = buffer.getFloat();
            float qy = buffer.getFloat();
            float qz = buffer.getFloat();
            float qw = buffer.getFloat();
            byte[] interpolationBytes = new byte[64];
            buffer.get(interpolationBytes);
            boneKeys.add(new BoneKey(bone, frame, px, py, pz, qx, qy, qz, qw,
                    Interpolation.fromBytes(interpolationBytes)));
        }

        long morphCount = readCount(buffer, "morph");
        List<MorphKey> morphKeys = new ArrayList<>();
        for (long i = 0; i < morphCount; i++) {
            if (buffer.remaining() < 23) {
                throw new IllegalArgumentException("VMD morph section is truncated");
            }
            String name = readFixedString(buffer, 15);
            int frame = buffer.getInt();
            float weight = buffer.getFloat();
            morphKeys.add(new MorphKey(name, frame, weight));
        }

        List<CameraKey> cameraKeys = new ArrayList<>();
        if (buffer.remaining() >= 4) {
            long cameraCount = readCount(buffer, "camera");
            for (long i = 0; i < cameraCount; i++) {
                if (buffer.remaining() < 61) {
                    throw new IllegalArgumentException("VMD camera section is truncated");
                }
                int frame = buffer.getInt();
                float distance = buffer.getFloat();
                float px = buffer.getFloat();
                float py = buffer.getFloat();
                float pz = buffer.getFloat();
                float rx = buffer.getFloat();
                float ry = buffer.getFloat();
                float rz = buffer.getFloat();
                buffer.position(buffer.position() + 24);
                int fov = buffer.getInt();
                boolean perspective = buffer.get() != 0;
                cameraKeys.add(new CameraKey(frame, distance, px, py, pz, rx, ry, rz, fov, perspective));
            }
        }
        return new VmdFile(cameraKeys, boneKeys, morphKeys);
    }

    /**
     * Imports the VMD into {@code project}. {@code availableExpressions} is used to pick VRM 1.0
     * ({@code aa/ih/ou/ee/oh}) or 0.x ({@code a/i/u/e/o}) vowel names; pass an empty set to use
     * VRM 1.0 names.
     */
    public static ImportSummary importInto(CinematicProject project, VmdFile file,
            boolean importCamera, boolean importMotion, boolean importMorphs,
            Set<String> availableExpressions) {
        if (project == null || file == null) {
            throw new IllegalArgumentException("Project and VMD data are required");
        }
        Set<String> available = availableExpressions == null ? Set.of() : availableExpressions;
        int cameraCount = 0;
        if (importCamera) {
            cameraCount = importCameras(project, file.cameraKeys());
        }
        int expressionCount = importMorphs ? importMorphs(project, file.morphKeys(), available) : 0;
        int poseCount = 0;
        int importedBones = 0;
        if (importMotion) {
            importedBones = mapBoneKeys(file.boneKeys()).size();
            poseCount = importMotion(project, file.boneKeys());
        }
        return new ImportSummary(cameraCount, poseCount, expressionCount, importedBones,
                file.durationSeconds());
    }

    private static int importCameras(CinematicProject project, List<CameraKey> keys) {
        int added = 0;
        for (CameraKey key : keys) {
            if (key.frame() < 0) {
                continue;
            }
            double time = key.frame() / VMD_FPS;
            float yaw = CinematicProject.wrapDegrees(180.0F - (float) Math.toDegrees(key.ry()));
            float pitch = clamp((float) Math.toDegrees(key.rx()), -89.0F, 89.0F);
            float roll = clamp((float) Math.toDegrees(key.rz()), -180.0F, 180.0F);
            float fov = clamp(key.fov(), 1.0F, 179.0F);
            project.addCameraKey(new CameraKeyframe(time, key.px(), key.py(), key.pz(),
                    yaw, pitch, roll, fov, Easing.LINEAR));
            added++;
        }
        return added;
    }

    private static int importMorphs(CinematicProject project, List<MorphKey> keys,
            Set<String> availableExpressions) {
        Map<String, List<MorphKey>> byExpression = new LinkedHashMap<>();
        for (MorphKey key : keys) {
            if (key.frame() < 0) {
                continue;
            }
            String expression = mapMorphName(key.name(), availableExpressions);
            if (expression != null) {
                byExpression.computeIfAbsent(expression, ignored -> new ArrayList<>()).add(key);
            }
        }
        int added = 0;
        double trackEnd = project.duration();
        for (Map.Entry<String, List<MorphKey>> entry : byExpression.entrySet()) {
            List<MorphKey> track = entry.getValue();
            track.sort(Comparator.comparingInt(MorphKey::frame));
            for (int i = 0; i < track.size(); i++) {
                MorphKey key = track.get(i);
                float weight = clamp(key.weight(), 0.0F, 1.0F);
                if (weight <= 0.0001F) {
                    continue;
                }
                double time = key.frame() / VMD_FPS;
                double nextTime = i + 1 < track.size() ? track.get(i + 1).frame() / VMD_FPS : trackEnd;
                double duration = Math.max(1.0 / VMD_FPS, nextTime - time);
                project.addExpressionKey(new ExpressionKeyframe(time, entry.getKey(), weight,
                        duration, 0.0, 0.0));
                added++;
            }
        }
        return added;
    }

    private static int importMotion(CinematicProject project, List<BoneKey> keys) {
        Map<String, List<BoneKey>> byBone = new LinkedHashMap<>();
        for (BoneKey key : keys) {
            if (key.frame() < 0) {
                continue;
            }
            String bone = mapBoneName(key.bone());
            if (bone != null) {
                byBone.computeIfAbsent(bone, ignored -> new ArrayList<>()).add(key);
            }
        }
        if (byBone.isEmpty()) {
            return 0;
        }
        int maxFrame = 0;
        for (List<BoneKey> track : byBone.values()) {
            track.sort(Comparator.comparingInt(BoneKey::frame));
            maxFrame = Math.max(maxFrame, track.get(track.size() - 1).frame());
        }
        int totalFrames = Math.min(maxFrame + 1, MAX_POSE_SAMPLES);
        int added = 0;
        for (int frame = 0; frame < totalFrames; frame++) {
            double time = frame / VMD_FPS;
            Map<String, float[]> bones = new LinkedHashMap<>();
            Map<String, float[]> translations = new LinkedHashMap<>();
            for (Map.Entry<String, List<BoneKey>> entry : byBone.entrySet()) {
                BoneSample sample = sampleBone(entry.getValue(), frame);
                if (sample == null) {
                    continue;
                }
                float[] euler = sample.euler();
                if (euler != null && (Math.abs(euler[0]) > 1e-4F || Math.abs(euler[1]) > 1e-4F
                        || Math.abs(euler[2]) > 1e-4F)) {
                    bones.put(entry.getKey(), euler);
                }
                float[] translation = sample.translation();
                if (translation != null && (Math.abs(translation[0]) > 1e-5F
                        || Math.abs(translation[1]) > 1e-5F || Math.abs(translation[2]) > 1e-5F)) {
                    translations.put(entry.getKey(), translation);
                }
            }
            if (bones.isEmpty() && translations.isEmpty()) {
                continue;
            }
            if (project.poseKeys().size() >= CinematicProject.MAX_KEYS) {
                break;
            }
            project.addPoseKey(new PoseKeyframe(time, "custom", 1.0F, 1.0 / VMD_FPS, 0.0, 0.0,
                    bones, translations));
            added++;
        }
        return added;
    }

    private static BoneSample sampleBone(List<BoneKey> track, int frame) {
        BoneKey first = track.get(0);
        if (frame <= first.frame()) {
            return new BoneSample(toEuler(first), toTranslation(first));
        }
        if (track.size() == 1) {
            return new BoneSample(toEuler(first), toTranslation(first));
        }
        BoneKey last = track.get(track.size() - 1);
        if (frame >= last.frame()) {
            return new BoneSample(toEuler(last), toTranslation(last));
        }
        int index = 0;
        while (index + 1 < track.size() && track.get(index + 1).frame() <= frame) {
            index++;
        }
        BoneKey a = track.get(index);
        BoneKey b = track.get(index + 1);
        int span = b.frame() - a.frame();
        if (span <= 0) {
            return new BoneSample(toEuler(b), toTranslation(b));
        }
        float u = (frame - a.frame()) / (float) span;
        Interpolation interpolation = a.interpolation();
        float rotationT = interpolation.rotation().apply(u);
        float[] q = slerp(
                new float[]{a.qx(), a.qy(), a.qz(), a.qw()},
                new float[]{b.qx(), b.qy(), b.qz(), b.qw()}, rotationT);
        float[] euler = quatToEuler(q);
        float[] translation = {
                lerp(a.px(), b.px(), interpolation.x().apply(u)) * VMD_POSITION_SCALE,
                lerp(a.py(), b.py(), interpolation.y().apply(u)) * VMD_POSITION_SCALE,
                lerp(a.pz(), b.pz(), interpolation.z().apply(u)) * VMD_POSITION_SCALE};
        return new BoneSample(euler, translation);
    }

    private static float[] toEuler(BoneKey key) {
        return quatToEuler(new float[]{key.qx(), key.qy(), key.qz(), key.qw()});
    }

    private static float[] toTranslation(BoneKey key) {
        return new float[]{key.px() * VMD_POSITION_SCALE, key.py() * VMD_POSITION_SCALE,
                key.pz() * VMD_POSITION_SCALE};
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static Map<String, List<BoneKey>> mapBoneKeys(List<BoneKey> keys) {
        Map<String, List<BoneKey>> mapped = new LinkedHashMap<>();
        for (BoneKey key : keys) {
            String bone = mapBoneName(key.bone());
            if (bone != null) {
                mapped.computeIfAbsent(bone, ignored -> new ArrayList<>()).add(key);
            }
        }
        return mapped;
    }

    public static String mapMorphName(String name, Set<String> availableExpressions) {
        if (name == null) {
            return null;
        }
        String raw = name.trim();
        if (raw.isEmpty()) {
            return null;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        Set<String> availableLower = new LinkedHashSet<>();
        if (availableExpressions != null) {
            for (String value : availableExpressions) {
                if (value != null) {
                    availableLower.add(value.toLowerCase(Locale.ROOT));
                }
            }
        }
        String vowelA = availableLower.contains("aa") || !availableLower.contains("a") ? "aa" : "a";
        String vowelI = availableLower.contains("ih") || !availableLower.contains("i") ? "ih" : "i";
        String vowelU = availableLower.contains("ou") || !availableLower.contains("u") ? "ou" : "u";
        String vowelE = availableLower.contains("ee") || !availableLower.contains("e") ? "ee" : "e";
        String vowelO = availableLower.contains("oh") || !availableLower.contains("o") ? "oh" : "o";
        return switch (raw) {
            case "あ", "あ２", "a" -> vowelA;
            case "い", "i" -> vowelI;
            case "う", "u" -> vowelU;
            case "え", "e" -> vowelE;
            case "お", "o" -> vowelO;
            case "まばたき", "瞬き", "ウィンク", "ウィンク２", "blink" -> "blink";
            case "笑い", "にこり", "笑顔", "joy", "fun", "smile", "happy" -> "happy";
            case "怒り", "angry" -> "angry";
            case "困る", "悲しみ", "sorrow", "sad" -> "sad";
            case "びっくり", "驚き", "surprised" -> "surprised";
            case "真面目", "リラックス", "relaxed" -> "relaxed";
            default -> {
                if (availableLower.contains(lower)) {
                    yield lower;
                }
                if (lower.equals("aa") || lower.equals("ih") || lower.equals("ou")
                        || lower.equals("ee") || lower.equals("oh")) {
                    yield lower;
                }
                if (lower.equals("blinkleft") || lower.equals("blink_l") || raw.equals("ウィンク左")) {
                    yield "blinkLeft";
                }
                if (lower.equals("blinkright") || lower.equals("blink_r") || raw.equals("ウィンク右")) {
                    yield "blinkRight";
                }
                yield null;
            }
        };
    }

    public static String mapBoneName(String name) {
        if (name == null) {
            return null;
        }
        String raw = name.trim();
        return switch (raw) {
            case "センター", "center", "hips" -> "hips";
            case "上半身", "upper body", "spine" -> "spine";
            case "上半身2", "upper body 2", "chest" -> "chest";
            case "首", "neck" -> "neck";
            case "頭", "head" -> "head";
            case "左腕", "left arm", "leftUpperArm" -> "leftUpperArm";
            case "右腕", "right arm", "rightUpperArm" -> "rightUpperArm";
            case "左ひじ", "左肘", "left elbow", "leftLowerArm" -> "leftLowerArm";
            case "右ひじ", "右肘", "right elbow", "rightLowerArm" -> "rightLowerArm";
            case "左手首", "left wrist", "leftHand" -> "leftHand";
            case "右手首", "right wrist", "rightHand" -> "rightHand";
            case "左足", "left leg", "leftUpperLeg" -> "leftUpperLeg";
            case "右足", "right leg", "rightUpperLeg" -> "rightUpperLeg";
            case "左ひざ", "左膝", "left knee", "leftLowerLeg" -> "leftLowerLeg";
            case "右ひざ", "右膝", "right knee", "rightLowerLeg" -> "rightLowerLeg";
            case "左足首", "left ankle", "leftFoot" -> "leftFoot";
            case "右足首", "right ankle", "rightFoot" -> "rightFoot";
            default -> null;
        };
    }

    public static float[] quatToEuler(float[] quat) {
        float x = quat[0];
        float y = quat[1];
        float z = quat[2];
        float w = quat[3];
        float length = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        if (length < 1e-8F) {
            return new float[]{0.0F, 0.0F, 0.0F};
        }
        x /= length;
        y /= length;
        z /= length;
        w /= length;
        float sinrCosp = 2.0F * (w * x + y * z);
        float cosrCosp = 1.0F - 2.0F * (x * x + y * y);
        float rx = (float) Math.atan2(sinrCosp, cosrCosp);
        float sinp = 2.0F * (w * y - z * x);
        float ry = Math.abs(sinp) >= 1.0F ? (float) Math.copySign(Math.PI / 2.0, sinp)
                : (float) Math.asin(sinp);
        float sinyCosp = 2.0F * (w * z + x * y);
        float cosyCosp = 1.0F - 2.0F * (y * y + z * z);
        float rz = (float) Math.atan2(sinyCosp, cosyCosp);
        return new float[]{rx, ry, rz};
    }

    private static float[] slerp(float[] a, float[] b, float u) {
        double dot = (double) a[0] * b[0] + (double) a[1] * b[1] + (double) a[2] * b[2]
                + (double) a[3] * b[3];
        float[] b2 = b;
        if (dot < 0.0) {
            dot = -dot;
            b2 = new float[]{-b[0], -b[1], -b[2], -b[3]};
        }
        double t = Math.max(0.0, Math.min(1.0, u));
        if (dot > 0.9995) {
            return new float[]{
                    (float) (a[0] + (b2[0] - a[0]) * t),
                    (float) (a[1] + (b2[1] - a[1]) * t),
                    (float) (a[2] + (b2[2] - a[2]) * t),
                    (float) (a[3] + (b2[3] - a[3]) * t)};
        }
        double theta0 = Math.acos(Math.min(1.0, dot));
        double sinTheta0 = Math.sin(theta0);
        double s0 = Math.sin((1.0 - t) * theta0) / sinTheta0;
        double s1 = Math.sin(t * theta0) / sinTheta0;
        return new float[]{
                (float) (s0 * a[0] + s1 * b2[0]),
                (float) (s0 * a[1] + s1 * b2[1]),
                (float) (s0 * a[2] + s1 * b2[2]),
                (float) (s0 * a[3] + s1 * b2[3])};
    }

    private static long readCount(ByteBuffer buffer, String section) {
        if (buffer.remaining() < 4) {
            throw new IllegalArgumentException("VMD " + section + " count is truncated");
        }
        long count = buffer.getInt() & 0xffffffffL;
        if (count > MAX_RECORDS) {
            throw new IllegalArgumentException("VMD " + section + " count is unreasonable: " + count);
        }
        return count;
    }

    private static final Charset VMD_CHARSET = Charset.forName("MS932");

    private static String readFixedString(ByteBuffer buffer, int length) {
        byte[] bytes = new byte[length];
        buffer.get(bytes);
        int end = 0;
        while (end < bytes.length && bytes[end] != 0) {
            end++;
        }
        return new String(bytes, 0, end, VMD_CHARSET).trim();
    }

    private static String ascii(byte[] bytes) {
        int length = 0;
        while (length < bytes.length && bytes[length] != 0) {
            length++;
        }
        return new String(bytes, 0, length, StandardCharsets.UTF_8);
    }

    private static float clamp(float value, float min, float max) {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : 0.0F;
    }
}
