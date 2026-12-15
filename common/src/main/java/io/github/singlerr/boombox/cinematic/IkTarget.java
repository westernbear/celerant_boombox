package io.github.singlerr.boombox.cinematic;

import java.util.Locale;
import java.util.Set;

import com.google.gson.JsonObject;

/** A world-space two-bone IK target for one hand or foot chain. */
public record IkTarget(String chain, double x, double y, double z, float weight) {
    public static final Set<String> CHAINS = Set.of("rightHand", "leftHand", "rightFoot", "leftFoot");

    public IkTarget {
        if (chain == null || !CHAINS.contains(chain)) {
            throw new IllegalArgumentException("IK chain must be one of " + String.join(", ", CHAINS));
        }
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("IK target must be finite");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("IK weight must be within 0..1");
        }
    }

    public boolean hand() {
        return chain.endsWith("Hand");
    }

    public boolean right() {
        return chain.startsWith("right");
    }

    public String upperBone() {
        return chain.substring(0, chain.length() - 4) + "Upper" + (hand() ? "Arm" : "Leg");
    }

    public String lowerBone() {
        return chain.substring(0, chain.length() - 4) + "Lower" + (hand() ? "Arm" : "Leg");
    }

    public static IkTarget parse(String chain, String side, double x, double y, double z, float weight) {
        String normalized = (chain == null ? "" : chain.trim().toLowerCase(Locale.ROOT));
        String sideNormalized = side == null ? "" : side.trim().toLowerCase(Locale.ROOT);
        String id;
        if (normalized.equals("hand")) {
            id = sideNormalized + "Hand";
        } else if (normalized.equals("foot")) {
            id = sideNormalized + "Foot";
        } else if (normalized.equals("lefthand")) {
            id = "leftHand";
        } else if (normalized.equals("righthand")) {
            id = "rightHand";
        } else if (normalized.equals("leftfoot")) {
            id = "leftFoot";
        } else if (normalized.equals("rightfoot")) {
            id = "rightFoot";
        } else if (CHAINS.contains(chain)) {
            id = chain;
        } else {
            throw new IllegalArgumentException("IK limb must be hand|foot (or a chain name)");
        }
        if (!CHAINS.contains(id)) {
            throw new IllegalArgumentException("IK side must be left|right");
        }
        return new IkTarget(id, x, y, z, weight);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("chain", chain);
        object.addProperty("x", x);
        object.addProperty("y", y);
        object.addProperty("z", z);
        object.addProperty("weight", weight);
        return object;
    }

    public static IkTarget fromJson(JsonObject object) {
        return new IkTarget(
                CameraKeyframe.optionalString(object, "chain", "rightHand"),
                CameraKeyframe.requiredNumber(object, "x"),
                CameraKeyframe.requiredNumber(object, "y"),
                CameraKeyframe.requiredNumber(object, "z"),
                (float) CameraKeyframe.optionalNumber(object, "weight", 1.0));
    }
}
