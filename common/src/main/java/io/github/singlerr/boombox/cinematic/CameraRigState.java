package io.github.singlerr.boombox.cinematic;

import java.util.IdentityHashMap;
import java.util.Map;

/** Per-camera damping state used while previewing or exporting sequentially. */
public final class CameraRigState {
    private final Map<CameraTrack, CameraModifierState> tracks = new IdentityHashMap<>();

    public CameraModifierState forTrack(CameraTrack track) {
        return tracks.computeIfAbsent(track, ignored -> new CameraModifierState());
    }

    public void reset() {
        for (CameraModifierState state : tracks.values()) {
            state.reset();
        }
    }

    public boolean isEmpty() {
        return tracks.isEmpty();
    }
}
