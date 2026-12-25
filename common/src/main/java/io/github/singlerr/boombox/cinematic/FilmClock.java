package io.github.singlerr.boombox.cinematic;

/**
 * Hands the game its time while a film runs. An export needs longer (or shorter) for a picture than the picture lasts,
 * so the world follows the film instead of the wall clock.
 */
public final class FilmClock {
    private boolean running;
    private double residualMillis;
    private long lastRealMillis;
    private double shaderNanos;

    public void stop() {
        running = false;
    }

    public boolean running() {
        return running;
    }

    /** Milliseconds the game moves on for a picture that lasts {@code seconds} of film. */
    public long export(double seconds, double speed, long nanoTime) {
        return advance(seconds * 1000.0 * speed, nanoTime);
    }

    /** Milliseconds the game moves on in a preview, which follows the wall clock. */
    public long preview(long realMillis, double speed, long nanoTime) {
        long passed = running ? Math.max(0L, realMillis - lastRealMillis) : 0L;
        lastRealMillis = realMillis;
        return advance(passed * speed, nanoTime);
    }

    private long advance(double millis, long nanoTime) {
        if (!running) {
            running = true;
            residualMillis = 0.0;
            shaderNanos = nanoTime;
        }
        shaderNanos += millis * 1.0e6;
        residualMillis += millis;
        long whole = (long) residualMillis;
        residualMillis -= whole;
        return whole;
    }

    /** The same clock for shaders that animate water, clouds and rain with the system time. */
    public long shaderNanos() {
        return (long) shaderNanos;
    }
}
