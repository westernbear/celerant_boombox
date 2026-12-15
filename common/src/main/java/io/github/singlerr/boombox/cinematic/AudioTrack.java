package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/**
 * Audio bed stored as a path relative to {@code <gameDir>/boombox/audio}. The path is resolved and
 * containment-checked by {@link ProjectStore#resolveAudioPath}. {@code duration} is zero when the
 * format could not be inspected at add time.
 */
public record AudioTrack(String file, double startOffset, float volume, double duration) {
    public AudioTrack {
        if (file == null || file.isBlank()) {
            throw new IllegalArgumentException("Audio file is required");
        }
        if (file.length() > 256) {
            throw new IllegalArgumentException("Audio file path must be at most 256 characters");
        }
        if (!Double.isFinite(startOffset) || startOffset < 0.0) {
            throw new IllegalArgumentException("Audio start offset must be finite and >= 0");
        }
        if (!Float.isFinite(volume) || volume < 0.0F || volume > 2.0F) {
            throw new IllegalArgumentException("Audio volume must be within 0..2");
        }
        if (!Double.isFinite(duration) || duration < 0.0) {
            throw new IllegalArgumentException("Audio duration must be finite and >= 0");
        }
    }

    public AudioTrack(String file, double startOffset, float volume) {
        this(file, startOffset, volume, 0.0);
    }

    public AudioTrack withDuration(double value) {
        return new AudioTrack(file, startOffset, volume, value);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("file", file);
        object.addProperty("startOffset", startOffset);
        object.addProperty("volume", volume);
        if (duration > 0.0) {
            object.addProperty("duration", duration);
        }
        return object;
    }

    public static AudioTrack fromJson(JsonObject object) {
        return new AudioTrack(
                CameraKeyframe.requiredString(object, "file"),
                CameraKeyframe.optionalNumber(object, "startOffset", 0.0),
                (float) CameraKeyframe.optionalNumber(object, "volume", 1.0),
                CameraKeyframe.optionalNumber(object, "duration", 0.0));
    }
}
