package io.github.singlerr.boombox.client;

import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.RenderSettings;
import io.github.singlerr.boombox.cinematic.SubtitleCue;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * In-game preview overlay drawn while the HUD render state is extracted: aspect-ratio letterbox
 * bars, active subtitle/title cues and fade-to-black preview. Exports skip this overlay because
 * ffmpeg applies the same framing, subtitles and fades to the captured PNG frames.
 */
public final class BoomboxOverlay {
    private BoomboxOverlay() {
    }

    public static void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || graphics == null) {
            return;
        }
        CinematicController controller = BoomboxClient.controller();
        if (controller.isEditorPreviewActive()) {
            // Screen draws explicitly: HUD extraction can be suppressed by screens.
            return;
        }
        extractPreview(graphics, controller, client);
    }

    public static void extractEditorPreview(GuiGraphicsExtractor graphics) {
        CinematicController controller = BoomboxClient.controller();
        if (controller.isEditorPreviewActive()) {
            extractPreview(graphics, controller, Minecraft.getInstance());
        }
    }

    private static void extractPreview(GuiGraphicsExtractor graphics, CinematicController controller, Minecraft client) {
        if (controller.isExporting()) {
            return;
        }
        if (!controller.isPlaying() && !controller.isEditorPreviewActive()) {
            return;
        }
        Double time = controller.activeTime();
        if (time == null) {
            return;
        }
        CinematicProject project = controller.project();
        RenderSettings render = project.renderSettings();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        int left = 0;
        int top = 0;
        int right = width;
        int bottom = height;
        double targetRatio = 0;
        if (render.transformsFrame()) {
            int ew = render.effectiveWidth();
            int eh = render.effectiveHeight();
            if (ew > 0 && eh > 0) {
                targetRatio = ew / (double) eh;
            }
        }
        // Inscribe the final output frame inside the preview.
        if (targetRatio > 0 && targetRatio < width / (double) height) {
            left = Math.max(0, (int) Math.round((width - height * targetRatio) / 2));
            right = width - left;
            graphics.fill(0, 0, left, height, 0xFF000000);
            graphics.fill(right, 0, width, height, 0xFF000000);
        } else if (targetRatio > 0) {
            top = Math.max(0, (int) Math.round((height - width / targetRatio) / 2));
            bottom = height - top;
            graphics.fill(0, 0, width, top, 0xFF000000);
            graphics.fill(0, bottom, width, height, 0xFF000000);
        }
        drawSubtitles(graphics, client.font, project, time, left, top, right, bottom);
        if (!controller.isEditorPreviewActive() && render.hasFade()) {
            drawFade(graphics, render, project.duration(), time, width, height);
        }
        if (render.burnSubtitles()) {
            TitlePreview.draw(graphics, project.subtitles(), time, left, top, right - left, bottom - top);
        }
    }

    private static void drawSubtitles(GuiGraphicsExtractor graphics, Font font, CinematicProject project, double time,
            int left, int top, int right, int bottom) {
        int index = 0;
        int availableWidth = Math.max(20, right - left - 24);
        for (SubtitleCue cue : project.subtitles()) {
            if (cue.layout() != null || !cue.activeAt(time)) {
                continue;
            }
            String text = font.plainSubstrByWidth(cue.text(), availableWidth);
            int textWidth = font.width(text);
            int centerX = (left + right) / 2;
            int baseY;
            switch (cue.position()) {
                case TOP -> baseY = top + 24 + index * 14;
                case CENTER -> baseY = top + (bottom - top) / 2 + index * 14;
                case BOTTOM -> baseY = bottom - 30 - index * 14;
                default -> baseY = bottom - 30 - index * 14;
            }
            baseY = Math.max(top + 4, Math.min(bottom - 14, baseY));
            int boxLeft = centerX - textWidth / 2 - 4;
            int boxRight = centerX + textWidth / 2 + 4;
            graphics.fill(boxLeft, baseY - 3, boxRight, baseY + 11, 0xA0000000);
            int textColor = 0xFF000000 | cue.style().colorRgb();
            graphics.centeredText(font, text, centerX, baseY, textColor);
            index++;
        }
    }

    private static void drawFade(GuiGraphicsExtractor graphics, RenderSettings render, double duration, double time,
            int width, int height) {
        double alpha = 0.0;
        if (render.fadeIn() > 0.0 && time < render.fadeIn()) {
            alpha = Math.max(alpha, 1.0 - time / render.fadeIn());
        }
        if (render.fadeOut() > 0.0 && duration > 0.0 && time > duration - render.fadeOut()) {
            alpha = Math.max(alpha, (time - (duration - render.fadeOut())) / render.fadeOut());
        }
        alpha = Math.max(0.0, Math.min(1.0, alpha));
        if (alpha <= 0.001) {
            return;
        }
        int color = ((int) Math.round(alpha * 255.0) << 24);
        graphics.fill(0, 0, width, height, color);
    }
}
