package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

class BeatEffectsTest {
    @Test
    void aHitStartsAtFullStrengthAndIsGoneAfterItsDecay() {
        HitKeyframe zoom = new HitKeyframe(2.0, HitKeyframe.Kind.ZOOM, 0.1F, 0.2);
        assertEquals(0.0F, zoom.at(1.99));
        assertEquals(0.1F, zoom.at(2.0), 1e-6F);
        assertEquals(0.025F, zoom.at(2.1), 1e-6F);
        assertEquals(0.0F, zoom.at(2.2));
        // The frame of a beat that does not fit a double exactly still belongs to the beat.
        assertEquals(0.1F, zoom.at(1.9999), 1e-6F);

        HitKeyframe invert = new HitKeyframe(1.0, HitKeyframe.Kind.INVERT);
        assertEquals(1.0F, invert.at(1.06), "a negative stays whole until it ends");
        assertEquals(0.0F, invert.at(1.08));
    }

    @Test
    void theStrongestHitOfAKindWins() {
        CinematicProject project = new CinematicProject("beat");
        project.addHit(new HitKeyframe(1.0, HitKeyframe.Kind.ZOOM, 0.1F, 1.0));
        project.addHit(new HitKeyframe(1.5, HitKeyframe.Kind.ZOOM, 0.05F, 1.0));
        project.addHit(new HitKeyframe(1.0, HitKeyframe.Kind.FLASH, 1.0F, 0.1));
        assertEquals(0.05F, project.hitAt(HitKeyframe.Kind.ZOOM, 1.5), 1e-6F);
        assertEquals(0.0F, project.hitAt(HitKeyframe.Kind.FLASH, 1.5));
        assertEquals(0.0F, project.hitAt(HitKeyframe.Kind.SHAKE, 1.0));
    }

    @Test
    void worldSpeedBlendsBetweenKeys() {
        CinematicProject project = new CinematicProject("speed");
        assertEquals(1.0, project.worldSpeedAt(3.0));
        project.addSpeedKey(new SpeedKeyframe(4.0, 0.2));
        project.addSpeedKey(new SpeedKeyframe(2.0, 1.0));
        assertEquals(1.0, project.worldSpeedAt(1.0), 1e-9);
        assertEquals(0.6, project.worldSpeedAt(3.0), 1e-9);
        assertEquals(0.2, project.worldSpeedAt(9.0), 1e-9);
        // Two keys at one time make a jump.
        project.addSpeedKey(new SpeedKeyframe(6.0, 0.2));
        project.addSpeedKey(new SpeedKeyframe(6.0, 2.0));
        assertEquals(0.2, project.worldSpeedAt(5.999), 1e-9);
        assertEquals(2.0, project.worldSpeedAt(6.0), 1e-9);
    }

    @Test
    void hitsAndSpeedSurviveTheProjectFile() {
        CinematicProject project = new CinematicProject("beat");
        project.addHit(new HitKeyframe(1.25, HitKeyframe.Kind.SPLIT, 0.75F, 0.5));
        project.addSpeedKey(new SpeedKeyframe(2.0, 0.0));
        project.renderSettings().setKeepFrames(false);
        CinematicProject read = CinematicProject.fromJson(project.toJson());
        assertEquals(project.hits(), read.hits());
        assertEquals(project.speedKeys(), read.speedKeys());
        assertFalse(read.renderSettings().keepFrames());

        JsonObject shorthand = new JsonObject();
        shorthand.addProperty("time", 1.0);
        shorthand.addProperty("kind", "Flash");
        assertEquals(new HitKeyframe(1.0, HitKeyframe.Kind.FLASH), HitKeyframe.fromJson(shorthand));
        assertTrue(CinematicProject.fromJson(new CinematicProject("old").toJson()).renderSettings().keepFrames());
    }

    @Test
    void badValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> HitKeyframe.Kind.parse("boom"));
        assertThrows(IllegalArgumentException.class, () -> new HitKeyframe(0.0, HitKeyframe.Kind.ZOOM, 0.0F, 1.0));
        assertThrows(IllegalArgumentException.class, () -> new HitKeyframe(-1.0, HitKeyframe.Kind.ZOOM));
        assertThrows(IllegalArgumentException.class, () -> new SpeedKeyframe(0.0, 5.0));
        assertThrows(IllegalArgumentException.class, () -> new SpeedKeyframe(Double.NaN, 1.0));
    }

    @Test
    void anExportHandsOutExactlyTheTimeOfTheFilm() {
        FilmClock clock = new FilmClock();
        long total = 0L;
        for (int frame = 0; frame < 120; frame++) {
            long step = clock.export(1.0 / 120.0, 1.0, 5_000L);
            assertTrue(step == 8L || step == 9L, "a 120 fps picture is 8.33 ms long, got " + step);
            total += step;
        }
        assertEquals(1000L, total, 1L);
        assertEquals(1_000_005_000L, clock.shaderNanos(), 10L);
        assertEquals(0L, clock.export(1.0 / 120.0, 0.0, 0L), "a frozen world gets no time");
    }

    @Test
    void aPreviewFollowsTheWallClockAtTheWorldSpeed() {
        FilmClock clock = new FilmClock();
        assertEquals(0L, clock.preview(1_000L, 0.5, 0L), "the first picture only starts the clock");
        assertEquals(50L, clock.preview(1_100L, 0.5, 0L));
        assertEquals(200L, clock.preview(1_200L, 2.0, 0L));
        clock.stop();
        assertFalse(clock.running());
        assertEquals(0L, clock.preview(9_000L, 1.0, 0L), "time spent outside a preview does not count");
    }
}
