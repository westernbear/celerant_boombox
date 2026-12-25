package io.github.singlerr.boombox.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.singlerr.boombox.cinematic.CameraSample;

class CutTest {
    @Test
    void onlyAJumpOfTheCameraIsACut() {
        CameraSample here = new CameraSample(0, 64, 0, 179.0F, 0.0F, 0.0F, 50.0F);
        assertFalse(CinematicController.isCut(null, here));
        assertFalse(CinematicController.isCut(here, here));
        assertFalse(CinematicController.isCut(here, new CameraSample(0.5, 64, 0, -179.0F, 1.0F, 90.0F, 30.0F)),
            "yaw wraps, and roll and FOV show the same place");
        assertTrue(CinematicController.isCut(here, new CameraSample(3, 64, 0, 179.0F, 0.0F, 0.0F, 50.0F)));
        assertTrue(CinematicController.isCut(here, new CameraSample(0, 64, 0, 90.0F, 0.0F, 0.0F, 50.0F)));
    }
}
