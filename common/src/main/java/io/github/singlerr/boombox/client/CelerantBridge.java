package io.github.singlerr.boombox.client;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import io.github.singlerr.boombox.CelerantBoombox;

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
    private static Method runtimeClearExpression;
    private static Method runtimeSetAvatarEnabled;
    private static Method runtimeIsLocalAvatarActive;
    private static Method runtimeExpressionNames;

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
        runtimeClearExpression = null;
        runtimeSetAvatarEnabled = null;
        runtimeExpressionNames = null;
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
        return present;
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
        Object runtime = runtime();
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
