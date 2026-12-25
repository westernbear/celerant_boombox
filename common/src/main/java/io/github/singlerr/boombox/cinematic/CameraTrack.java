package io.github.singlerr.boombox.cinematic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import net.minecraft.world.phys.Vec3;

/** A named cinematic camera with its own keyframe path and procedural modifiers. */
public final class CameraTrack {
    /** Two keys closer than this are a cut: the path on one side says nothing about the other. */
    private static final double CUT_SECONDS = 1e-3;

    private final String name;
    private final List<CameraKeyframe> keys = new ArrayList<>();
    private final CameraModifiers modifiers = new CameraModifiers();

    public CameraTrack(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Camera name is required");
        }
        this.name = name;
    }

    public String name() {
        return name;
    }

    public List<CameraKeyframe> keys() {
        return Collections.unmodifiableList(keys);
    }

    public CameraModifiers modifiers() {
        return modifiers;
    }

    public void setModifiers(CameraModifiers value) {
        modifiers.clear();
        if (value == null) {
            return;
        }
        modifiers.copyFrom(value);
    }

    public void addKey(CameraKeyframe keyframe, int maxKeys) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Keyframe must not be null");
        }
        if (keys.size() >= maxKeys) {
            throw new IllegalStateException("Too many camera keys");
        }
        keys.add(keyframe);
        keys.sort(Comparator.comparingDouble(CameraKeyframe::time));
    }

    public int replaceKey(int index, CameraKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Keyframe must not be null");
        }
        keys.set(index, keyframe);
        keys.sort(Comparator.comparingDouble(CameraKeyframe::time));
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) == keyframe) {
                return i;
            }
        }
        return index;
    }

    /** Puts {@code replacement} in place of every key from {@code start} to {@code end}. */
    public void replaceRange(double start, double end, List<CameraKeyframe> replacement) {
        keys.removeIf(key -> key.time() >= start && key.time() <= end);
        keys.addAll(replacement);
        keys.sort(Comparator.comparingDouble(CameraKeyframe::time));
    }

    public CameraKeyframe removeKey(int index) {
        return keys.remove(index);
    }

    public void clear() {
        keys.clear();
    }

    public double duration() {
        return keys.isEmpty() ? 0.0 : keys.get(keys.size() - 1).time();
    }

    public Optional<CameraSample> sample(double time) {
        return sample(time, null, time);
    }

    /** Samples this camera and then applies its follow/look-at/shake modifier layers. */
    public Optional<CameraSample> sample(double time, PlayerAnchor anchor, double localTime) {
        return sample(time, anchor, localTime, TargetProvider.anchored(anchor), null);
    }

    /** Samples with a target resolver and optional per-camera damping state. */
    public Optional<CameraSample> sample(double time, PlayerAnchor anchor, double localTime,
            TargetProvider provider, CameraRigState rigState) {
        Optional<CameraSample> keyed = sampleKeys(time);
        if (keyed.isEmpty() || modifiers.isDefault()) {
            return keyed;
        }
        CameraModifierState state = rigState == null ? null : rigState.forTrack(this);
        return Optional.ofNullable(modifiers.apply(keyed.get(), time, anchor, localTime, provider, state));
    }

    private Optional<CameraSample> sampleKeys(double time) {
        if (keys.isEmpty()) {
            return Optional.empty();
        }
        if (keys.size() == 1 || time <= keys.get(0).time()) {
            return Optional.of(keys.get(0).sample());
        }
        CameraKeyframe last = keys.get(keys.size() - 1);
        if (time >= last.time()) {
            return Optional.of(last.sample());
        }
        int index = 0;
        while (index + 1 < keys.size() && keys.get(index + 1).time() <= time) {
            index++;
        }
        CameraKeyframe a = keys.get(index);
        CameraKeyframe b = keys.get(index + 1);
        double span = b.time() - a.time();
        if (span <= 0.0) {
            return Optional.of(b.sample());
        }
        double u = a.easing().apply((time - a.time()) / span);
        double u2 = u * u;
        double u3 = u2 * u;
        double h00 = 2.0 * u3 - 3.0 * u2 + 1.0;
        double h10 = u3 - 2.0 * u2 + u;
        double h01 = -2.0 * u3 + 3.0 * u2;
        double h11 = u3 - u2;
        Vec3 pa = a.position();
        Vec3 pb = b.position();
        Vec3 ma = tangent(index).scale(span);
        Vec3 mb = tangent(index + 1).scale(span);
        double x = h00 * pa.x + h10 * ma.x + h01 * pb.x + h11 * mb.x;
        double y = h00 * pa.y + h10 * ma.y + h01 * pb.y + h11 * mb.y;
        double z = h00 * pa.z + h10 * ma.z + h01 * pb.z + h11 * mb.z;
        float yaw = CinematicProject.wrapDegrees(
                (float) (a.yaw() + CinematicProject.wrapDegrees(b.yaw() - a.yaw()) * u));
        float pitch = lerp(a.pitch(), b.pitch(), u);
        float roll = lerp(a.roll(), b.roll(), u);
        float fov = lerp(a.fov(), b.fov(), u);
        return Optional.of(new CameraSample(x, y, z, yaw, pitch, roll, fov));
    }

    private Vec3 tangent(int index) {
        int last = keys.size() - 1;
        if (last <= 0) {
            return Vec3.ZERO;
        }
        if (index <= 0) {
            return slope(keys.get(0), keys.get(1));
        }
        if (index >= last) {
            return slope(keys.get(last - 1), keys.get(last));
        }
        CameraKeyframe previous = keys.get(index - 1);
        CameraKeyframe at = keys.get(index);
        CameraKeyframe next = keys.get(index + 1);
        boolean cutBefore = at.time() - previous.time() < CUT_SECONDS;
        boolean cutAfter = next.time() - at.time() < CUT_SECONDS;
        if (cutBefore != cutAfter) {
            return cutBefore ? slope(at, next) : slope(previous, at);
        }
        double span = next.time() - previous.time();
        if (span <= 0.0) {
            return Vec3.ZERO;
        }
        return next.position().subtract(previous.position()).scale(1.0 / span);
    }

    private static Vec3 slope(CameraKeyframe a, CameraKeyframe b) {
        double span = b.time() - a.time();
        if (span <= 0.0) {
            return Vec3.ZERO;
        }
        return b.position().subtract(a.position()).scale(1.0 / span);
    }

    private static float lerp(float a, float b, double u) {
        return (float) (a + (b - a) * u);
    }
}
