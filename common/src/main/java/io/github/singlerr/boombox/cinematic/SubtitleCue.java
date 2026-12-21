package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/** Timed subtitle/title cue shown in the preview overlay and burned into exports by ffmpeg. */
public record SubtitleCue(double start, double end, String text, SubtitlePosition position, TitleLayout layout,
        SubtitleStyle style) {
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
        if (style == null) {
            style = SubtitleStyle.DEFAULT;
        }
    }

    public SubtitleCue(double start, double end, String text, SubtitlePosition position, TitleLayout layout) {
        this(start, end, text, position, layout, SubtitleStyle.DEFAULT);
    }

    public SubtitleCue(double start, double end, String text, SubtitlePosition position, SubtitleStyle style) {
        this(start, end, text, position, null, style);
    }

    public SubtitleCue(double start, double end, String text, SubtitlePosition position) {
        this(start, end, text, position, null, SubtitleStyle.DEFAULT);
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
        if (!style.isDefault()) {
            object.add("style", style.toJson());
        }
        return object;
    }

    public static SubtitleCue fromJson(JsonObject object) {
        if (object.has("layout") && !object.get("layout").isJsonObject()) {
            throw new IllegalArgumentException("Title layout must be an object");
        }
        SubtitleStyle style = object.has("style") && object.get("style").isJsonObject()
                ? SubtitleStyle.fromJson(object.getAsJsonObject("style"))
                : SubtitleStyle.DEFAULT;
        return new SubtitleCue(
                CameraKeyframe.requiredNumber(object, "start"),
                CameraKeyframe.requiredNumber(object, "end"),
                CameraKeyframe.optionalString(object, "text", " "),
                SubtitlePosition.parse(CameraKeyframe.optionalString(object, "position", "bottom")),
                object.has("layout") ? TitleLayout.fromJson(object.getAsJsonObject("layout")) : null,
                style);
    }

    /**
     * Per-cue typography overrides for kinetic lyric/title cards: font family, size scale,
     * RGB colour, bold/italic and an ASS fade in/out in milliseconds. The default style keeps the
     * original Arial look and emits no override tags.
     */
    public record SubtitleStyle(String font, float scale, int colorRgb, boolean bold, boolean italic, int fadeMs) {
        public static final SubtitleStyle DEFAULT = new SubtitleStyle("Arial", 1.0F, 0xFFFFFF, false, false, 0);

        public SubtitleStyle {
            if (font == null || font.isBlank()) {
                font = "Arial";
            }
            font = font.trim();
            if (font.length() > 64 || font.contains(",") || font.contains("\n")) {
                throw new IllegalArgumentException("Subtitle font name is invalid");
            }
            if (!Float.isFinite(scale) || scale < 0.25F || scale > 4.0F) {
                throw new IllegalArgumentException("Subtitle scale must be within 0.25..4.0");
            }
            if (colorRgb < 0 || colorRgb > 0xFFFFFF) {
                throw new IllegalArgumentException("Subtitle colour must be 0x000000..0xFFFFFF");
            }
            if (fadeMs < 0 || fadeMs > 2000) {
                throw new IllegalArgumentException("Subtitle fade must be within 0..2000 ms");
            }
        }

        public boolean isDefault() {
            return "Arial".equals(font) && Math.abs(scale - 1.0F) < 1e-4F && colorRgb == 0xFFFFFF
                    && !bold && !italic && fadeMs == 0;
        }

        public JsonObject toJson() {
            JsonObject object = new JsonObject();
            object.addProperty("font", font);
            object.addProperty("scale", scale);
            object.addProperty("color", String.format(java.util.Locale.ROOT, "#%06X", colorRgb));
            if (bold) {
                object.addProperty("bold", true);
            }
            if (italic) {
                object.addProperty("italic", true);
            }
            if (fadeMs > 0) {
                object.addProperty("fade", fadeMs);
            }
            return object;
        }

        public static SubtitleStyle fromJson(JsonObject object) {
            String font = CameraKeyframe.optionalString(object, "font", "Arial");
            double scale = object.has("scale") ? CameraKeyframe.requiredNumber(object, "scale") : 1.0;
            int color = parseColor(CameraKeyframe.optionalString(object, "color", "#FFFFFF"));
            boolean bold = object.has("bold") && object.get("bold").getAsBoolean();
            boolean italic = object.has("italic") && object.get("italic").getAsBoolean();
            int fade = object.has("fade") ? (int) Math.round(CameraKeyframe.requiredNumber(object, "fade")) : 0;
            return new SubtitleStyle(font, (float) scale, color, bold, italic, fade);
        }

        private static int parseColor(String value) {
            String trimmed = value == null ? "" : value.trim();
            if (trimmed.startsWith("#")) {
                trimmed = trimmed.substring(1);
            }
            if (trimmed.startsWith("0x") || trimmed.startsWith("0X")) {
                trimmed = trimmed.substring(2);
            }
            try {
                return Integer.parseInt(trimmed, 16) & 0xFFFFFF;
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Subtitle colour must be #RRGGBB, got: " + value);
            }
        }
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
