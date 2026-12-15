package io.github.singlerr.boombox.cinematic;

import java.util.ArrayList;
import java.util.List;

/**
 * Generates timed VRM lip-sync expression keys (aa/ih/ou/ee/oh or the VRM 0.x a/i/u/e/o names)
 * from a PCM waveform. It uses windowed RMS energy plus zero-crossing rate as a lightweight
 * viseme estimate, so it works offline and deterministically for previews and exports.
 */
public final class LipSyncGenerator {
    public static final String[] VRM1_VISEMES = {"aa", "ih", "ou", "ee", "oh"};
    public static final String[] VRM0_VISEMES = {"a", "i", "u", "e", "o"};
    private static final double WINDOW_SECONDS = 0.05;
    private static final double MIN_RELATIVE_ENERGY = 0.06;
    private static final double MIN_ABSOLUTE_RMS = 0.0025;

    private LipSyncGenerator() {
    }

    public static List<ExpressionKeyframe> generate(WavAudio.Pcm pcm, double timelineOffset, float weight,
            String[] visemes) {
        if (pcm == null) {
            throw new IllegalArgumentException("Audio is required");
        }
        if (!Double.isFinite(timelineOffset) || timelineOffset < 0.0) {
            throw new IllegalArgumentException("Lip-sync timeline offset must be finite and >= 0");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Lip-sync weight must be within 0..1");
        }
        String[] names = normalizeVisemes(visemes);
        float[] samples = pcm.samples();
        int sampleRate = pcm.sampleRate();
        if (samples.length == 0 || sampleRate <= 0) {
            return List.of();
        }
        int window = Math.max(1, (int) Math.round(sampleRate * WINDOW_SECONDS));
        int windowCount = (samples.length + window - 1) / window;
        double[] rms = new double[windowCount];
        double[] zcr = new double[windowCount];
        double maxRms = 0.0;
        for (int w = 0; w < windowCount; w++) {
            int start = w * window;
            int end = Math.min(samples.length, start + window);
            double sumSquares = 0.0;
            int crossings = 0;
            float previous = 0.0F;
            for (int i = start; i < end; i++) {
                float sample = samples[i];
                sumSquares += sample * sample;
                if (i > start && ((sample >= 0.0F) != (previous >= 0.0F))) {
                    crossings++;
                }
                previous = sample;
            }
            int count = Math.max(1, end - start);
            rms[w] = Math.sqrt(sumSquares / count);
            zcr[w] = crossings / (double) count;
            maxRms = Math.max(maxRms, rms[w]);
        }
        if (maxRms < MIN_ABSOLUTE_RMS) {
            return List.of();
        }
        double threshold = Math.max(MIN_ABSOLUTE_RMS, maxRms * MIN_RELATIVE_ENERGY);
        List<ExpressionKeyframe> keys = new ArrayList<>();
        double hop = window / (double) sampleRate;
        for (int w = 0; w < windowCount; w++) {
            if (rms[w] < threshold) {
                continue;
            }
            double energy = Math.min(1.0, rms[w] / maxRms);
            int viseme = chooseViseme(energy, zcr[w]);
            float effectiveWeight = (float) Math.max(0.05, Math.min(1.0, weight * (0.35 + 0.65 * energy)));
            double time = timelineOffset + w * hop;
            keys.add(new ExpressionKeyframe(time, names[viseme], effectiveWeight,
                    hop + 0.045, 0.02, 0.045));
        }
        return keys;
    }

    private static int chooseViseme(double energy, double zcr) {
        // Viseme order: aa, ih, ou, ee, oh.
        if (energy > 0.68) {
            if (zcr < 0.10) {
                return 4; // oh
            }
            if (zcr < 0.24) {
                return 0; // aa
            }
            return 3; // ee
        }
        if (energy > 0.32) {
            if (zcr < 0.14) {
                return 2; // ou
            }
            if (zcr < 0.26) {
                return 4; // oh
            }
            return 1; // ih
        }
        return zcr < 0.20 ? 2 : 1; // ou / ih
    }

    public static String[] normalizeVisemes(String[] visemes) {
        if (visemes == null || visemes.length != 5) {
            return VRM1_VISEMES.clone();
        }
        String[] copy = new String[5];
        for (int i = 0; i < 5; i++) {
            copy[i] = visemes[i] == null || visemes[i].isBlank() ? VRM1_VISEMES[i] : visemes[i].trim();
        }
        return copy;
    }

    /** Picks VRM 1.0 or VRM 0.x vowel names from the expression names exposed by Celerant. */
    public static String[] visemesFor(List<String> availableExpressionNames) {
        if (availableExpressionNames == null || availableExpressionNames.isEmpty()) {
            return VRM1_VISEMES.clone();
        }
        int matches1 = 0;
        int matches0 = 0;
        for (String name : VRM1_VISEMES) {
            if (availableExpressionNames.contains(name)) {
                matches1++;
            }
        }
        for (String name : VRM0_VISEMES) {
            if (availableExpressionNames.contains(name)) {
                matches0++;
            }
        }
        if (matches0 > matches1) {
            return VRM0_VISEMES.clone();
        }
        return VRM1_VISEMES.clone();
    }
}
