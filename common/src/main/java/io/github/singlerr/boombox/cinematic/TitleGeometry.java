package io.github.singlerr.boombox.cinematic;

import java.awt.Font;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.Map;

/** Shapes Unicode once in Java's logical font; both renderers consume the same outlines.
 * Explicit outlines avoid font substitution and spacing differences in the ffmpeg installation. */
public final class TitleGeometry {
    private static final int EM = 100;
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

    private TitleGeometry() {
    }

    public static Shape outline(SubtitleCue cue, int width, int height) {
        TitleLayout layout = cue.layout();
        Font font = new Font(Font.SANS_SERIF, layout.face().equals("italic") ? Font.ITALIC : Font.PLAIN, EM)
                .deriveFont(Map.of(TextAttribute.TRACKING, (float) layout.tracking()));
        Path2D block = new Path2D.Double();
        double baseline = 0;
        for (String line : cue.text().lines().toList()) {
            if (!line.isEmpty()) {
                TextLayout shaped = new TextLayout(line, font, FRC);
                block.append(shaped.getOutline(AffineTransform.getTranslateInstance(
                        -shaped.getAdvance() / 2.0, baseline)), false);
            }
            baseline += font.getLineMetrics("Ag", FRC).getHeight();
        }
        Rectangle2D bounds = block.getBounds2D();
        AffineTransform placement = AffineTransform.getTranslateInstance(width * layout.x(), height * layout.y());
        double scale = height * layout.size() / EM;
        placement.scale(scale, scale);
        placement.translate(-bounds.getCenterX(), -bounds.getCenterY());
        return placement.createTransformedShape(block);
    }

    static String assDrawing(SubtitleCue cue, int width, int height) {
        Shape shape = outline(cue, width, height);
        // Top-left anchored drawings originate at their local drawing origin in libass.
        Rectangle2D bounds = shape.getBounds2D();
        int left = (int) Math.floor(bounds.getMinX());
        int top = (int) Math.floor(bounds.getMinY());
        StringBuilder text = new StringBuilder("{\\an7\\pos(").append(left).append(',').append(top)
                .append(")\\bord0\\shad0\\p4}");
        PathIterator it = shape.getPathIterator(null, 0.20);
        double[] point = new double[6];
        while (!it.isDone()) {
            int type = it.currentSegment(point);
            if (type != PathIterator.SEG_CLOSE) {
                // p4 is an eighth-pixel coordinate system. ASS closes each contour at the next move.
                text.append(type == PathIterator.SEG_MOVETO ? "m " : "l ")
                        .append(Math.round((point[0] - left) * 8)).append(' ')
                        .append(Math.round((point[1] - top) * 8)).append(' ');
            }
            it.next();
        }
        return text.append("{\\p0}").toString();
    }
}
