package io.github.singlerr.boombox.client;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.singlerr.boombox.CelerantBoombox;
import io.github.singlerr.boombox.cinematic.ExpressionState;
import net.minecraft.world.phys.Vec3;

/**
 * Optional reflection bridge to Celerant. The public API is read-only, so expression keys and
 * avatar-mode toggling go through the runtime methods directly. Every call is best-effort:
 * missing or changed Celerant internals never crash the recorder.
 */
public final class CelerantBridge {
    public record AvatarInfo(
            String path, float scale, boolean enabled, boolean active,
            String expression, float expressionWeight) {
    }

    private static boolean present;
    private static boolean resolved;
    private static boolean warned;

    private static Method apiGet;
    private static Method localAvatar;
    private static Method handleLoadedPath;
    private static Method handleScale;
    private static Method handleAvatarEnabled;
    private static Method handleActiveExpression;
    private static Method handleActiveExpressionWeight;

    private static Method runtimeGetInstance;
    private static Method runtimeSetExpression;
    private static Method runtimeSetExpressions;
    private static Method runtimeSetExpressionMix;
    private static Method runtimeClearExpression;
    private static Method runtimeSetAvatarEnabled;
    private static Method runtimeIsLocalAvatarActive;
    private static Method runtimeExpressionNames;
    private static Method runtimeSetPoseOverride;
    private static Method runtimeSetPoseOverrideTranslations;
    private static Method runtimeClearPoseOverride;
    private static Method runtimeHasPoseOverride;
    private static Method runtimeSetTrackingPose;
    private static Field runtimeTrackingPose;
    private static Field runtimeTrackingTranslations;
    private static Method runtimeSkeletonProfile;
    private static Method runtimeSetSpringBoneEnabled;
    private static Method runtimeSpringBonesEnabled;
    private static Method runtimeLoad;
    private static Method runtimeUnload;
    private static Method runtimePlace;

    private CelerantBridge() {
    }

    public static void setPresent(boolean value) {
        present = value;
        resolved = false;
        warned = false;
        apiGet = null;
        localAvatar = null;
        runtimeGetInstance = null;
        runtimeSetExpression = null;
        runtimeSetExpressions = null;
        runtimeSetExpressionMix = null;
        runtimeClearExpression = null;
        runtimeSetAvatarEnabled = null;
        runtimeExpressionNames = null;
        runtimeSetPoseOverride = null;
        runtimeSetPoseOverrideTranslations = null;
        runtimeClearPoseOverride = null;
        runtimeHasPoseOverride = null;
        runtimeSetTrackingPose = null;
        runtimeTrackingPose = null;
        runtimeTrackingTranslations = null;
        runtimeSkeletonProfile = null;
        runtimeSetSpringBoneEnabled = null;
        runtimeSpringBonesEnabled = null;
        runtimeLoad = null;
        runtimeUnload = null;
        runtimePlace = null;
    }

    public static boolean available() {
        return resolve() && (apiGet != null || runtimeSetExpression != null);
    }

    private static synchronized boolean resolve() {
        if (resolved) {
            return present;
        }
        resolved = true;
        if (!present) {
            return false;
        }
        try {
            Class<?> apiClass = Class.forName("io.github.westernbear.celerant.api.CelerantApi");
            apiGet = apiClass.getMethod("get");
            localAvatar = apiClass.getMethod("localAvatar");
            Class<?> handleClass = Class.forName("io.github.westernbear.celerant.api.VrmAvatarHandle");
            handleLoadedPath = handleClass.getMethod("loadedPath");
            handleScale = handleClass.getMethod("scale");
            handleAvatarEnabled = handleClass.getMethod("avatarEnabled");
            handleActiveExpression = handleClass.getMethod("activeExpression");
            handleActiveExpressionWeight = handleClass.getMethod("activeExpressionWeight");
        } catch (Throwable throwable) {
            warnOnce("Celerant public API not accessible: " + throwable);
        }
        try {
            Class<?> runtimeClass = Class.forName("io.github.westernbear.celerant.client.VrmRuntime");
            runtimeGetInstance = runtimeClass.getMethod("getInstance");
            runtimeSetExpression = accessible(runtimeClass.getDeclaredMethod(
                    "setExpression", String.class, float.class));
            runtimeClearExpression = accessible(runtimeClass.getDeclaredMethod("clearExpression"));
            runtimeSetAvatarEnabled = accessible(runtimeClass.getDeclaredMethod(
                    "setAvatarEnabled", boolean.class));
            runtimeIsLocalAvatarActive = runtimeClass.getMethod("isLocalAvatarActive");
            runtimeExpressionNames = accessible(runtimeClass.getDeclaredMethod("expressionNames"));
        } catch (Throwable throwable) {
            warnOnce("Celerant runtime hooks not accessible: " + throwable);
        }
        try {
            Class<?> runtimeClass = Class.forName("io.github.westernbear.celerant.client.VrmRuntime");
            runtimeSetExpressions = optionalAccessible(runtimeClass, "setExpressions", Map.class);
            runtimeSetExpressionMix = optionalAccessible(runtimeClass, "setExpressionMix", Map.class);
            runtimeSetPoseOverride = optionalAccessible(runtimeClass, "setPoseOverride", Map.class);
            runtimeSetPoseOverrideTranslations = optionalAccessible(runtimeClass, "setPoseOverride",
                    Map.class, Map.class);
            runtimeClearPoseOverride = optionalAccessible(runtimeClass, "clearPoseOverride");
            runtimeHasPoseOverride = optionalAccessible(runtimeClass, "hasPoseOverride");
            runtimeSkeletonProfile = optionalAccessible(runtimeClass, "skeletonProfile");
            runtimeSetSpringBoneEnabled = optionalAccessible(runtimeClass, "setSpringBoneEnabled", boolean.class);
            runtimeSpringBonesEnabled = optionalAccessible(runtimeClass, "springBonesEnabled");
            runtimeLoad = optionalAccessible(runtimeClass, "load", String.class, Vec3.class);
            runtimeUnload = optionalAccessible(runtimeClass, "unload");
            runtimePlace = optionalAccessible(runtimeClass, "place", Vec3.class);
            runtimeSetTrackingPose = optionalAccessible(runtimeClass, "setTrackingPoseOverride", Map.class, Map.class);
            runtimeTrackingPose = runtimeClass.getDeclaredField("trackingPose");
            runtimeTrackingPose.setAccessible(true);
            runtimeTrackingTranslations = runtimeClass.getDeclaredField("trackingPoseTranslations");
            runtimeTrackingTranslations.setAccessible(true);
        } catch (Throwable ignored) {
            // optional cinematic hooks require the extended Celerant API
        }
        return present;
    }

    private static Method optionalAccessible(Class<?> owner, String name, Class<?>... parameterTypes) {
        try {
            return accessible(owner.getDeclaredMethod(name, parameterTypes));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method accessible(Method method) {
        method.setAccessible(true);
        return method;
    }

    private static void warnOnce(String message) {
        if (!warned) {
            warned = true;
            CelerantBoombox.LOGGER.warn("[Boombox] {}", message);
        }
    }

    private static Object runtime() {
        if (!resolve() || runtimeGetInstance == null) {
            return null;
        }
        try {
            return runtimeGetInstance.invoke(null);
        } catch (Throwable throwable) {
            return null;
        }
    }

    private static Object api() {
        if (!resolve() || apiGet == null) {
            return null;
        }
        try {
            return apiGet.invoke(null);
        } catch (Throwable throwable) {
            return null;
        }
    }

    public static Optional<AvatarInfo> readAvatar() {
        Object api = api();
        if (api == null || localAvatar == null) {
            return Optional.empty();
        }
        try {
            Object optional = localAvatar.invoke(api);
            if (!(optional instanceof Optional<?> handleOptional) || handleOptional.isEmpty()) {
                return Optional.empty();
            }
            Object handle = handleOptional.get();
            String path = ((Optional<?>) handleLoadedPath.invoke(handle))
                    .map(Object::toString).orElse(null);
            float scale = (Float) handleScale.invoke(handle);
            boolean enabled = (Boolean) handleAvatarEnabled.invoke(handle);
            String expression = ((Optional<?>) handleActiveExpression.invoke(handle))
                    .map(Object::toString).orElse(null);
            float weight = (Float) handleActiveExpressionWeight.invoke(handle);
            boolean active = enabled;
            Object runtime = runtime();
            if (runtime != null && runtimeIsLocalAvatarActive != null) {
                try {
                    active = (Boolean) runtimeIsLocalAvatarActive.invoke(runtime);
                } catch (Throwable ignored) {
                    active = enabled;
                }
            }
            return Optional.of(new AvatarInfo(path, scale, enabled, active, expression, weight));
        } catch (Throwable throwable) {
            return Optional.empty();
        }
    }

    /** Applies a named VRM expression. A blank name or zero weight clears the active expression. */
    public static boolean applyExpression(String name, float weight) {
        if (name == null || name.isBlank() || weight <= 0.0F) {
            return clearExpression();
        }
        return applySingle(runtime(), name, weight);
    }

    /**
     * Applies an evaluated expression mix. If Celerant exposes a multi-expression hook
     * ({@code setExpressions(Map)}) all active morphs are sent; otherwise the strongest active
     * expression (the dominant one) is applied through the single-expression runtime API.
     */
    public static boolean applyExpressionState(ExpressionState state) {
        if (state == null || state.isEmpty() || state.dominantName() == null || state.dominantWeight() <= 0.0F) {
            return clearExpression();
        }
        Object runtime = runtime();
        if (runtime == null) {
            return false;
        }
        Map<String, Float> values = new LinkedHashMap<>(state.values());
        for (Method hook : new Method[]{runtimeSetExpressionMix, runtimeSetExpressions}) {
            if (hook == null || values.isEmpty()) {
                continue;
            }
            try {
                Object result = hook.invoke(runtime, values);
                if (result instanceof Boolean applied && applied) {
                    return true;
                }
            } catch (Throwable throwable) {
                // fall through to the single-expression path
            }
        }
        return applySingle(runtime, state.dominantName(), state.dominantWeight());
    }

    /**
     * Installs a manual humanoid pose override on Celerant. Returns false when Celerant is
     * missing or does not expose the extended pose hook (camera/expression features still work).
     */
    public static boolean setPose(Map<String, float[]> eulerDeltas) {
        return setPose(eulerDeltas, Map.of());
    }

    /** Installs pose Euler deltas plus optional per-bone local translation deltas. */
    public static boolean setPose(Map<String, float[]> eulerDeltas, Map<String, float[]> translations) {
        Object runtime = runtime();
        if (runtime == null) {
            return false;
        }
        try {
            LinkedHashMap<String, float[]> boneCopy = new LinkedHashMap<>(eulerDeltas);
            LinkedHashMap<String, float[]> translationCopy = new LinkedHashMap<>(translations);
            if (runtimeSetPoseOverrideTranslations != null && !translationCopy.isEmpty()) {
                Object result = runtimeSetPoseOverrideTranslations.invoke(runtime, boneCopy, translationCopy);
                if (result instanceof Boolean applied && applied) {
                    return true;
                }
            }
            if (runtimeSetPoseOverride == null) {
                return false;
            }
            Object result = runtimeSetPoseOverride.invoke(runtime, boneCopy);
            return result instanceof Boolean applied && applied;
        } catch (Throwable throwable) {
            return false;
        }
    }

    /** Actual VRM humanoid joint rest positions from Celerant, when available. */
    @SuppressWarnings("unchecked")
    public static Optional<Map<String, float[]>> skeletonProfile() {
        Object runtime = runtime();
        if (runtime == null || runtimeSkeletonProfile == null) {
            return Optional.empty();
        }
        try {
            Object result = runtimeSkeletonProfile.invoke(runtime);
            if (result instanceof Map<?, ?> raw && !raw.isEmpty()) {
                LinkedHashMap<String, float[]> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : raw.entrySet()) {
                    if (entry.getKey() instanceof String key && entry.getValue() instanceof float[] values
                            && values.length >= 3) {
                        copy.put(key, new float[]{values[0], values[1], values[2]});
                    }
                }
                return copy.isEmpty() ? Optional.empty() : Optional.of(copy);
            }
        } catch (Throwable ignored) {
            // older Celerant builds do not expose skeleton profile
        }
        return Optional.empty();
    }

    public static boolean clearPose() {
        Object runtime = runtime();
        if (runtime == null || runtimeClearPoseOverride == null) {
            return false;
        }
        try {
            Object result = runtimeClearPoseOverride.invoke(runtime);
            return result instanceof Boolean cleared && cleared;
        } catch (Throwable throwable) {
            return false;
        }
    }

    public static boolean hasPose() {
        Object runtime = runtime();
        if (runtime == null || runtimeHasPoseOverride == null) {
            return false;
        }
        try {
            Object result = runtimeHasPoseOverride.invoke(runtime);
            return result instanceof Boolean active && active;
        } catch (Throwable throwable) {
            return false;
        }
    }

    /**
     * The full-body pose that is on the avatar now, from live VR or from {@link #setTrackingPose}: a new unmodifiable
     * map for every pose, with a rotation {@code [x, y, z, w]} for each bone. Null without one.
     */
    public static Map<String, float[]> trackingPose() {
        resolve();
        return tracking(runtimeTrackingPose);
    }

    /** The model-space offset of the hips in {@link #trackingPose}. */
    public static float[] trackingHips() {
        Map<String, float[]> translations = tracking(runtimeTrackingTranslations);
        float[] hips = translations == null ? null : translations.get("hips");
        return hips == null ? new float[3] : hips;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, float[]> tracking(Field field) {
        Object runtime = runtime();
        if (runtime == null || field == null) {
            return null;
        }
        try {
            return (Map<String, float[]>) field.get(runtime);
        } catch (Throwable throwable) {
            return null;
        }
    }

    /** Puts a recorded full-body pose on the avatar and returns what {@link #trackingPose} is then, or null. */
    public static Map<String, float[]> setTrackingPose(Map<String, float[]> rotations, float[] hips) {
        Object runtime = runtime();
        if (runtime == null || runtimeSetTrackingPose == null) {
            return null;
        }
        try {
            return Boolean.TRUE.equals(runtimeSetTrackingPose.invoke(runtime, rotations, Map.of("hips", hips)))
                    ? trackingPose() : null;
        } catch (Throwable throwable) {
            return null;
        }
    }

    public static boolean setSpringBonesEnabled(boolean enabled) {
        Object runtime = runtime();
        if (runtime == null || runtimeSetSpringBoneEnabled == null) {
            return false;
        }
        try {
            Object result = runtimeSetSpringBoneEnabled.invoke(runtime, enabled);
            return result instanceof Boolean changed ? changed : true;
        } catch (Throwable throwable) {
            return false;
        }
    }

    public static Optional<Boolean> springBonesEnabled() {
        Object runtime = runtime();
        if (runtime == null || runtimeSpringBonesEnabled == null) {
            return Optional.empty();
        }
        try {
            Object result = runtimeSpringBonesEnabled.invoke(runtime);
            return result instanceof Boolean enabled ? Optional.of(enabled) : Optional.empty();
        } catch (Throwable throwable) {
            return Optional.empty();
        }
    }

    /**
     * Loads a VRM through Celerant's runtime, bypassing client command registration differences
     * between loader builds. Used by automation and the live integration GameTest.
     */
    public static boolean loadAvatar(String file, double x, double y, double z) {
        Object runtime = runtime();
        if (runtime == null || runtimeLoad == null) {
            return false;
        }
        try {
            if (runtimePlace != null) {
                runtimePlace.invoke(runtime, new Vec3(x, y, z));
            }
            Object result = runtimeLoad.invoke(runtime, file, new Vec3(x, y, z));
            return result instanceof Boolean loaded && loaded;
        } catch (Throwable throwable) {
            return false;
        }
    }

    public static boolean unloadAvatar() {
        Object runtime = runtime();
        if (runtime == null || runtimeUnload == null) {
            return false;
        }
        try {
            Object result = runtimeUnload.invoke(runtime);
            return result instanceof Boolean unloaded && unloaded;
        } catch (Throwable throwable) {
            return false;
        }
    }

    private static boolean applySingle(Object runtime, String name, float weight) {
        if (runtime == null || runtimeSetExpression == null) {
            return false;
        }
        try {
            Object result = runtimeSetExpression.invoke(runtime, name, weight);
            return result instanceof Boolean applied && applied;
        } catch (InvocationTargetException exception) {
            warnOnce("Celerant setExpression failed: " + exception.getCause());
            return false;
        } catch (Throwable throwable) {
            warnOnce("Celerant setExpression failed: " + throwable);
            return false;
        }
    }

    public static boolean clearExpression() {
        Object runtime = runtime();
        if (runtime == null || runtimeClearExpression == null) {
            return false;
        }
        try {
            Object result = runtimeClearExpression.invoke(runtime);
            return result instanceof Boolean cleared && cleared;
        } catch (Throwable throwable) {
            return false;
        }
    }

    public static boolean setAvatarEnabled(boolean enabled) {
        Object runtime = runtime();
        if (runtime == null || runtimeSetAvatarEnabled == null) {
            return false;
        }
        try {
            Object result = runtimeSetAvatarEnabled.invoke(runtime, enabled);
            return result instanceof Boolean changed;
        } catch (Throwable throwable) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    public static List<String> expressionNames() {
        Object runtime = runtime();
        if (runtime == null || runtimeExpressionNames == null) {
            return List.of();
        }
        try {
            Object result = runtimeExpressionNames.invoke(runtime);
            if (result instanceof List<?> names) {
                return (List<String>) names;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return List.of();
    }
}
