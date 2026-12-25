package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/**
 * Plays the take {@code name} from {@code start}. A start before zero skips the head of the take, and a start moved by
 * some hundredths of a second takes out the delay with which the performer heard the music.
 */
public record TakeCue(String name, double start, double duration) {
    public TakeCue {
        if (!ProjectStore.isValidName(name)) {
            throw new IllegalArgumentException("Invalid take name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        if (!Double.isFinite(start) || !Double.isFinite(duration) || duration < 0.0 || start + duration < 0.0) {
            throw new IllegalArgumentException("Take must end after the start of the film");
        }
    }

    public double end() {
        return start + duration;
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("name", name);
        object.addProperty("start", start);
        object.addProperty("duration", duration);
        return object;
    }

    public static TakeCue fromJson(JsonObject object) {
        return new TakeCue(CameraKeyframe.requiredString(object, "name"),
                CameraKeyframe.optionalNumber(object, "start", 0.0),
                CameraKeyframe.requiredNumber(object, "duration"));
    }
}
