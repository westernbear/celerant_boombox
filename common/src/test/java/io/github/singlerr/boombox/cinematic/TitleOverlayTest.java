package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Rectangle2D;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class TitleOverlayTest {
    private static SubtitleCue cue(String text, String x) {
        return SubtitleCue.fromJson(JsonParser.parseString("""
            {"start":2,"end":4,"text":"%s","layout":{"x":%s,"y":0.4,"size":0.1,"tracking":0.12,"face":"italic"}}
            """.formatted(text, x)).getAsJsonObject());
    }

    @Test void positionedLayoutRoundTripsWithoutChangingOldCaptions() {
        var cue = cue("MAGIC", "0.2");
        assertTrue(cue.toJson().has("layout"));
        assertEquals("italic", cue.toJson().getAsJsonObject("layout").get("face").getAsString());
        assertEquals(cue, SubtitleCue.fromJson(cue.toJson()));
        assertFalse(new SubtitleCue(2, 4, "legacy").toJson().has("layout"));
        assertFalse(cue.activeAt(4), "titles end on the cut");
    }

    @Test void invalidLayoutIsNotSilentlyDropped() {
        assertThrows(IllegalArgumentException.class, () -> cue("x", "1.1"));
    }

    @Test void sizeTrackingAndAnchorApplyIndependently() {
        Rectangle2D base = bounds(0.1, 0.0, 0.25);
        Rectangle2D tracked = bounds(0.1, 0.2, 0.25);
        Rectangle2D bigger = bounds(0.2, 0.0, 0.75);
        assertEquals(160, base.getCenterX(), 0.001);
        assertEquals(144, base.getCenterY(), 0.001);
        assertEquals(480, bigger.getCenterX(), 0.001);
        assertEquals(base.getHeight() * 2, bigger.getHeight(), 0.001);
        assertTrue(tracked.getWidth() > base.getWidth());
        assertEquals(base.getCenterX(), tracked.getCenterX(), 0.001);
    }

    private Rectangle2D bounds(double size, double tracking, double x) {
        var cue = new SubtitleCue(0, 1, "WIDE", null, new TitleLayout(x, 0.4, size, tracking, "plain"));
        return TitleGeometry.outline(cue, 640, 360).getBounds2D();
    }

    @Test void overlappingTitlesUseSeparateExplicitGeometryAndOutputClock() {
        var project = new CinematicProject("layers");
        project.addSubtitle(cue("MAGIC", "0.2"));
        project.addSubtitle(cue("Ⅱ", "0.8"));
        project.renderSettings().setRange(1, 4);
        project.setTimeScale(2);
        var lines = SubtitleWriter.toAss(project, 640, 360).lines().filter(s -> s.startsWith("Dialogue:")).toList();
        assertEquals(2, lines.size());
        assertTrue(lines.stream().allMatch(s -> s.contains(",0:00:00.50,0:00:01.50,") && s.contains("\\pos(") && s.contains("\\p4")), lines.toString());
        assertNotEquals(lines.get(0), lines.get(1));
    }
}
