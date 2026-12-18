package io.github.singlerr.boombox.cinematic;

import com.google.gson.JsonObject;

/** Center in normalized frame coordinates, em size in frame heights, plus tracking in em. */
public record TitleLayout(double x, double y, double size, double tracking, String face) {
    public TitleLayout {
        check(x, 0, 1, "x");
        check(y, 0, 1, "y");
        check(size, 0.005, 1, "size");
        check(tracking, -0.10, 1, "tracking");
        if (!"plain".equals(face) && !"italic".equals(face)) {
            throw new IllegalArgumentException("Title face must be plain or italic");
        }
    }

    private static void check(double value, double min, double max, String field) {
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException("Title " + field + " must be within " + min + ".." + max);
        }
    }

    JsonObject toJson() {
        JsonObject obj = new JsonObject();
        obj.addProperty("x", x);
        obj.addProperty("y", y);
        obj.addProperty("size", size);
        obj.addProperty("tracking", tracking);
        obj.addProperty("face", face);
        return obj;
    }

    static TitleLayout fromJson(JsonObject obj) {
        return new TitleLayout(CameraKeyframe.requiredNumber(obj, "x"), CameraKeyframe.requiredNumber(obj, "y"),
                CameraKeyframe.requiredNumber(obj, "size"), CameraKeyframe.optionalNumber(obj, "tracking", 0),
                CameraKeyframe.optionalString(obj, "face", "plain"));
    }
}
