package io.github.singlerr.boombox.cinematic;

/** Sampled depth-of-field settings. {@code blur <= 0} means depth of field is disabled. */
public record FocusState(double distance, double range, float blur) {
    public static final FocusState DISABLED = new FocusState(8.0, 4.0, 0.0F);

    public boolean enabled() {
        return blur > 0.001F;
    }
}
