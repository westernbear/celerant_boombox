package io.github.singlerr.boombox.cinematic;

import java.util.ArrayList;
import java.util.List;

/** Turns a camera that was held by hand into camera keys. */
public final class CameraPath {
    private static final double KEY_SECONDS = 1.0 / 20.0;

    private CameraPath() {
    }

    /**
     * Averages {@code smoothing} seconds to each side of every key. The window is symmetric, so the path does not lag
     * behind the music, and it shrinks to nothing at both ends, so the shot starts and stops where the hand did.
     *
     * <p>ponytail: fixed 20 keys per second; drop keys on a straight path when hand-editing recorded shots matters.</p>
     */
    public static List<CameraKeyframe> keys(double[] times, List<CameraSample> samples, double smoothing, int maxKeys) {
        int count = samples.size();
        if (count == 0 || maxKeys < 2) {
            throw new IllegalArgumentException("No room or no movement to turn into camera keys");
        }
        double[][] values = new double[count][];
        for (int i = 0; i < count; i++) {
            CameraSample s = samples.get(i);
            values[i] = new double[]{s.x(), s.y(), s.z(), s.yaw(), s.pitch(), s.roll(), s.fov()};
            if (i > 0) {
                // Angles run on past 180 degrees, or the average of 179 and -179 would look the other way.
                for (int angle = 3; angle <= 5; angle += 2) {
                    values[i][angle] = values[i - 1][angle]
                            + CinematicProject.wrapDegrees((float) (values[i][angle] - values[i - 1][angle]));
                }
            }
        }
        double first = times[0];
        double last = times[count - 1];
        int steps = Math.min(maxKeys - 1, Math.max(1, (int) Math.ceil((last - first) / KEY_SECONDS)));
        List<CameraKeyframe> keys = new ArrayList<>();
        int from = 0;
        for (int step = 0; step <= (last > first ? steps : 0); step++) {
            double time = step == steps ? last : first + (last - first) * step / steps;
            double half = Math.min(smoothing, Math.min(time - first, last - time));
            while (from < count - 1 && times[from] < time - half) {
                from++;
            }
            double[] mean = new double[7];
            double total = 0.0;
            for (int i = from; i < count && times[i] <= time + half; i++) {
                double weight = Math.cos(Math.PI / 2.0 * (times[i] - time) / Math.max(half, 1e-9));
                weight = weight * weight + 1e-9;
                total += weight;
                for (int column = 0; column < 7; column++) {
                    mean[column] += values[i][column] * weight;
                }
            }
            if (total == 0.0) {
                // No sample inside the window: the key sits between two of them.
                double[] before = values[Math.max(0, from - 1)];
                double span = times[from] - times[Math.max(0, from - 1)];
                double u = span <= 0.0 ? 1.0 : 1.0 - (times[from] - time) / span;
                for (int column = 0; column < 7; column++) {
                    mean[column] = before[column] + (values[from][column] - before[column]) * u;
                }
                total = 1.0;
            }
            keys.add(new CameraKeyframe(time, mean[0] / total, mean[1] / total, mean[2] / total,
                    CinematicProject.wrapDegrees((float) (mean[3] / total)), (float) (mean[4] / total),
                    (float) (mean[5] / total), (float) (mean[6] / total), Easing.LINEAR));
        }
        return keys;
    }
}
