package io.github.singlerr.boombox.cinematic;

import java.util.Locale;
import java.util.Set;

import com.google.gson.JsonObject;

/**
 * Render/export preset (Unreal Movie Render Queue / Unity Recorder equivalent): output aspect,
 * resolution, fit mode, supersampled motion blur, colour grade, fades, subtitle burn-in and
 * export frame range.
 */
public final class RenderSettings {
    private static final Set<String> PRESETS = Set.of(
            "ultrafast", "superfast", "veryfast", "faster", "fast", "medium", "slow", "slower", "veryslow");

    private OutputAspect aspect = OutputAspect.SOURCE;
    private FitMode fit = FitMode.PAD;
    private int width = 0;
    private int height = 0;
    private int supersample = 1;
    private int crf = 18;
    private String preset = "medium";
    private double rangeStart = 0.0;
    private double rangeEnd = 0.0;
    private float brightness = 0.0F;
    private float contrast = 1.0F;
    private float saturation = 1.0F;
    private float gamma = 1.0F;
    private float vignette = 0.0F;
    private float grain = 0.0F;
    private double fadeIn = 0.0;
    private double fadeOut = 0.0;
    private boolean burnSubtitles = true;
    private boolean antiAliasing = true;
    private float ambientOcclusion = 0.3F;
    private float rayTracing = 0.2F;
    private boolean freezeWorld = false;
    private boolean keepFrames = true;

    public OutputAspect aspect() {
        return aspect;
    }

    public void setAspect(OutputAspect aspect) {
        this.aspect = aspect == null ? OutputAspect.SOURCE : aspect;
    }

    public FitMode fit() {
        return fit;
    }

    public void setFit(FitMode fit) {
        this.fit = fit == null ? FitMode.PAD : fit;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public void setSize(int width, int height) {
        if (width < 0 || height < 0 || width > 7680 || height > 7680) {
            throw new IllegalArgumentException("Size must be 0 (auto) or within 1..7680");
        }
        if ((width > 0 && width < 16) || (height > 0 && height < 16)) {
            throw new IllegalArgumentException("Size must be 0 (auto) or at least 16 pixels");
        }
        this.width = width;
        this.height = height;
    }

    public int supersample() {
        return supersample;
    }

    public void setSupersample(int supersample) {
        if (supersample < 1 || supersample > 8) {
            throw new IllegalArgumentException("Supersample must be within 1..8");
        }
        this.supersample = supersample;
    }

    public int crf() {
        return crf;
    }

    public void setCrf(int crf) {
        if (crf < 0 || crf > 51) {
            throw new IllegalArgumentException("CRF must be within 0..51");
        }
        this.crf = crf;
    }

    public String preset() {
        return preset;
    }

    public void setPreset(String preset) {
        if (preset == null || !PRESETS.contains(preset)) {
            throw new IllegalArgumentException("Preset must be one of " + PRESETS);
        }
        this.preset = preset;
    }

    public double rangeStart() {
        return rangeStart;
    }

    public double rangeEnd() {
        return rangeEnd;
    }

    public void setRange(double start, double end) {
        if (!Double.isFinite(start) || start < 0.0) {
            throw new IllegalArgumentException("Range start must be finite and >= 0");
        }
        if (!Double.isFinite(end) || end < 0.0) {
            throw new IllegalArgumentException("Range end must be finite and >= 0");
        }
        if (end > 0.0 && end <= start) {
            throw new IllegalArgumentException("Range end must be greater than start (or 0 for full duration)");
        }
        this.rangeStart = start;
        this.rangeEnd = end;
    }

    /** Resolves the export range end against the actual project duration. */
    public double resolvedRangeEnd(double projectDuration) {
        return rangeEnd > 0.0 ? Math.min(rangeEnd, projectDuration) : projectDuration;
    }

    public float brightness() {
        return brightness;
    }

    public float contrast() {
        return contrast;
    }

    public float saturation() {
        return saturation;
    }

    public float gamma() {
        return gamma;
    }

    public float vignette() {
        return vignette;
    }

    public float grain() {
        return grain;
    }

    public void setGrade(float brightness, float contrast, float saturation, float gamma, float vignette, float grain) {
        if (!Float.isFinite(brightness) || brightness < -1.0F || brightness > 1.0F) {
            throw new IllegalArgumentException("Brightness must be within -1..1");
        }
        if (!Float.isFinite(contrast) || contrast < 0.0F || contrast > 2.0F) {
            throw new IllegalArgumentException("Contrast must be within 0..2");
        }
        if (!Float.isFinite(saturation) || saturation < 0.0F || saturation > 3.0F) {
            throw new IllegalArgumentException("Saturation must be within 0..3");
        }
        if (!Float.isFinite(gamma) || gamma < 0.1F || gamma > 10.0F) {
            throw new IllegalArgumentException("Gamma must be within 0.1..10");
        }
        if (!Float.isFinite(vignette) || vignette < 0.0F || vignette > 1.0F) {
            throw new IllegalArgumentException("Vignette must be within 0..1");
        }
        if (!Float.isFinite(grain) || grain < 0.0F || grain > 100.0F) {
            throw new IllegalArgumentException("Grain must be within 0..100");
        }
        this.brightness = brightness;
        this.contrast = contrast;
        this.saturation = saturation;
        this.gamma = gamma;
        this.vignette = vignette;
        this.grain = grain;
    }

    public boolean colorGraded() {
        return Math.abs(brightness) > 1e-4 || Math.abs(contrast - 1.0F) > 1e-4
                || Math.abs(saturation - 1.0F) > 1e-4 || Math.abs(gamma - 1.0F) > 1e-4
                || vignette > 1e-4 || grain > 1e-4;
    }

    public double fadeIn() {
        return fadeIn;
    }

    public double fadeOut() {
        return fadeOut;
    }

    public void setFade(double fadeIn, double fadeOut) {
        if (!Double.isFinite(fadeIn) || fadeIn < 0.0 || !Double.isFinite(fadeOut) || fadeOut < 0.0) {
            throw new IllegalArgumentException("Fades must be finite and >= 0");
        }
        this.fadeIn = fadeIn;
        this.fadeOut = fadeOut;
    }

    public boolean burnSubtitles() {
        return burnSubtitles;
    }

    public void setBurnSubtitles(boolean value) {
        this.burnSubtitles = value;
    }

    public boolean hasFade() {
        return fadeIn > 0.0 || fadeOut > 0.0;
    }

    public boolean antiAliasing() {
        return antiAliasing;
    }

    public void setAntiAliasing(boolean antiAliasing) {
        this.antiAliasing = antiAliasing;
    }

    public float ambientOcclusion() {
        return ambientOcclusion;
    }

    public void setAmbientOcclusion(float ambientOcclusion) {
        if (!Float.isFinite(ambientOcclusion) || ambientOcclusion < 0.0F || ambientOcclusion > 1.0F) {
            throw new IllegalArgumentException("Ambient occlusion must be within 0..1");
        }
        this.ambientOcclusion = ambientOcclusion;
    }

    public float rayTracing() {
        return rayTracing;
    }

    public void setRayTracing(float rayTracing) {
        if (!Float.isFinite(rayTracing) || rayTracing < 0.0F || rayTracing > 1.0F) {
            throw new IllegalArgumentException("Ray tracing strength must be within 0..1");
        }
        this.rayTracing = rayTracing;
    }

    public boolean screenSpaceEffectsEnabled() {
        return antiAliasing || ambientOcclusion > 0.001F || rayTracing > 0.001F;
    }

    public boolean freezeWorld() {
        return freezeWorld;
    }

    public void setFreezeWorld(boolean freezeWorld) {
        this.freezeWorld = freezeWorld;
    }

    /** False when the PNG frames may go once the film is encoded. */
    public boolean keepFrames() {
        return keepFrames;
    }

    public void setKeepFrames(boolean keepFrames) {
        this.keepFrames = keepFrames;
    }

    /** True when ffmpeg must resize/crop/pad the captured frames. */
    public boolean transformsFrame() {
        return aspect != OutputAspect.SOURCE || width > 0 || height > 0;
    }

    public int effectiveWidth() {
        return effectiveDimension(true);
    }

    public int effectiveHeight() {
        return effectiveDimension(false);
    }

    private int effectiveDimension(boolean wantWidth) {
        double ratio = aspect.ratio() > 0.0 ? aspect.ratio() : 16.0 / 9.0;
        boolean widthOnly = width > 0 && height == 0;
        if (width > 0 || height > 0) {
            if (width > 0 && height > 0) {
                return wantWidth ? width : height;
            }
            if (widthOnly) {
                return wantWidth ? width : (int) Math.max(16, Math.round(width / ratio));
            }
            return wantWidth ? (int) Math.max(16, Math.round(height * ratio)) : height;
        }
        if (aspect == OutputAspect.SOURCE) {
            return 0;
        }
        if (ratio >= 1.0) {
            return wantWidth ? (int) Math.round(1080.0 * ratio) : 1080;
        }
        return wantWidth ? 1080 : (int) Math.round(1080.0 / ratio);
    }

    public RenderSettings copy() {
        RenderSettings copy = new RenderSettings();
        copy.aspect = aspect;
        copy.fit = fit;
        copy.width = width;
        copy.height = height;
        copy.supersample = supersample;
        copy.crf = crf;
        copy.preset = preset;
        copy.rangeStart = rangeStart;
        copy.rangeEnd = rangeEnd;
        copy.brightness = brightness;
        copy.contrast = contrast;
        copy.saturation = saturation;
        copy.gamma = gamma;
        copy.vignette = vignette;
        copy.grain = grain;
        copy.fadeIn = fadeIn;
        copy.fadeOut = fadeOut;
        copy.burnSubtitles = burnSubtitles;
        copy.antiAliasing = antiAliasing;
        copy.ambientOcclusion = ambientOcclusion;
        copy.rayTracing = rayTracing;
        copy.freezeWorld = freezeWorld;
        copy.keepFrames = keepFrames;
        return copy;
    }

    public void copyFrom(RenderSettings other) {
        if (other == null) {
            return;
        }
        aspect = other.aspect;
        fit = other.fit;
        width = other.width;
        height = other.height;
        supersample = other.supersample;
        crf = other.crf;
        preset = other.preset;
        rangeStart = other.rangeStart;
        rangeEnd = other.rangeEnd;
        brightness = other.brightness;
        contrast = other.contrast;
        saturation = other.saturation;
        gamma = other.gamma;
        vignette = other.vignette;
        grain = other.grain;
        fadeIn = other.fadeIn;
        fadeOut = other.fadeOut;
        burnSubtitles = other.burnSubtitles;
        antiAliasing = other.antiAliasing;
        ambientOcclusion = other.ambientOcclusion;
        rayTracing = other.rayTracing;
        freezeWorld = other.freezeWorld;
        keepFrames = other.keepFrames;
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("aspect", aspect.name().toLowerCase(Locale.ROOT));
        object.addProperty("fit", fit.name().toLowerCase(Locale.ROOT));
        object.addProperty("width", width);
        object.addProperty("height", height);
        object.addProperty("supersample", supersample);
        object.addProperty("crf", crf);
        object.addProperty("preset", preset);
        object.addProperty("rangeStart", rangeStart);
        object.addProperty("rangeEnd", rangeEnd);
        object.addProperty("brightness", brightness);
        object.addProperty("contrast", contrast);
        object.addProperty("saturation", saturation);
        object.addProperty("gamma", gamma);
        object.addProperty("vignette", vignette);
        object.addProperty("grain", grain);
        object.addProperty("fadeIn", fadeIn);
        object.addProperty("fadeOut", fadeOut);
        object.addProperty("burnSubtitles", burnSubtitles);
        object.addProperty("antiAliasing", antiAliasing);
        object.addProperty("ambientOcclusion", ambientOcclusion);
        object.addProperty("rayTracing", rayTracing);
        object.addProperty("freezeWorld", freezeWorld);
        object.addProperty("keepFrames", keepFrames);
        return object;
    }

    public static RenderSettings fromJson(JsonObject object, RenderSettings fallback) {
        RenderSettings settings = new RenderSettings();
        if (object == null) {
            return fallback == null ? settings : fallback;
        }
        try {
            settings.setAspect(OutputAspect.parse(CameraKeyframe.optionalString(object, "aspect", "source")));
            settings.setFit(FitMode.parse(CameraKeyframe.optionalString(object, "fit", "pad")));
            settings.setSize((int) CameraKeyframe.optionalNumber(object, "width", 0.0),
                    (int) CameraKeyframe.optionalNumber(object, "height", 0.0));
            settings.setSupersample((int) CameraKeyframe.optionalNumber(object, "supersample", 1.0));
            settings.setCrf((int) CameraKeyframe.optionalNumber(object, "crf", 18.0));
            settings.setPreset(CameraKeyframe.optionalString(object, "preset", "medium"));
            settings.setRange(CameraKeyframe.optionalNumber(object, "rangeStart", 0.0),
                    CameraKeyframe.optionalNumber(object, "rangeEnd", 0.0));
            settings.setGrade(
                    (float) CameraKeyframe.optionalNumber(object, "brightness", 0.0),
                    (float) CameraKeyframe.optionalNumber(object, "contrast", 1.0),
                    (float) CameraKeyframe.optionalNumber(object, "saturation", 1.0),
                    (float) CameraKeyframe.optionalNumber(object, "gamma", 1.0),
                    (float) CameraKeyframe.optionalNumber(object, "vignette", 0.0),
                    (float) CameraKeyframe.optionalNumber(object, "grain", 0.0));
            settings.setFade(CameraKeyframe.optionalNumber(object, "fadeIn", 0.0),
                    CameraKeyframe.optionalNumber(object, "fadeOut", 0.0));
            settings.setBurnSubtitles(CameraKeyframe.optionalBoolean(object, "burnSubtitles", true));
            settings.setAntiAliasing(CameraKeyframe.optionalBoolean(object, "antiAliasing", true));
            settings.setAmbientOcclusion((float) CameraKeyframe.optionalNumber(object, "ambientOcclusion", 0.3));
            settings.setRayTracing((float) CameraKeyframe.optionalNumber(object, "rayTracing", 0.2));
            settings.setFreezeWorld(CameraKeyframe.optionalBoolean(object, "freezeWorld", false));
            settings.setKeepFrames(CameraKeyframe.optionalBoolean(object, "keepFrames", true));
            return settings;
        } catch (RuntimeException exception) {
            return fallback == null ? new RenderSettings() : fallback;
        }
    }

    public enum OutputAspect {
        SOURCE(-1.0, "source"),
        WIDE_16_9(16.0 / 9.0, "16:9"),
        VERTICAL_9_16(9.0 / 16.0, "9:16"),
        SQUARE_1_1(1.0, "1:1"),
        CLASSIC_4_3(4.0 / 3.0, "4:3"),
        CINEMA_21_9(21.0 / 9.0, "21:9");

        private final double ratio;
        private final String label;

        OutputAspect(double ratio, String label) {
            this.ratio = ratio;
            this.label = label;
        }

        public double ratio() {
            return ratio;
        }

        public String label() {
            return label;
        }

        public static OutputAspect parse(String value) {
            if (value == null) {
                return SOURCE;
            }
            String normalized = value.trim().toLowerCase(Locale.ROOT).replace('-', '_');
            switch (normalized) {
                case "16:9", "16_9", "wide", "wide_16_9" -> {
                    return WIDE_16_9;
                }
                case "9:16", "9_16", "vertical", "vertical_9_16", "shorts" -> {
                    return VERTICAL_9_16;
                }
                case "1:1", "1_1", "square", "square_1_1" -> {
                    return SQUARE_1_1;
                }
                case "4:3", "4_3", "classic", "classic_4_3" -> {
                    return CLASSIC_4_3;
                }
                case "21:9", "21_9", "cinema", "cinema_21_9" -> {
                    return CINEMA_21_9;
                }
                default -> {
                    return SOURCE;
                }
            }
        }
    }

    public enum FitMode {
        PAD,
        CROP;

        public static FitMode parse(String value) {
            if (value != null && value.trim().equalsIgnoreCase("crop")) {
                return CROP;
            }
            return PAD;
        }
    }
}
