package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/**
 * Nested timeline sequence: another cinematic project placed at {@code start} on the parent
 * timeline and played at {@code speed}. Nested camera, expression, pose and focus tracks are
 * sampled with the time remapping. Sequences can nest up to {@link CinematicProject#MAX_NESTING_DEPTH}
 * levels deep.
 */
public final class Subsequence {
    private final String name;
    private final double start;
    private final double speed;
    private final boolean camera;
    private final CinematicProject project;

    public Subsequence(String name, double start, double speed, boolean camera, CinematicProject project) {
        if (name == null || name.isBlank() || name.length() > 64) {
            throw new IllegalArgumentException("Subsequence name must be 1-64 characters");
        }
        if (!Double.isFinite(start) || start < 0.0) {
            throw new IllegalArgumentException("Subsequence start must be finite and >= 0");
        }
        if (!Double.isFinite(speed) || speed < 0.1 || speed > 4.0) {
            throw new IllegalArgumentException("Subsequence speed must be within 0.1..4.0");
        }
        if (project == null) {
            throw new IllegalArgumentException("Subsequence project must not be null");
        }
        this.name = name;
        this.start = start;
        this.speed = speed;
        this.camera = camera;
        this.project = project;
    }

    public String name() {
        return name;
    }

    public double start() {
        return start;
    }

    public double speed() {
        return speed;
    }

    public boolean camera() {
        return camera;
    }

    public CinematicProject project() {
        return project;
    }

    public double duration() {
        return project.duration() / speed;
    }

    public double endTime() {
        return start + duration();
    }

    public boolean activeAt(double time) {
        return time >= start - 1e-9 && time <= endTime() + 1e-9;
    }

    public double localTime(double time) {
        return (time - start) * speed;
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("name", name);
        object.addProperty("start", start);
        object.addProperty("speed", speed);
        object.addProperty("camera", camera);
        object.add("project", project.toJson());
        return object;
    }

    public static Subsequence fromJson(JsonObject object, int depth) {
        JsonObject child = object.has("project") && object.get("project").isJsonObject()
                ? object.getAsJsonObject("project") : new JsonObject();
        return new Subsequence(
                CameraKeyframe.optionalString(object, "name", "sequence"),
                CameraKeyframe.optionalNumber(object, "start", 0.0),
                CameraKeyframe.optionalNumber(object, "speed", 1.0),
                CameraKeyframe.optionalBoolean(object, "camera", true),
                CinematicProject.fromJson(child, depth + 1));
    }
}
