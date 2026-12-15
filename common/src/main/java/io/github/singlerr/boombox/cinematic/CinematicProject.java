package io.github.singlerr.boombox.cinematic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.world.phys.Vec3;

/** A saved cinematic shot: camera path plus VRM expression keys and avatar metadata. */
public final class CinematicProject {
    public static final int MAX_KEYS = 10_000;
    public static final double DEFAULT_FPS = 60.0;
    public static final double MIN_FPS = 1.0;
    public static final double MAX_FPS = 240.0;

    private String name;
    private double fps = DEFAULT_FPS;
    private String avatarPath;
    private float avatarScale = 1.0F;
    private final List<CameraKeyframe> cameraKeys = new ArrayList<>();
    private final List<ExpressionKeyframe> expressionKeys = new ArrayList<>();

    public CinematicProject(String name) {
        this.name = name == null ? "" : name;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public double fps() {
        return fps;
    }

    public void setFps(double fps) {
        if (!Double.isFinite(fps) || fps < MIN_FPS || fps > MAX_FPS) {
            throw new IllegalArgumentException("fps must be within 1..240");
        }
        this.fps = fps;
    }

    public String avatarPath() {
        return avatarPath;
    }

    public float avatarScale() {
        return avatarScale;
    }

    public void setAvatarMetadata(String avatarPath, float avatarScale) {
        this.avatarPath = avatarPath;
        this.avatarScale = Float.isFinite(avatarScale) && avatarScale > 0.0F ? avatarScale : 1.0F;
    }

    public List<CameraKeyframe> cameraKeys() {
        return Collections.unmodifiableList(cameraKeys);
    }

    public List<ExpressionKeyframe> expressionKeys() {
        return Collections.unmodifiableList(expressionKeys);
    }

    public void addCameraKey(CameraKeyframe keyframe) {
        if (cameraKeys.size() >= MAX_KEYS) {
            throw new IllegalStateException("Too many camera keys");
        }
        cameraKeys.add(keyframe);
        cameraKeys.sort(Comparator.comparingDouble(CameraKeyframe::time));
    }

    public void addExpressionKey(ExpressionKeyframe keyframe) {
        if (expressionKeys.size() >= MAX_KEYS) {
            throw new IllegalStateException("Too many expression keys");
        }
        expressionKeys.add(keyframe);
        expressionKeys.sort(Comparator.comparingDouble(ExpressionKeyframe::time));
    }

    /** Replaces a camera key, keeps the list sorted by time, and returns its new index. */
    public int replaceCameraKey(int index, CameraKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Keyframe must not be null");
        }
        cameraKeys.set(index, keyframe);
        cameraKeys.sort(Comparator.comparingDouble(CameraKeyframe::time));
        for (int i = 0; i < cameraKeys.size(); i++) {
            if (cameraKeys.get(i) == keyframe) {
                return i;
            }
        }
        return index;
    }

    public CameraKeyframe removeCameraKey(int index) {
        return cameraKeys.remove(index);
    }

    /** Replaces an expression key, keeps the list sorted by time, and returns its new index. */
    public int replaceExpressionKey(int index, ExpressionKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Keyframe must not be null");
        }
        expressionKeys.set(index, keyframe);
        expressionKeys.sort(Comparator.comparingDouble(ExpressionKeyframe::time));
        for (int i = 0; i < expressionKeys.size(); i++) {
            if (expressionKeys.get(i) == keyframe) {
                return i;
            }
        }
        return index;
    }

    public ExpressionKeyframe removeExpressionKey(int index) {
        return expressionKeys.remove(index);
    }

    /** Last keyframe time of either track; zero when the project is empty. */
    public double duration() {
        double lastCamera = cameraKeys.isEmpty() ? 0.0 : cameraKeys.get(cameraKeys.size() - 1).time();
        double lastExpression = expressionKeys.isEmpty() ? 0.0 : expressionKeys.get(expressionKeys.size() - 1).time();
        return Math.max(lastCamera, lastExpression);
    }

    public Optional<CameraSample> sampleCamera(double time) {
        if (cameraKeys.isEmpty()) {
            return Optional.empty();
        }
        if (cameraKeys.size() == 1 || time <= cameraKeys.get(0).time()) {
            return Optional.of(cameraKeys.get(0).sample());
        }
        CameraKeyframe last = cameraKeys.get(cameraKeys.size() - 1);
        if (time >= last.time()) {
            return Optional.of(last.sample());
        }
        int index = 0;
        while (index + 1 < cameraKeys.size() && cameraKeys.get(index + 1).time() <= time) {
            index++;
        }
        CameraKeyframe a = cameraKeys.get(index);
        CameraKeyframe b = cameraKeys.get(index + 1);
        double span = b.time() - a.time();
        if (span <= 0.0) {
            return Optional.of(b.sample());
        }
        double u = a.easing().apply((time - a.time()) / span);
        double u2 = u * u;
        double u3 = u2 * u;
        double h00 = 2.0 * u3 - 3.0 * u2 + 1.0;
        double h10 = u3 - 2.0 * u2 + u;
        double h01 = -2.0 * u3 + 3.0 * u2;
        double h11 = u3 - u2;
        Vec3 pa = a.position();
        Vec3 pb = b.position();
        Vec3 ma = tangent(index).scale(span);
        Vec3 mb = tangent(index + 1).scale(span);
        double x = h00 * pa.x + h10 * ma.x + h01 * pb.x + h11 * mb.x;
        double y = h00 * pa.y + h10 * ma.y + h01 * pb.y + h11 * mb.y;
        double z = h00 * pa.z + h10 * ma.z + h01 * pb.z + h11 * mb.z;
        float yaw = wrapDegrees((float) (a.yaw() + wrapDegrees(b.yaw() - a.yaw()) * u));
        float pitch = lerp(a.pitch(), b.pitch(), u);
        float roll = lerp(a.roll(), b.roll(), u);
        float fov = lerp(a.fov(), b.fov(), u);
        return Optional.of(new CameraSample(x, y, z, yaw, pitch, roll, fov));
    }

    public Optional<ExpressionKeyframe> expressionAt(double time) {
        for (int i = expressionKeys.size() - 1; i >= 0; i--) {
            ExpressionKeyframe key = expressionKeys.get(i);
            if (key.time() <= time) {
                return Optional.of(key);
            }
        }
        return Optional.empty();
    }

    private Vec3 tangent(int index) {
        int last = cameraKeys.size() - 1;
        if (last <= 0) {
            return Vec3.ZERO;
        }
        if (index <= 0) {
            return slope(cameraKeys.get(0), cameraKeys.get(1));
        }
        if (index >= last) {
            return slope(cameraKeys.get(last - 1), cameraKeys.get(last));
        }
        CameraKeyframe previous = cameraKeys.get(index - 1);
        CameraKeyframe next = cameraKeys.get(index + 1);
        double span = next.time() - previous.time();
        if (span <= 0.0) {
            return Vec3.ZERO;
        }
        return next.position().subtract(previous.position()).scale(1.0 / span);
    }

    private static Vec3 slope(CameraKeyframe a, CameraKeyframe b) {
        double span = b.time() - a.time();
        if (span <= 0.0) {
            return Vec3.ZERO;
        }
        return b.position().subtract(a.position()).scale(1.0 / span);
    }

    private static float lerp(float a, float b, double u) {
        return (float) (a + (b - a) * u);
    }

    public static float wrapDegrees(float value) {
        float wrapped = value % 360.0F;
        if (wrapped >= 180.0F) {
            wrapped -= 360.0F;
        }
        if (wrapped < -180.0F) {
            wrapped += 360.0F;
        }
        return wrapped;
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("name", name);
        root.addProperty("fps", fps);
        if (avatarPath != null) {
            root.addProperty("avatarPath", avatarPath);
        }
        root.addProperty("avatarScale", avatarScale);
        JsonArray cameras = new JsonArray();
        for (CameraKeyframe key : cameraKeys) {
            cameras.add(key.toJson());
        }
        root.add("cameraKeys", cameras);
        JsonArray expressions = new JsonArray();
        for (ExpressionKeyframe key : expressionKeys) {
            expressions.add(key.toJson());
        }
        root.add("expressionKeys", expressions);
        return root;
    }

    public static CinematicProject fromJson(JsonObject root) {
        if (root == null) {
            throw new IllegalArgumentException("Project root must be an object");
        }
        CinematicProject project = new CinematicProject(
                CameraKeyframe.optionalString(root, "name", "untitled"));
        double fps = CameraKeyframe.optionalNumber(root, "fps", DEFAULT_FPS);
        project.setFps(Math.max(MIN_FPS, Math.min(MAX_FPS, fps)));
        String avatarPath = root.has("avatarPath") && !root.get("avatarPath").isJsonNull()
                ? CameraKeyframe.optionalString(root, "avatarPath", null)
                : null;
        project.setAvatarMetadata(avatarPath,
                (float) CameraKeyframe.optionalNumber(root, "avatarScale", 1.0));
        for (JsonElement element : optionalArray(root, "cameraKeys")) {
            project.addCameraKey(CameraKeyframe.fromJson(asObject(element, "cameraKeys")));
        }
        for (JsonElement element : optionalArray(root, "expressionKeys")) {
            project.addExpressionKey(ExpressionKeyframe.fromJson(asObject(element, "expressionKeys")));
        }
        return project;
    }

    private static JsonArray optionalArray(JsonObject root, String key) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return new JsonArray();
        }
        if (!root.get(key).isJsonArray()) {
            throw new IllegalArgumentException(key + " must be an array");
        }
        JsonArray array = root.getAsJsonArray(key);
        if (array.size() > MAX_KEYS) {
            throw new IllegalArgumentException(key + " exceeds " + MAX_KEYS + " entries");
        }
        return array;
    }

    private static JsonObject asObject(JsonElement element, String key) {
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException(key + " entries must be objects");
        }
        return element.getAsJsonObject();
    }
}
