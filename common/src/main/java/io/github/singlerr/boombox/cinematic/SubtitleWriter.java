package io.github.singlerr.boombox.cinematic;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Writes ASS subtitle files so ffmpeg can burn styled, Unicode-capable captions into exports. */
public final class SubtitleWriter {
    private SubtitleWriter() {
    }

    public static String toAss(CinematicProject project, int playResX, int playResY) {
        int width = playResX > 0 ? playResX : 1920;
        int height = playResY > 0 ? playResY : 1080;
        int fontSize = Math.max(18, Math.round(height * 0.048F));
        int margin = Math.max(16, Math.round(height * 0.055F));
        StringBuilder builder = new StringBuilder();
        builder.append("[Script Info]\n");
        builder.append("ScriptType: v4.00+\n");
        builder.append("PlayResX: ").append(width).append('\n');
        builder.append("PlayResY: ").append(height).append('\n');
        builder.append("WrapStyle: 0\n");
        builder.append("ScaledBorderAndShadow: yes\n\n");
        builder.append("[V4+ Styles]\n");
        builder.append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, ")
                .append("Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, ")
                .append("Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n");
        builder.append("Style: Default,Arial,").append(fontSize)
                .append(",&H00FFFFFF,&H000000FF,&H00000000,&H80000000,0,0,0,0,100,100,0,0,1,2,1,2,")
                .append(margin).append(',').append(margin).append(',').append(margin).append(",1\n");
        builder.append("Style: Title,Arial,").append(Math.round(fontSize * 1.35F))
                .append(",&H00FFFFFF,&H000000FF,&H00000000,&H80000000,1,0,0,0,100,100,0,0,1,3,1,8,")
                .append(margin).append(',').append(margin).append(',').append(margin).append(",1\n\n");
        builder.append("[Events]\n");
        builder.append("Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n");
        List<SubtitleCue> cues = project.subtitles();
        double from = project.renderSettings().rangeStart();
        double to = project.renderSettings().resolvedRangeEnd(project.duration());
        double speed = project.timeScale();
        int layer = 0;
        for (SubtitleCue cue : cues) {
            double start = (Math.max(from, cue.start()) - from) / speed;
            double end = (Math.min(to, cue.end()) - from) / speed;
            if (end <= start) {
                continue;
            }
            if (cue.layout() != null) {
                builder.append("Dialogue: ").append(++layer).append(',').append(assTime(start)).append(',')
                        .append(assTime(end)).append(",Default,,0,0,0,,")
                        .append(TitleGeometry.assDrawing(cue, width, height)).append('\n');
                continue;
            }
            String style = switch (cue.position()) {
                case BOTTOM -> "Default";
                case TOP -> "Title";
                case CENTER -> "Title";
            };
            int overrideAlignment = switch (cue.position()) {
                case BOTTOM -> 2;
                case TOP -> 8;
                case CENTER -> 5;
            };
            String text = "{\\an" + overrideAlignment + styleTags(cue, fontSize) + "}" + escapeAss(cue.text());
            builder.append("Dialogue: 0,").append(assTime(start)).append(',')
                    .append(assTime(end)).append(',').append(style).append(",,0,0,0,,")
                    .append(text).append('\n');
        }
        return builder.toString();
    }

    /** Per-cue ASS override tags; empty for the default style so existing scripts stay unchanged. */
    static String styleTags(SubtitleCue cue, int baseFontSize) {
        SubtitleCue.SubtitleStyle style = cue.style();
        if (style == null || style.isDefault()) {
            return "";
        }
        StringBuilder tags = new StringBuilder();
        if (!"Arial".equals(style.font())) {
            tags.append("\\fn").append(style.font());
        }
        int titleSize = Math.round(baseFontSize * 1.35F);
        int size = Math.round((cue.position() == SubtitleCue.SubtitlePosition.BOTTOM ? baseFontSize : titleSize)
                * style.scale());
        tags.append("\\fs").append(Math.max(8, size));
        int rgb = style.colorRgb();
        // ASS colours are BGR, not RGB.
        tags.append(String.format(Locale.ROOT, "\\c&H%02X%02X%02X&", rgb & 0xFF, (rgb >> 8) & 0xFF, (rgb >> 16) & 0xFF));
        tags.append(style.bold() ? "\\b1" : "\\b0");
        tags.append(style.italic() ? "\\i1" : "\\i0");
        if (style.fadeMs() > 0) {
            tags.append("\\fad(").append(style.fadeMs()).append(',').append(style.fadeMs()).append(')');
        }
        return tags.toString();
    }

    public static Path write(CinematicProject project, Path output, int playResX, int playResY) throws IOException {
        Path parent = output.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(output, toAss(project, playResX, playResY), StandardCharsets.UTF_8);
        return output;
    }

    static String assTime(double seconds) {
        long centis = Math.max(0L, Math.round(seconds * 100.0));
        long cs = centis % 100;
        long totalSeconds = centis / 100;
        long s = totalSeconds % 60;
        long totalMinutes = totalSeconds / 60;
        long m = totalMinutes % 60;
        long h = totalMinutes / 60;
        return String.format(Locale.ROOT, "%d:%02d:%02d.%02d", h, m, s, cs);
    }

    static String escapeAss(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String escaped = normalized.replace("\\", "\\\\").replace("{", "\\{").replace("}", "\\}");
        return escaped.replace("\n", "\\N");
    }
}
