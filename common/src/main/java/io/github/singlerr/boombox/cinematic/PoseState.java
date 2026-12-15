package io.github.singlerr.boombox.cinematic;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Evaluated manual humanoid pose override: VRM bone name to Euler radians
 * {@code [x, y, z]} plus optional per-bone local translation deltas in model units.
 */
public record PoseState(Map<String, float[]> bones, Map<String, float[]> translations, float weight) {
    public static final PoseState EMPTY = new PoseState(Map.of(), Map.of(), 0.0F);

    public PoseState(Map<String, float[]> bones, float weight) {
        this(bones, Map.of(), weight);
    }

    public PoseState {
        LinkedHashMap<String, float[]> boneCopy = new LinkedHashMap<>();
        if (bones != null) {
            for (Map.Entry<String, float[]> entry : bones.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue().length < 3) {
                    continue;
                }
                boneCopy.putIfAbsent(entry.getKey(), new float[]{
                        entry.getValue()[0], entry.getValue()[1], entry.getValue()[2]});
            }
        }
        LinkedHashMap<String, float[]> translationCopy = new LinkedHashMap<>();
        if (translations != null) {
            for (Map.Entry<String, float[]> entry : translations.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue().length < 3) {
                    continue;
                }
                translationCopy.putIfAbsent(entry.getKey(), new float[]{
                        entry.getValue()[0], entry.getValue()[1], entry.getValue()[2]});
            }
        }
        bones = Collections.unmodifiableMap(boneCopy);
        translations = Collections.unmodifiableMap(translationCopy);
        if (!Float.isFinite(weight) || weight < 0.0F) {
            weight = 0.0F;
        }
    }

    public boolean isEmpty() {
        return bones.isEmpty() && translations.isEmpty();
    }

    @Override
    public Map<String, float[]> bones() {
        LinkedHashMap<String, float[]> copy = new LinkedHashMap<>();
        for (Map.Entry<String, float[]> entry : bones.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().clone());
        }
        return Collections.unmodifiableMap(copy);
    }

    @Override
    public Map<String, float[]> translations() {
        LinkedHashMap<String, float[]> copy = new LinkedHashMap<>();
        for (Map.Entry<String, float[]> entry : translations.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().clone());
        }
        return Collections.unmodifiableMap(copy);
    }

    /** Stable cache key used to avoid re-sending the same pose every frame. */
    public String key() {
        if (bones.isEmpty() && translations.isEmpty()) {
            return "<none>";
        }
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, float[]> entry : bones.entrySet()) {
            builder.append(entry.getKey()).append('=');
            float[] xyz = entry.getValue();
            builder.append(String.format(Locale.ROOT, "%.4f,%.4f,%.4f;", xyz[0], xyz[1], xyz[2]));
        }
        if (!translations.isEmpty()) {
            builder.append("|T|");
            for (Map.Entry<String, float[]> entry : translations.entrySet()) {
                builder.append(entry.getKey()).append('=');
                float[] xyz = entry.getValue();
                builder.append(String.format(Locale.ROOT, "%.4f,%.4f,%.4f;", xyz[0], xyz[1], xyz[2]));
            }
        }
        return builder.toString();
    }
}
