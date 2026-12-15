package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class PoseFocusRenderTest {
    @Test
    void poseLibraryContainsExpressivePresetsAndProceduralMotion() {
        assertTrue(PoseLibrary.presetNames().containsAll(
                java.util.List.of("idle", "wave", "bow", "cheer", "point", "think", "dramatic", "dance")));
        assertTrue(PoseLibrary.hasPreset("WAVE"));
        assertFalse(PoseLibrary.hasPreset("missing"));
        Map<String, float[]> waveA = PoseLibrary.baseDeltas(
                PoseKeyframe.ofPreset(0, "wave", 1.0F, 1.0, 0, 0));
        Map<String, float[]> waveB = PoseLibrary.baseDeltas(
                PoseKeyframe.ofPreset(0, "WAVE", 1.0F, 1.0, 0, 0));
        assertEquals(waveA.keySet(), waveB.keySet());
        assertTrue(waveA.containsKey("rightUpperArm"));
        assertTrue(waveA.get("rightUpperArm")[0] < -0.5F);
    }

    @Test
    void poseKeysBlendFadeAndCarryProceduralMotion() {
        CinematicProject project = new CinematicProject("poses");
        project.addPoseKey(PoseKeyframe.ofPreset(0.0, "wave", 1.0F, 2.0, 0.2, 0.2));
        PoseState atStart = project.poseStateAt(0.0);
        assertTrue(atStart.isEmpty(), "fade-in starts at zero weight");
        PoseState middle = project.poseStateAt(1.0);
        assertFalse(middle.isEmpty());
        assertEquals(1.0F, middle.weight(), 1e-6F);
        Map<String, float[]> waveMiddle = middle.bones();
        Map<String, float[]> waveLater = project.poseStateAt(1.25).bones();
        assertTrue(waveMiddle.containsKey("rightLowerArm"));
        assertNotEquals(waveMiddle.get("rightLowerArm")[2], waveLater.get("rightLowerArm")[2], 1e-5F,
                "wave preset should oscillate its forearm over time");
        assertTrue(project.poseStateAt(2.1).isEmpty(), "timed pose expires");
        assertEquals(2.0, project.duration(), 1e-6);

        // Weighted average of overlapping keys.
        CinematicProject blend = new CinematicProject("blend");
        blend.addPoseKey(new PoseKeyframe(0.0, "customA", 1.0F, 2.0, 0.0, 0.0,
                Map.of("head", new float[]{0.4F, 0.0F, 0.0F})));
        blend.addPoseKey(new PoseKeyframe(0.5, "customB", 1.0F, 2.0, 0.0, 0.0,
                Map.of("head", new float[]{0.0F, 0.6F, 0.0F})));
        Map<String, float[]> midpoint = blend.poseStateAt(0.75).bones();
        assertEquals(0.2F, midpoint.get("head")[0], 1e-5F);
        assertEquals(0.3F, midpoint.get("head")[1], 1e-5F);
        assertNotEquals(blend.poseStateAt(0.75).key(), blend.poseStateAt(2.1).key());

        assertThrows(IllegalArgumentException.class,
                () -> new PoseKeyframe(0, "wave", 1.0F, 0.0, 0.0, 0.0, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new PoseKeyframe(0, "wave", 1.5F, 1.0, 0.0, 0.0, Map.of()));
    }

    @Test
    void focusTrackInterpolatesWithEasingAndCanDisableBlur() {
        CinematicProject project = new CinematicProject("focus");
        assertEquals(FocusState.DISABLED, project.focusAt(1.0));
        assertFalse(project.hasDepthOfField());
        project.addFocusKey(new FocusKeyframe(0.0, 4.0, 2.0, 2.0F, Easing.LINEAR));
        project.addFocusKey(new FocusKeyframe(2.0, 12.0, 4.0, 0.0F, Easing.EASE_IN_OUT));
        assertTrue(project.hasDepthOfField());
        FocusState start = project.focusAt(0.0);
        assertEquals(4.0, start.distance(), 0.0);
        assertEquals(2.0F, start.blur(), 0.0F);
        assertTrue(start.enabled());
        FocusState mid = project.focusAt(1.0);
        assertEquals(8.0, mid.distance(), 1e-6);
        assertEquals(3.0, mid.range(), 1e-6);
        assertEquals(1.0F, mid.blur(), 1e-6F);
        FocusState end = project.focusAt(2.0);
        assertEquals(12.0, end.distance(), 0.0);
        assertFalse(end.enabled(), "blur 0 disables depth of field on that key");
        assertEquals(2.0, project.duration(), 0.0);
        assertThrows(IllegalArgumentException.class, () -> new FocusKeyframe(0, 0.0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new FocusKeyframe(0, 5.0, 1, 20.0F));
        assertThrows(IllegalArgumentException.class, () -> new FocusKeyframe(0, 5.0, 0.0, 1.0F));
    }

    @Test
    void timeScaleDilationFreezeAndWorldWaypoint() {
        CinematicProject project = new CinematicProject("dilation");
        assertEquals(1.0, project.timeScale(), 0.0);
        project.setTimeScale(0.5);
        assertEquals(0.5, project.timeScale(), 0.0);
        assertThrows(IllegalArgumentException.class, () -> project.setTimeScale(0.05));
        assertThrows(IllegalArgumentException.class, () -> project.setTimeScale(4.5));
        project.renderSettings().setFreezeWorld(true);
        project.setCameraGaze(0.8F);
        assertEquals(0.8F, project.cameraGaze(), 1e-6F);
        assertThrows(IllegalArgumentException.class, () -> project.setCameraGaze(1.5F));
        project.addCameraKey(new CameraKeyframe(0, 10, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        CameraModifiers modifiers = project.mainCamera().modifiers();
        modifiers.setLookAtWorld(true, 20, 0, 0, 1.0F);
        assertFalse(modifiers.lookAtAnchored());
        CameraSample sample = project.sampleCamera(1.0).orElseThrow();
        assertEquals(-90.0F, sample.yaw(), 1e-3, "world waypoint look-at works without a player anchor");
        CameraModifiers copy = CameraModifiers.fromJson(
                com.google.gson.JsonParser.parseString(modifiers.toJson().toString()).getAsJsonObject());
        assertFalse(copy.lookAtAnchored());
        assertEquals(20.0, copy.lookAtX(), 0.0);
        assertEquals(-90.0F, project.sampleCamera(1.0, new PlayerAnchor(0, 64, 0)).orElseThrow().yaw(),
                1e-3, "world waypoint ignores the player anchor");

        project.setRenderSettings(project.renderSettings());
        CinematicProject jsonCopy = CinematicProject.fromJson(
                com.google.gson.JsonParser.parseString(project.toJson().toString()).getAsJsonObject());
        assertEquals(0.5, jsonCopy.timeScale(), 0.0);
        assertEquals(0.8F, jsonCopy.cameraGaze(), 1e-6F);
        assertTrue(jsonCopy.renderSettings().freezeWorld());
        assertTrue(jsonCopy.mainCamera().modifiers().toJson().toString().contains("\"anchored\":false"));

        CinematicProject legacy = CinematicProject.fromJson(
                com.google.gson.JsonParser.parseString("{\"timeScale\":99}").getAsJsonObject());
        assertEquals(CinematicProject.MAX_TIME_SCALE, legacy.timeScale(), 0.0);
    }

    @Test
    void jsonRoundTripKeepsPoseAndFocusTracks() {
        CinematicProject project = new CinematicProject("advanced");
        project.addCameraKey(new CameraKeyframe(0, 0, 64, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(new CameraKeyframe(3, 3, 64, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addPoseKey(PoseKeyframe.ofPreset(0.5, "wave", 0.8F, 1.5, 0.2, 0.3));
        project.addPoseKey(new PoseKeyframe(1.0, "custom", 0.5F, 1.0, 0.1, 0.1,
                Map.of("head", new float[]{0.1F, 0.2F, 0.3F})));
        project.addFocusKey(new FocusKeyframe(0.0, 5.0, 2.5, 1.8F, Easing.SINE_IN_OUT));
        project.addFocusKey(new FocusKeyframe(3.0, 15.0, 5.0, 0.0F, Easing.LINEAR));
        project.renderSettings().setAntiAliasing(false);
        project.renderSettings().setAmbientOcclusion(0.75F);

        JsonObject json = JsonParser.parseString(project.toJson().toString()).getAsJsonObject();
        CinematicProject copy = CinematicProject.fromJson(json);
        assertEquals(2, copy.poseKeys().size());
        assertEquals("wave", copy.poseKeys().get(0).preset());
        assertEquals(0.2, copy.poseKeys().get(0).fadeIn(), 0.0);
        assertEquals(0.3F, copy.poseKeys().get(1).bones().get("head")[2], 1e-6F);
        assertEquals(2.0, copy.poseKeys().get(0).endTime(), 0.0);
        assertEquals(2, copy.focusKeys().size());
        assertEquals(5.0, copy.focusKeys().get(0).distance(), 0.0);
        assertEquals(Easing.SINE_IN_OUT, copy.focusKeys().get(0).easing());
        assertEquals(0.0F, copy.focusKeys().get(1).blur(), 0.0F);
        assertFalse(copy.renderSettings().antiAliasing());
        assertEquals(0.75F, copy.renderSettings().ambientOcclusion(), 1e-6F);
        assertEquals(project.focusAt(1.5).distance(), copy.focusAt(1.5).distance(), 1e-6);
        assertEquals(project.poseStateAt(0.7).key(), copy.poseStateAt(0.7).key());

        // Custom bones cannot be mutated through the accessor.
        Map<String, float[]> bones = copy.poseKeys().get(1).bones();
        bones.get("head")[0] = 99.0F;
        assertEquals(0.1F, copy.poseKeys().get(1).bones().get("head")[0], 1e-6F);

        // Old JSON defaults new settings on.
        CinematicProject legacy = CinematicProject.fromJson(JsonParser.parseString("{\"name\":\"old\"}").getAsJsonObject());
        assertTrue(legacy.poseKeys().isEmpty());
        assertTrue(legacy.focusKeys().isEmpty());
        assertTrue(legacy.renderSettings().antiAliasing());
        assertEquals(0.3F, legacy.renderSettings().ambientOcclusion(), 1e-6F);
        assertThrows(IllegalArgumentException.class, () -> legacy.renderSettings().setAmbientOcclusion(-0.1F));
        assertThrows(IllegalArgumentException.class, () -> legacy.renderSettings().setAmbientOcclusion(1.1F));
    }
}
