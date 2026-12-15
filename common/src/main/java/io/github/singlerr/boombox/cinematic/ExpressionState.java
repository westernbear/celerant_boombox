package io.github.singlerr.boombox.cinematic;

import java.util.Collections;
import java.util.Map;

/**
 * Evaluated expression mix at one timeline time. {@code values} contains every active expression
 * with its effective weight; {@code dominant*} names the strongest one for runtimes (such as
 * Celerant) that can only display one VRM expression at a time.
 */
public record ExpressionState(Map<String, Float> values, String dominantName, float dominantWeight) {
    public static final ExpressionState EMPTY = new ExpressionState(Map.of(), null, 0.0F);

    public ExpressionState {
        values = values == null ? Map.of() : Collections.unmodifiableMap(values);
        if (dominantName != null && dominantName.isBlank()) {
            dominantName = null;
        }
        if (dominantName == null) {
            dominantWeight = 0.0F;
        }
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public String key() {
        if (dominantName == null || dominantWeight <= 0.0F) {
            return "<none>";
        }
        return dominantName + "|" + dominantWeight + "|" + values;
    }
}
