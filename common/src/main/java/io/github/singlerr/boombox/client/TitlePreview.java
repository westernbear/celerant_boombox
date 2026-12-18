package io.github.singlerr.boombox.client;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.singlerr.boombox.cinematic.SubtitleCue;
import io.github.singlerr.boombox.cinematic.TitleGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** One preview texture, rebuilt only when active layers or viewport dimensions change. */
final class TitlePreview {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("celerant_boombox", "preview/titles");
    private static List<SubtitleCue> rendered = List.of();
    private static int rasterWidth;
    private static int rasterHeight;

    private TitlePreview() {
    }

    static void draw(GuiGraphicsExtractor graphics, List<SubtitleCue> cues, double time,
            int x, int y, int width, int height) {
        var active = cues.stream().filter(c -> c.layout() != null && c.activeAt(time)).toList();
        var client = Minecraft.getInstance();
        if (active.isEmpty()) {
            if (!rendered.isEmpty()) {
                client.getTextureManager().release(ID);
                rendered = List.of();
            }
            return;
        }
        double scale = Math.min(client.getWindow().getGuiScale(), 1536.0 / Math.max(width, height));
        int w = Math.max(1, (int) Math.round(width * scale));
        int h = Math.max(1, (int) Math.round(height * scale));
        if (w != rasterWidth || h != rasterHeight || !rendered.equals(active)) {
            BufferedImage bitmap = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D paint = bitmap.createGraphics();
            try {
                paint.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                paint.setColor(Color.WHITE);
                for (var cue : active) {
                    paint.fill(TitleGeometry.outline(cue, w, h));
                }
            } finally {
                paint.dispose();
            }
            NativeImage image = new NativeImage(w, h, false);
            int[] pixels = ((DataBufferInt) bitmap.getRaster().getDataBuffer()).getData();
            for (int iy = 0, i = 0; iy < h; iy++) {
                for (int ix = 0; ix < w; ix++, i++) {
                    image.setPixel(ix, iy, pixels[i]);
                }
            }
            // TextureManager.register closes the previous texture for this fixed ID.
            client.getTextureManager().register(ID, new DynamicTexture(() -> "Boombox titles", image));
            rasterWidth = w;
            rasterHeight = h;
            rendered = active;
        }
        graphics.blit(ID, x, y, x + width, y + height, 0, 1, 0, 1);
    }
}
