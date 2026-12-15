package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class CinematicStudioTest {
    private static CameraKeyframe key(double time, double x, double y, double z,
            float yaw, float pitch, float roll, float fov, Easing easing) {
        return new CameraKeyframe(time, x, y, z, yaw, pitch, roll, fov, easing);
    }

    @Test
    void extraEasingCurvesStableAtEndpoints() {
        for (Easing easing : Easing.values()) {
            assertEquals(easing == Easing.STEP ? 0.0 : 0.0, easing.apply(0.0), 1e-9);
            assertEquals(easing == Easing.STEP ? 0.0 : 1.0, easing.apply(1.0), 1e-9);
            assertEquals(0.0, easing.apply(-5.0), 1e-9);
            assertEquals(easing == Easing.STEP ? 0.0 : 1.0, easing.apply(5.0), 1e-9);
        }
        assertEquals(0.5, Easing.SINE_IN_OUT.apply(0.5), 1e-9);
        assertEquals(0.5, Easing.EXPO_IN_OUT.apply(0.5), 1e-9);
        assertEquals(1.0, Easing.BACK_OUT.apply(1.0), 1e-9);
        assertEquals(1.0, Easing.BOUNCE_OUT.apply(1.0), 1e-9);
        assertEquals(1.0, Easing.ELASTIC_OUT.apply(1.0), 1e-9);
        assertEquals(Easing.BACK_OUT, Easing.parse("back_out", Easing.LINEAR));
        assertEquals(Easing.BOUNCE_OUT, Easing.parse("bounce-out", Easing.LINEAR));
    }

    @Test
    void multiCameraShotsHardCutAndBlend() {
        CinematicProject project = new CinematicProject("multi");
        project.addCameraKey(key(0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(5, 10, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCamera("close");
        project.addCameraKey("close", key(0, 100, 0, 0, 30, 0, 0, 50, Easing.LINEAR));
        project.addCameraKey("close", key(5, 100, 0, 0, 30, 0, 0, 50, Easing.LINEAR));

        project.addShot(new Shot("main", 0.0, 2.0, 0.0));
        project.addShot(new Shot("close", 2.0, 4.0, 1.0, Easing.LINEAR));

        assertEquals(2.0, project.shots().get(0).end(), 0.0);
        assertEquals(0, project.activeShotIndex(1.5));
        assertEquals(1, project.activeShotIndex(2.5));
        assertEquals(0, project.activeShotIndex(0.0));

        // Shot 1 follows the main camera.
        assertEquals(3.0, project.sampleCamera(1.5).orElseThrow().x(), 1e-6);
        // Shot 2 blends from main to close over [2.0, 3.0].
        assertEquals(4.0, project.sampleCamera(2.0).orElseThrow().x(), 1e-6);
        CameraSample halfway = project.sampleCamera(2.5).orElseThrow();
        assertEquals(52.5, halfway.x(), 1e-6);
        assertEquals(15.0F, halfway.yaw(), 1e-4);
        assertEquals(60.0F, halfway.fov(), 1e-4);
        assertEquals(100.0, project.sampleCamera(3.0).orElseThrow().x(), 1e-6);
        assertEquals(30.0F, project.sampleCamera(3.5).orElseThrow().yaw(), 1e-4);
        assertEquals(5.0, project.duration(), 0.0, "extra camera tracks contribute to project duration");

        // Reject bad shots and camera removal while a shot references it.
        assertThrows(IllegalArgumentException.class, () -> project.addShot(new Shot("missing", 0, 1, 0)));
        assertThrows(IllegalArgumentException.class, () -> project.addShot(new Shot("main", 2, 1, 0)));
        assertThrows(IllegalStateException.class, () -> project.removeCamera("close"));
        project.clearShots();
        assertEquals("close", project.removeCamera("close").name());
    }

    @Test
    void hardCutDoesNotBlend() {
        CinematicProject project = new CinematicProject("cut");
        project.addCameraKey(key(0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(2, 2, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCamera("b");
        project.addCameraKey("b", key(0, 50, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addShot(new Shot("main", 0, 1, 0));
        project.addShot(new Shot("b", 1, 2, 0));
        assertEquals(1.0, project.sampleCamera(1.0 - 1e-6).orElseThrow().x(), 1e-4);
        assertEquals(50.0, project.sampleCamera(1.0).orElseThrow().x(), 1e-6);
    }

    @Test
    void followLookAtAndShakeModifiers() {
        CinematicProject project = new CinematicProject("rig");
        project.addCameraKey(key(0, 10, 10, 0, 0, 0, 0, 70, Easing.LINEAR));
        CameraModifiers modifiers = project.mainCamera().modifiers();
        PlayerAnchor anchor = new PlayerAnchor(0, 64, 0);

        modifiers.setFollow(true, 0, 0, -5, 1.0F);
        assertEquals(10.0, project.sampleCamera(1.0).orElseThrow().x(), 1e-6, "no anchor means no follow");
        CameraSample followed = project.sampleCamera(1.0, anchor).orElseThrow();
        assertEquals(10.0, followed.x(), 1e-6);
        assertEquals(74.0, followed.y(), 1e-6);
        assertEquals(-5.0, followed.z(), 1e-6);

        modifiers.setFollow(true, 0, 0, -5, 0.5F);
        assertEquals(42.0, project.sampleCamera(1.0, anchor).orElseThrow().y(), 1e-6);

        modifiers.setFollow(false, 0, 0, 0, 1.0F);
        modifiers.setLookAt(true, 0, 0, 0, 1.0F);
        CameraSample looked = project.sampleCamera(1.0, new PlayerAnchor(0, 10, 0)).orElseThrow();
        assertEquals(90.0F, looked.yaw(), 1e-3);
        assertEquals(0.0F, looked.pitch(), 1e-3);
        modifiers.setLookAt(true, 0, 0, 0, 0.5F);
        assertEquals(45.0F, project.sampleCamera(1.0, new PlayerAnchor(0, 10, 0)).orElseThrow().yaw(), 1e-3);

        modifiers.setLookAt(false, 0, 1.6, 0, 1.0F);
        modifiers.setShake(ShakeSettings.handheld(0.4F, 4.0F, 1.5F, 7));
        CameraSample shakenA = project.sampleCamera(0.37, anchor).orElseThrow();
        CameraSample shakenB = project.sampleCamera(0.37, anchor).orElseThrow();
        CameraSample base = project.mainCamera().keys().get(0).sample();
        assertEquals(shakenA, shakenB, "shake must be deterministic");
        assertNotEquals(base.x(), shakenA.x(), "shake should perturb position");
        assertNotEquals(base.yaw(), shakenA.yaw(), "shake should perturb yaw");

        modifiers.setShake(ShakeSettings.impact(0.4F, 4.0F, 1.5F, 7));
        CameraSample atStart = project.mainCamera().sample(1.0, null, 0.0).orElseThrow();
        CameraSample later = project.mainCamera().sample(1.0, null, 2.0).orElseThrow();
        CameraSample keyed = project.mainCamera().keys().get(0).sample();
        assertTrue(Math.abs(atStart.y() - keyed.y()) > Math.abs(later.y() - keyed.y()));
        assertTrue(modifiers.toJson().has("shake"));
        CameraModifiers restored = CameraModifiers.fromJson(modifiers.toJson());
        assertEquals(modifiers.shake(), restored.shake());
        modifiers.clear();
        assertTrue(modifiers.isDefault());
        assertTrue(modifiers.toJson().entrySet().isEmpty());
    }

    @Test
    void layeredExpressionsBlendTimedKeysWithLegacyBaseline() {
        CinematicProject project = new CinematicProject("expressions");
        project.addExpressionKey(new ExpressionKeyframe(0.0, "happy", 0.8F));
        project.addExpressionKey(new ExpressionKeyframe(0.5, "aa", 0.6F, 0.2, 0.02, 0.05));
        project.addExpressionKey(new ExpressionKeyframe(0.5, "blink", 1.0F, 0.3, 0.05, 0.1));

        ExpressionState before = project.expressionStateAt(0.25);
        assertEquals(Map.of("happy", 0.8F), before.values());
        assertEquals("happy", before.dominantName());

        ExpressionState mid = project.expressionStateAt(0.75);
        assertEquals(2, mid.values().size(), "aa has ended; blink is fading out while happy remains");
        assertEquals(0.8F, mid.values().get("happy"), 1e-4F);
        assertEquals(0.5F, mid.values().get("blink"), 1e-3F);
        assertFalse(mid.values().containsKey("aa"));
        assertEquals("happy", mid.dominantName());
        assertEquals(0.8F, mid.dominantWeight(), 1e-4F);

        ExpressionState full = project.expressionStateAt(0.6);
        assertEquals("blink", full.dominantName());
        assertEquals(1.0F, full.dominantWeight(), 1e-4F);
        assertEquals(0.6F, full.values().get("aa"), 1e-3F);
        assertTrue(full.key().contains("blink"));

        ExpressionState after = project.expressionStateAt(0.9);
        assertEquals(Map.of("happy", 0.8F), after.values());

        // Legacy latest-key-wins still holds for expressionAt and clears.
        project.addExpressionKey(new ExpressionKeyframe(1.0, "", 0.0F));
        assertTrue(project.expressionStateAt(1.2).isEmpty());
        assertEquals("", project.expressionAt(1.2).orElseThrow().name());
        assertEquals(1.0, project.duration(), 1e-6);
        CinematicProject timedOnly = new CinematicProject("timed");
        timedOnly.addExpressionKey(new ExpressionKeyframe(0.5, "aa", 0.5F, 0.4, 0.0, 0.0));
        assertEquals(0.9, timedOnly.duration(), 1e-6, "timed keys extend duration");
        assertThrows(IllegalArgumentException.class,
                () -> new ExpressionKeyframe(0, "happy", 1.0F, -1.0, 0.0, 0.0));
    }

    @Test
    void jsonRoundTripKeepsStudioTracks() {
        CinematicProject project = new CinematicProject("studio");
        project.setFps(30);
        project.addCameraKey(key(0, 0, 64, 0, 0, 0, 0, 70, Easing.EASE_IN_OUT));
        project.addCameraKey(key(3, 4, 66, 0, 45, 10, 5, 80, Easing.SINE_IN_OUT));
        project.mainCamera().modifiers().setLookAt(true, 0, 1.6, 0, 0.75F);
        project.addCamera("orbit");
        project.addCameraKey("orbit", key(0, 5, 65, 5, 20, 0, 0, 60, Easing.LINEAR));
        project.addCameraKey("orbit", key(3, 6, 65, 6, 30, 0, 0, 60, Easing.BACK_OUT));
        project.camera("orbit").modifiers().setShake(ShakeSettings.handheld(0.1F, 1.5F, 2.0F, 3));
        project.addShot(new Shot("main", 0, 1.5, 0));
        project.addShot(new Shot("orbit", 1.5, 3.0, 0.5, Easing.EASE_OUT));
        project.addExpressionKey(new ExpressionKeyframe(0.5, "happy", 0.8F, 1.2, 0.2, 0.3));
        project.addSubtitle(new SubtitleCue(0.2, 1.6, "Hello VRM", SubtitleCue.SubtitlePosition.TOP));
        project.addMarker(new Marker(1.0, "beat", "Action!"));
        project.setAudioTrack(new AudioTrack("bgm/track.wav", 0.5, 1.2F, 12.0));
        project.renderSettings().setAspect(RenderSettings.OutputAspect.VERTICAL_9_16);
        project.renderSettings().setFit(RenderSettings.FitMode.CROP);
        project.renderSettings().setSize(1080, 1920);
        project.renderSettings().setSupersample(3);
        project.renderSettings().setGrade(0.1F, 1.2F, 1.3F, 0.9F, 0.4F, 12.0F);
        project.renderSettings().setFade(0.5, 1.0);
        project.renderSettings().setRange(0.5, 2.5);
        project.renderSettings().setBurnSubtitles(false);

        JsonObject json = JsonParser.parseString(project.toJson().toString()).getAsJsonObject();
        CinematicProject copy = CinematicProject.fromJson(json);
        assertEquals("studio", copy.name());
        assertEquals(2, copy.cameras().size());
        assertEquals(2, copy.camera("orbit").keys().size());
        assertEquals(Easing.BACK_OUT, copy.camera("orbit").keys().get(1).easing());
        assertEquals(0.75F, copy.mainCamera().modifiers().lookAtWeight(), 1e-6F);
        assertEquals(ShakeSettings.handheld(0.1F, 1.5F, 2.0F, 3), copy.camera("orbit").modifiers().shake());
        assertEquals(2, copy.shots().size());
        assertEquals(0.5, copy.shots().get(1).blendIn(), 0.0);
        assertEquals(Easing.EASE_OUT, copy.shots().get(1).blendEasing());
        assertEquals(1.2, copy.expressionKeys().get(0).duration(), 0.0);
        assertEquals(0.3, copy.expressionKeys().get(0).fadeOut(), 0.0);
        assertEquals("Hello VRM", copy.subtitles().get(0).text());
        assertEquals(SubtitleCue.SubtitlePosition.TOP, copy.subtitles().get(0).position());
        assertEquals("Action!", copy.markers().get(0).message());
        assertEquals("bgm/track.wav", copy.audioTrack().file());
        assertEquals(12.0, copy.audioTrack().duration(), 0.0);
        assertEquals(RenderSettings.OutputAspect.VERTICAL_9_16, copy.renderSettings().aspect());
        assertEquals(RenderSettings.FitMode.CROP, copy.renderSettings().fit());
        assertEquals(3, copy.renderSettings().supersample());
        assertEquals(0.4F, copy.renderSettings().vignette(), 1e-6F);
        assertEquals(0.5, copy.renderSettings().fadeIn(), 0.0);
        assertEquals(2.5, copy.renderSettings().rangeEnd(), 0.0);
        assertFalse(copy.renderSettings().burnSubtitles());
        assertEquals(3.0, copy.duration(), 0.0);

        // Old project JSON still loads with studio defaults.
        JsonObject legacy = JsonParser.parseString("""
                {"name":"legacy","cameraKeys":[{"time":0,"x":0,"y":0,"z":0,"yaw":0,"pitch":0}],
                 "expressionKeys":[{"time":1,"name":"happy","weight":1}]}
                """).getAsJsonObject();
        CinematicProject old = CinematicProject.fromJson(legacy);
        assertEquals(1, old.cameras().size());
        assertEquals(RenderSettings.OutputAspect.SOURCE, old.renderSettings().aspect());
        assertEquals(1, old.renderSettings().supersample());
        assertEquals(1.0, old.duration(), 0.0);
    }

    @Test
    void renderSettingsValidationAndDimensions() {
        RenderSettings settings = new RenderSettings();
        assertEquals(0, settings.effectiveWidth());
        assertEquals(0, settings.effectiveHeight());
        settings.setAspect(RenderSettings.OutputAspect.VERTICAL_9_16);
        assertEquals(1080, settings.effectiveWidth());
        assertEquals(1920, settings.effectiveHeight());
        settings.setSize(1280, 720);
        assertEquals(1280, settings.effectiveWidth());
        assertEquals(720, settings.effectiveHeight());
        settings.setSize(1080, 0);
        assertEquals(1080, settings.effectiveWidth());
        assertEquals(1920, settings.effectiveHeight());
        assertTrue(settings.transformsFrame());
        assertThrows(IllegalArgumentException.class, () -> settings.setSupersample(0));
        assertThrows(IllegalArgumentException.class, () -> settings.setSupersample(9));
        assertThrows(IllegalArgumentException.class, () -> settings.setCrf(52));
        assertThrows(IllegalArgumentException.class, () -> settings.setPreset("fast; rm -rf /"));
        assertThrows(IllegalArgumentException.class, () -> settings.setSize(10, 10));
        assertThrows(IllegalArgumentException.class, () -> settings.setRange(2, 1));
        assertThrows(IllegalArgumentException.class, () -> settings.setGrade(2, 1, 1, 1, 0, 0));
        assertEquals(4.0, settings.resolvedRangeEnd(4.0), 0.0);
        settings.setRange(1.0, 50.0);
        assertEquals(4.0, settings.resolvedRangeEnd(4.0), 0.0);
        assertTrue(RenderSettings.fromJson(settings.toJson(), null).colorGraded() == false);
    }
}
