package io.github.singlerr.boombox.cinematic;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Quaternionf;

/**
 * A recorded body performance: the tracking pose Celerant drew, and where the performer stood.
 *
 * <p>Every row holds {@code time, x, y, z, bodyYaw, hipsX, hipsY, hipsZ} and then one {@code x, y, z, w} rotation for
 * each entry of {@code bones}. Gson reads and writes the record as it is, so a bad file ends in this constructor.</p>
 */
public record Take(List<String> bones, double[][] frames) {
    /** Ten minutes at 60 Hz. */
    public static final int MAX_FRAMES = 36_000;
    private static final int MAX_BONES = 64;
    private static final int HEADER = 8;

    /** The performance at one moment. {@code yaw} is the body yaw in degrees, {@code hips} a model-space offset. */
    public record Frame(double x, double y, double z, float yaw, float[] hips, Map<String, float[]> rotations) {
    }

    public Take {
        if (bones == null || bones.size() > MAX_BONES || bones.stream().anyMatch(bone -> bone == null || bone.isBlank())) {
            throw new IllegalArgumentException("Take needs a list of at most " + MAX_BONES + " bone names");
        }
        if (frames == null || frames.length == 0 || frames.length > MAX_FRAMES) {
            throw new IllegalArgumentException("Take needs 1.." + MAX_FRAMES + " frames");
        }
        bones = List.copyOf(bones);
        double last = Double.NEGATIVE_INFINITY;
        for (double[] row : frames) {
            if (row == null || row.length != HEADER + bones.size() * 4) {
                throw new IllegalArgumentException("Take frame does not fit its " + bones.size() + " bones");
            }
            for (double value : row) {
                if (!Double.isFinite(value)) {
                    throw new IllegalArgumentException("Take values must be finite");
                }
            }
            if (row[0] < 0.0 || row[0] <= last) {
                throw new IllegalArgumentException("Take times must be >= 0 and ascending");
            }
            last = row[0];
        }
    }

    /** Packs recorded frames; a bone that is missing from a frame rests there. */
    public static Take of(double[] times, List<Frame> recorded) {
        var bones = new java.util.LinkedHashSet<String>();
        recorded.forEach(frame -> bones.addAll(frame.rotations().keySet()));
        double[][] rows = new double[recorded.size()][];
        for (int i = 0; i < rows.length; i++) {
            Frame frame = recorded.get(i);
            double[] row = new double[HEADER + bones.size() * 4];
            row[0] = round(times[i]);
            row[1] = round(frame.x());
            row[2] = round(frame.y());
            row[3] = round(frame.z());
            row[4] = round(frame.yaw());
            int at = 5;
            for (float value : frame.hips()) {
                row[at++] = round(value);
            }
            for (String bone : bones) {
                float[] rotation = frame.rotations().get(bone);
                for (int axis = 0; axis < 4; axis++) {
                    row[at++] = rotation == null ? (axis == 3 ? 1.0 : 0.0) : round(rotation[axis]);
                }
            }
            rows[i] = row;
        }
        return new Take(List.copyOf(bones), rows);
    }

    public double duration() {
        return frames[frames.length - 1][0];
    }

    /** The pose at {@code time}, between the two recorded frames around it. */
    public Frame sample(double time) {
        int low = 0;
        int high = frames.length - 1;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (frames[middle][0] < time) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        double[] b = frames[low];
        double[] a = frames[Math.max(0, low - 1)];
        double span = b[0] - a[0];
        double u = span <= 0.0 ? 1.0 : Math.max(0.0, Math.min(1.0, (time - a[0]) / span));
        Map<String, float[]> rotations = new LinkedHashMap<>();
        for (int i = 0; i < bones.size(); i++) {
            Quaternionf mixed = rotation(a, i).nlerp(rotation(b, i), (float) u);
            rotations.put(bones.get(i), new float[]{mixed.x, mixed.y, mixed.z, mixed.w});
        }
        float yaw = (float) (a[4] + CinematicProject.wrapDegrees((float) (b[4] - a[4])) * u);
        return new Frame(lerp(a, b, 1, u), lerp(a, b, 2, u), lerp(a, b, 3, u), yaw,
                new float[]{(float) lerp(a, b, 5, u), (float) lerp(a, b, 6, u), (float) lerp(a, b, 7, u)}, rotations);
    }

    private static Quaternionf rotation(double[] row, int bone) {
        int at = HEADER + bone * 4;
        return new Quaternionf((float) row[at], (float) row[at + 1], (float) row[at + 2], (float) row[at + 3]);
    }

    private static double lerp(double[] a, double[] b, int column, double u) {
        return a[column] + (b[column] - a[column]) * u;
    }

    private static double round(double value) {
        return Math.round(value * 1e5) / 1e5;
    }
}
