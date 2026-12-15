package io.github.singlerr.boombox.cinematic;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the ffmpeg command for a cinematic export: frame-rate conversion and temporal
 * supersampling (motion blur), aspect fit/crop, colour grade, vignette, grain, fades, subtitle
 * burn-in and optional audio muxing.
 */
public final class FfmpegCommandBuilder {
    private FfmpegCommandBuilder() {
    }

    public static List<String> build(CinematicProject project, double outputFps, Path framesDir, Path output,
            Path audioFile, boolean hasSubtitles) {
        RenderSettings render = project.renderSettings();
        int supersample = render.supersample();
        double captureFps = outputFps * supersample;
        double rangeStart = render.rangeStart();
        double rangeEnd = render.resolvedRangeEnd(project.duration());
        double timeScale = Math.max(CinematicProject.MIN_TIME_SCALE, Math.min(CinematicProject.MAX_TIME_SCALE,
                project.timeScale()));
        double clipDuration = Math.max(0.001, (rangeEnd - rangeStart) / timeScale);

        List<String> command = new ArrayList<>();
        command.add("ffmpeg");
        command.add("-y");
        command.add("-framerate");
        command.add(formatRate(captureFps));
        command.add("-i");
        command.add(framesDir.resolve("frame_%06d.png").toString());

        boolean audio = audioFile != null;
        if (audio) {
            double relativeStart = project.audioTrack().startOffset() - rangeStart;
            if (relativeStart > 0.0) {
                command.add("-itsoffset");
                command.add(formatNumber(relativeStart / timeScale));
            } else if (relativeStart < 0.0) {
                // The clip starts partway through the audio bed: seek the audio input.
                command.add("-ss");
                command.add(formatNumber(-relativeStart));
            }
            command.add("-i");
            command.add(audioFile.toString());
        }

        StringBuilder videoFilter = new StringBuilder();
        if (supersample > 1) {
            appendFilter(videoFilter, "tmix=frames=" + supersample + ":weights='"
                    + "1 ".repeat(supersample).trim() + "'");
            appendFilter(videoFilter, "select='eq(mod(n\\," + supersample + ")\\," + (supersample - 1) + ")'");
            appendFilter(videoFilter, "setpts=N/(" + formatRate(outputFps) + "*TB)");
        }
        int width = render.effectiveWidth();
        int height = render.effectiveHeight();
        if (width > 0 && height > 0) {
            if (render.fit() == RenderSettings.FitMode.CROP) {
                appendFilter(videoFilter, "scale=" + width + ":" + height
                        + ":force_original_aspect_ratio=increase");
                appendFilter(videoFilter, "crop=" + width + ":" + height);
            } else {
                appendFilter(videoFilter, "scale=" + width + ":" + height
                        + ":force_original_aspect_ratio=decrease");
                appendFilter(videoFilter, "pad=" + width + ":" + height + ":(ow-iw)/2:(oh-ih)/2:black");
            }
        }
        if (render.colorGraded()) {
            appendFilter(videoFilter, String.format(Locale.ROOT,
                    "eq=brightness=%.4f:contrast=%.4f:saturation=%.4f:gamma=%.4f",
                    render.brightness(), render.contrast(), render.saturation(), render.gamma()));
            if (render.vignette() > 0.0F) {
                appendFilter(videoFilter, "vignette=" + String.format(Locale.ROOT, "%.4f",
                        0.4 + render.vignette() * 1.6));
            }
            if (render.grain() > 0.0F) {
                appendFilter(videoFilter, String.format(Locale.ROOT, "noise=alls=%.2f:allf=t+u", render.grain()));
            }
        }
        if (render.fadeIn() > 0.0) {
            appendFilter(videoFilter, String.format(Locale.ROOT, "fade=t=in:st=0:d=%.3f",
                    Math.min(render.fadeIn(), clipDuration)));
        }
        if (render.fadeOut() > 0.0) {
            double fade = Math.min(render.fadeOut(), clipDuration);
            appendFilter(videoFilter, String.format(Locale.ROOT, "fade=t=out:st=%.3f:d=%.3f",
                    Math.max(0.0, clipDuration - fade), fade));
        }
        if (hasSubtitles && render.burnSubtitles() && !project.subtitles().isEmpty()) {
            // The exporter runs ffmpeg with the export root as working directory, so this stays
            // free of platform-specific path escaping.
            appendFilter(videoFilter, "subtitles=captions.ass");
        }
        if (videoFilter.length() > 0) {
            command.add("-vf");
            command.add(videoFilter.toString());
        }
        if (supersample > 1) {
            command.add("-r");
            command.add(formatRate(outputFps));
        }
        command.add("-c:v");
        command.add("libx264");
        command.add("-preset");
        command.add(render.preset());
        command.add("-crf");
        command.add(Integer.toString(render.crf()));
        command.add("-pix_fmt");
        command.add("yuv420p");

        if (audio) {
            float volume = project.audioTrack().volume();
            List<String> audioFilters = new ArrayList<>();
            if (Math.abs(volume - 1.0F) > 1e-4F) {
                audioFilters.add(String.format(Locale.ROOT, "volume=%.3f", volume));
            }
            if (Math.abs(timeScale - 1.0) > 1e-4) {
                audioFilters.add(atempoChain(timeScale));
            }
            if (!audioFilters.isEmpty()) {
                command.add("-af");
                command.add(String.join(",", audioFilters));
            }
            command.add("-c:a");
            command.add("aac");
            command.add("-b:a");
            command.add("192k");
            command.add("-t");
            command.add(String.format(Locale.ROOT, "%.3f", clipDuration));
            command.add("-shortest");
        }
        command.add(output.toString());
        return command;
    }

    /** ffmpeg atempo only accepts 0.5..2.0 per instance, so larger speed changes chain filters. */
    static String atempoChain(double speed) {
        double remaining = Math.max(0.01, speed);
        List<String> parts = new ArrayList<>();
        while (remaining < 0.5 - 1e-9) {
            parts.add("atempo=0.500");
            remaining /= 0.5;
        }
        while (remaining > 2.0 + 1e-9) {
            parts.add("atempo=2.000");
            remaining /= 2.0;
        }
        parts.add(String.format(Locale.ROOT, "atempo=%.3f", remaining));
        return String.join(",", parts);
    }

    private static void appendFilter(StringBuilder builder, String filter) {
        if (builder.length() > 0) {
            builder.append(',');
        }
        builder.append(filter);
    }

    static String formatRate(double rate) {
        return rate == Math.rint(rate)
                ? Long.toString((long) rate)
                : String.format(Locale.ROOT, "%.3f", rate);
    }

    private static String formatNumber(double value) {
        return value == Math.rint(value)
                ? Long.toString((long) value)
                : String.format(Locale.ROOT, "%.3f", value);
    }
}
