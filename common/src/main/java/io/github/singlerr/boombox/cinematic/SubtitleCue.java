package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/** Timed subtitle/title cue shown in the preview overlay and burned into exports by ffmpeg. */
public record SubtitleCue(double start, double end, String text, SubtitlePosition position, TitleLayout layout) {
    public SubtitleCue {
        if (!Double.isFinite(start) || start < 0.0) {
            throw new IllegalArgumentException("Subtitle start must be finite and >= 0");
        }
        if (!Double.isFinite(end) || end <= start) {
            throw new IllegalArgumentException("Subtitle end must be greater than start");
        }
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Subtitle text is required");
        }
        if (text.length() > 500) {
            throw new IllegalArgumentException("Subtitle text must be at most 500 characters");
        }
        if (position == null) {
            position = SubtitlePosition.BOTTOM;
        }
    }

    public SubtitleCue(double start, double end, String text, SubtitlePosition position) {
        this(start, end, text, position, null);
    }

    public SubtitleCue(double start, double end, String text) {
        this(start, end, text, SubtitlePosition.BOTTOM);
    }

    public boolean activeAt(double time) {
        return time >= start && (layout == null ? time <= end : time < end);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("start", start);
        object.addProperty("end", end);
        object.addProperty("text", text);
        if (position != SubtitlePosition.BOTTOM) {
            object.addProperty("position", position.name().toLowerCase(java.util.Locale.ROOT));
        }
        if (layout != null) {
            object.add("layout", layout.toJson());
        }
        return object;
    }

    public static SubtitleCue fromJson(JsonObject object) {
        if (object.has("layout") && !object.get("layout").isJsonObject()) {
            throw new IllegalArgumentException("Title layout must be an object");
        }
        return new SubtitleCue(
                CameraKeyframe.requiredNumber(object, "start"),
                CameraKeyframe.requiredNumber(object, "end"),
                CameraKeyframe.optionalString(object, "text", " "),
                SubtitlePosition.parse(CameraKeyframe.optionalString(object, "position", "bottom")),
                object.has("layout") ? TitleLayout.fromJson(object.getAsJsonObject("layout")) : null);
    }

    public enum SubtitlePosition {
        BOTTOM,
        TOP,
        CENTER;

        public static SubtitlePosition parse(String value) {
            if (value == null) {
                return BOTTOM;
            }
            String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
            for (SubtitlePosition position : values()) {
                if (position.name().equals(normalized)) {
                    return position;
                }
            }
            return BOTTOM;
        }
    }
}
