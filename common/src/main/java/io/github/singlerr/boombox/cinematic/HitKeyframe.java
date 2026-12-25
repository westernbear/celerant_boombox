package io.github.singlerr.boombox.cinematic;

import java.util.Locale;

import com.google.gson.JsonObject;

/** An impact on the picture that starts at full strength on {@code time} and dies away within {@code decay} seconds. */
public record HitKeyframe(double time, Kind kind, float strength, double decay) {
    public enum Kind {
        /** Punches in: a strength of 0.1 enlarges the picture by 10 %. */
        ZOOM(0.06F, 0.22),
        /** Pulls red and blue apart: 1 is 1 % of the picture's height. */
        SPLIT(0.5F, 0.25),
        /** White frame. */
        FLASH(0.8F, 0.12),
        /** Black and white negative, held for the whole {@code decay}. */
        INVERT(1.0F, 0.07),
        /** Rattles the picture: 1 is 1 % of its height. */
        SHAKE(0.6F, 0.3);

        public final float defaultStrength;
        public final double defaultDecay;

        Kind(float defaultStrength, double defaultDecay) {
            this.defaultStrength = defaultStrength;
            this.defaultDecay = defaultDecay;
        }

        public static Kind parse(String name) {
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Hit must be one of zoom, split, flash, invert, shake");
            }
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public HitKeyframe {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("Hit time must be finite and >= 0");
        }
        if (kind == null) {
            throw new IllegalArgumentException("Hit kind must not be null");
        }
        if (!Float.isFinite(strength) || strength <= 0.0F || strength > 4.0F) {
            throw new IllegalArgumentException("Hit strength must be within 0.01..4");
        }
        if (!Double.isFinite(decay) || decay <= 0.0 || decay > 10.0) {
            throw new IllegalArgumentException("Hit decay must be within 0.01..10 seconds");
        }
    }

    public HitKeyframe(double time, Kind kind) {
        this(time, kind, kind.defaultStrength, kind.defaultDecay);
    }

    /** How much of the hit is left at {@code now}. */
    public float at(double now) {
        double age = (now - time) / decay;
        // Half a millisecond of tolerance: a beat such as 0.4666667 must not miss its own frame.
        if (now < time - 5e-4 || age >= 1.0) {
            return 0.0F;
        }
        double left = 1.0 - Math.max(0.0, age);
        return kind == Kind.INVERT ? strength : (float) (strength * left * left);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("time", time);
        object.addProperty("kind", kind.id());
        object.addProperty("strength", strength);
        object.addProperty("decay", decay);
        return object;
    }

    public static HitKeyframe fromJson(JsonObject object) {
        Kind kind = Kind.parse(CameraKeyframe.requiredString(object, "kind"));
        return new HitKeyframe(CameraKeyframe.requiredNumber(object, "time"), kind,
                (float) CameraKeyframe.optionalNumber(object, "strength", kind.defaultStrength),
                CameraKeyframe.optionalNumber(object, "decay", kind.defaultDecay));
    }
}
