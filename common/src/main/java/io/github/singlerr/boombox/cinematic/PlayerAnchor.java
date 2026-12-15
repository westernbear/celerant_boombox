package io.github.singlerr.boombox.cinematic;

/** World-space anchor of the acting player/avatar used by follow and look-at camera modifiers. */
public record PlayerAnchor(double x, double y, double z) {
    public PlayerAnchor {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Player anchor must be finite");
        }
    }
}
