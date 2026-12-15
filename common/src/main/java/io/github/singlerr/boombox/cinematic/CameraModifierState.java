package io.github.singlerr.boombox.cinematic;

/**
 * Stateful exponential damping for follow/look-at modifiers. Sampling remains pure when no
 * state is passed; preview/export passes a state that is reset on seeks and playback starts so
 * sequential exports stay deterministic.
 */
public final class CameraModifierState {
    double lastTime = Double.NaN;
    boolean followInitialized;
    double followX;
    double followY;
    double followZ;
    boolean lookAtInitialized;
    double lookAtX;
    double lookAtY;
    double lookAtZ;

    public void reset() {
        lastTime = Double.NaN;
        followInitialized = false;
        lookAtInitialized = false;
    }
}
