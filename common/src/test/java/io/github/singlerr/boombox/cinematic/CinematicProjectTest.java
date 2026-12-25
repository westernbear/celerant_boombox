package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class CinematicProjectTest {
    private static CameraKeyframe key(double time, double x, double y, double z,
            float yaw, float pitch, float roll, float fov, Easing easing) {
        return new CameraKeyframe(time, x, y, z, yaw, pitch, roll, fov, easing);
    }

    @Test
    void easingEndpointsAreStable() {
        for (Easing easing : Easing.values()) {
            assertEquals(easing == Easing.STEP ? 0.0 : 0.0, easing.apply(0.0), 1e-9);
            assertEquals(easing == Easing.STEP ? 0.0 : 1.0, easing.apply(1.0), 1e-9);
        }
        assertEquals(0.25, Easing.EASE_IN.apply(0.5), 1e-9);
        assertEquals(0.75, Easing.EASE_OUT.apply(0.5), 1e-9);
        assertEquals(0.5, Easing.EASE_IN_OUT.apply(0.5), 1e-9);
        assertEquals(Easing.EASE_IN_OUT, Easing.parse("ease-in-out", Easing.LINEAR));
        assertEquals(Easing.LINEAR, Easing.parse("bogus", Easing.LINEAR));
    }

    @Test
    void linearTwoKeyPathMatchesMidpoint() {
        CinematicProject project = new CinematicProject("shot");
        project.addCameraKey(key(0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(4, 4, 8, 12, 90, 10, 5, 90, Easing.LINEAR));
        CameraSample middle = project.sampleCamera(2.0).orElseThrow();
        assertEquals(2.0, middle.x(), 1e-6);
        assertEquals(4.0, middle.y(), 1e-6);
        assertEquals(6.0, middle.z(), 1e-6);
        assertEquals(45.0F, middle.yaw(), 1e-4);
        assertEquals(5.0F, middle.pitch(), 1e-4);
        assertEquals(2.5F, middle.roll(), 1e-4);
        assertEquals(80.0F, middle.fov(), 1e-4);
        assertEquals(4.0, project.duration(), 0.0);
    }

    @Test
    void aCutDoesNotBendThePathOfTheShotBeforeOrAfterIt() {
        CinematicProject project = new CinematicProject("cut");
        project.addCameraKey(key(0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(1 - 1e-5, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(1, 100, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(2, 102, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        assertEquals(0.0, project.sampleCamera(0.9).orElseThrow().x(), 1e-6);
        assertEquals(101.0, project.sampleCamera(1.5).orElseThrow().x(), 1e-6);
    }

    @Test
    void outsideKeysClampToEndpoints() {
        CinematicProject project = new CinematicProject("shot");
        project.addCameraKey(key(2, 2, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(5, 5, 0, 0, 10, 0, 0, 70, Easing.LINEAR));
        assertEquals(2.0, project.sampleCamera(0.0).orElseThrow().x(), 0.0);
        assertEquals(5.0, project.sampleCamera(99.0).orElseThrow().x(), 0.0);
    }

    @Test
    void singleKeyIsConstant() {
        CinematicProject project = new CinematicProject("still");
        project.addCameraKey(key(1, 1, 2, 3, 40, 5, 0, 60, Easing.LINEAR));
        CameraSample sample = project.sampleCamera(100.0).orElseThrow();
        assertEquals(1.0, sample.x(), 0.0);
        assertEquals(40.0F, sample.yaw(), 0.0);
        assertEquals(1.0, project.duration(), 0.0);
        assertThrows(IllegalArgumentException.class, () -> project.addCameraKey(
                new CameraKeyframe(1, Double.NaN, 0, 0, 0, 0, 0, 70, Easing.LINEAR)));
    }

    @Test
    void yawTakesShortestWrappedPath() {
        CinematicProject project = new CinematicProject("wrap");
        project.addCameraKey(key(0, 0, 0, 0, 170, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(1, 0, 0, 0, -170, 0, 0, 70, Easing.LINEAR));
        CameraSample middle = project.sampleCamera(0.5).orElseThrow();
        float distanceFrom180 = Math.abs(CinematicProject.wrapDegrees(middle.yaw() - 180.0F));
        assertTrue(distanceFrom180 < 1e-3, "expected yaw near 180, got " + middle.yaw());
    }

    @Test
    void stepEasingHoldsPreviousKey() {
        CinematicProject project = new CinematicProject("step");
        project.addCameraKey(key(0, 0, 0, 0, 0, 0, 0, 70, Easing.STEP));
        project.addCameraKey(key(1, 10, 0, 0, 50, 0, 0, 90, Easing.LINEAR));
        assertEquals(0.0, project.sampleCamera(0.999).orElseThrow().x(), 1e-6);
        assertEquals(10.0, project.sampleCamera(1.0).orElseThrow().x(), 1e-6);
    }

    @Test
    void expressionTimelineUsesLatestKey() {
        CinematicProject project = new CinematicProject("expr");
        project.addExpressionKey(new ExpressionKeyframe(0.0, "happy", 0.5F));
        project.addExpressionKey(new ExpressionKeyframe(1.0, "", 0.0F));
        project.addExpressionKey(new ExpressionKeyframe(3.0, "sad", 1.0F));
        assertTrue(project.expressionAt(-0.1).isEmpty());
        assertEquals("happy", project.expressionAt(0.5).orElseThrow().name());
        assertTrue(project.expressionAt(1.5).orElseThrow().clears());
        assertEquals("sad", project.expressionAt(10.0).orElseThrow().name());
        assertEquals(3.0, project.duration(), 0.0);
    }

    @Test
    void jsonRoundTripKeepsKeyframesAndAvatar() {
        CinematicProject project = new CinematicProject("roundtrip");
        project.setFps(30);
        project.setAvatarMetadata("/models/avatar.vrm", 1.25F);
        project.addCameraKey(key(0, 1, 2, 3, 4, 5, 6, 70, Easing.EASE_OUT));
        project.addCameraKey(key(2, 7, 8, 9, 10, 11, 12, 80, Easing.EASE_IN_OUT));
        project.addExpressionKey(new ExpressionKeyframe(0.5, "happy", 0.75F));

        JsonObject json = JsonParser.parseString(project.toJson().toString()).getAsJsonObject();
        CinematicProject copy = CinematicProject.fromJson(json);
        assertEquals("roundtrip", copy.name());
        assertEquals(30.0, copy.fps(), 0.0);
        assertEquals("/models/avatar.vrm", copy.avatarPath());
        assertEquals(1.25F, copy.avatarScale(), 0.0F);
        assertEquals(2, copy.cameraKeys().size());
        assertEquals(Easing.EASE_OUT, copy.cameraKeys().get(0).easing());
        assertEquals(1, copy.expressionKeys().size());
        assertEquals("happy", copy.expressionKeys().get(0).name());
        assertEquals(0.75F, copy.expressionKeys().get(0).weight(), 0.0F);
    }

    @Test
    void replaceAndRemoveKeysKeepTimingOrder() {
        CinematicProject project = new CinematicProject("edit");
        project.addCameraKey(key(0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(2, 2, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(key(4, 4, 0, 0, 0, 0, 0, 70, Easing.LINEAR));

        CameraKeyframe moved = project.cameraKeys().get(0).withTime(3.0).withEasing(Easing.STEP);
        int newIndex = project.replaceCameraKey(0, moved);
        assertEquals(1, newIndex, "retimed key should sort between 2s and 4s keys");
        assertEquals(2.0, project.cameraKeys().get(0).time(), 0.0);
        assertEquals(3.0, project.cameraKeys().get(1).time(), 0.0);
        assertEquals(Easing.STEP, project.cameraKeys().get(1).easing());
        assertEquals(0.0, project.sampleCamera(3.0).orElseThrow().x(), 1e-6);
        assertEquals(4.0, project.duration(), 0.0);

        CameraKeyframe removed = project.removeCameraKey(1);
        assertEquals(3.0, removed.time(), 0.0);
        assertEquals(2, project.cameraKeys().size());
        assertEquals(2.0, project.cameraKeys().get(0).time(), 0.0);
        assertEquals(4.0, project.cameraKeys().get(1).time(), 0.0);

        assertThrows(IllegalArgumentException.class, () -> project.replaceCameraKey(0, null));
        assertThrows(IndexOutOfBoundsException.class, () -> project.removeCameraKey(9));

        project.addExpressionKey(new ExpressionKeyframe(0.0, "happy", 0.5F));
        project.addExpressionKey(new ExpressionKeyframe(5.0, "sad", 1.0F));
        int exprIndex = project.replaceExpressionKey(0,
                new ExpressionKeyframe(9.0, "angry", 0.75F));
        assertEquals(1, exprIndex, "retimed expression key should sort after 5s key");
        assertEquals("sad", project.expressionKeys().get(0).name());
        assertEquals("angry", project.expressionKeys().get(1).name());
        assertEquals(9.0, project.duration(), 0.0);
        assertTrue(project.removeExpressionKey(1).clears() == false);
        assertEquals("sad", project.expressionKeys().get(0).name());
        assertThrows(IllegalArgumentException.class, () -> project.replaceExpressionKey(0, null));
        assertThrows(IndexOutOfBoundsException.class, () -> project.removeExpressionKey(4));
    }

    @Test
    void jsonDefaultsAndClamping() {
        JsonObject root = JsonParser.parseString("""
                {"fps": 9999, "cameraKeys": [{"time": 0, "x": 0, "y": 0, "z": 0, "yaw": 0, "pitch": 0, "fov": 70, "easing": "unknown"}]}
                """).getAsJsonObject();
        CinematicProject project = CinematicProject.fromJson(root);
        assertEquals(CinematicProject.MAX_FPS, project.fps(), 0.0);
        assertEquals("untitled", project.name());
        assertEquals(Easing.LINEAR, project.cameraKeys().get(0).easing());
        assertFalse(project.sampleCamera(0.0).isEmpty());

        assertThrows(IllegalArgumentException.class, () -> CinematicProject.fromJson(
                JsonParser.parseString("{\"cameraKeys\": [1]}").getAsJsonObject()));
        assertThrows(IllegalArgumentException.class, () -> CinematicProject.fromJson(
                JsonParser.parseString("{\"cameraKeys\": [{\"time\": 0}]}").getAsJsonObject()));
        assertThrows(IllegalArgumentException.class, () -> new CameraKeyframe(
                0, 0, 0, 0, 0, 0, 0, 200, Easing.LINEAR));
    }
}
