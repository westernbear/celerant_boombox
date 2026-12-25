package io.github.singlerr.boombox.client;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;

import io.github.singlerr.boombox.CelerantBoombox;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.FocusState;
import io.github.singlerr.boombox.cinematic.HitKeyframe;
import io.github.singlerr.boombox.cinematic.RenderSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

/**
 * Drives the {@code celerant_boombox:cinematic} post effect: depth-of-field bokeh from the
 * timeline focus track, FXAA anti-aliasing and screen-space ray-marched ambient occlusion.
 * The effect runs after the level pass (so exports include it) and before the HUD overlay.
 */
public final class BoomboxPostEffect {
    public static final Identifier EFFECT_ID = Identifier.fromNamespaceAndPath("celerant_boombox", "cinematic");
    private static final String UNIFORM_BLOCK = "CinematicConfig";
    private static Field passesField;
    private static Field customUniformsField;
    private static GpuBuffer dynamicUniformBuffer;
    private static boolean reflectionFailed;
    private static boolean updateWarned;

    private BoomboxPostEffect() {
    }

    public static boolean wantsEffect() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) {
            return false;
        }
        CinematicController controller = BoomboxClient.controller();
        if (!controller.isPlaying() && !controller.isEditorPreviewActive()) {
            return false;
        }
        // Shake, flashes, and blur belong to the film camera; in a headset they make people sick.
        if (VivecraftBridge.drawsHeadset()) {
            return false;
        }
        CinematicProject project = controller.project();
        return project.renderSettings().screenSpaceEffectsEnabled() || project.hasDepthOfField()
                || !project.hits().isEmpty();
    }

    /** [focusDistance, focusRange, blur, fxaa, ao, near, far, reverseDepth, rayStrength, aspect, tanHalfFov,
     * hitZoom, hitSplit, hitFlash, hitInvert, hitShakeX, hitShakeY]. */
    public static float[] currentUniforms() {
        Minecraft client = Minecraft.getInstance();
        CinematicController controller = BoomboxClient.controller();
        CinematicProject project = controller.project();
        RenderSettings render = project.renderSettings();
        Double time = controller.activeTime();
        FocusState focus = time == null ? FocusState.DISABLED : project.focusAt(time);
        float far = 512.0F;
        float near = 0.05F;
        float aspect = 16.0F / 9.0F;
        float tanHalfFov = 0.7F;
        if (client != null && client.gameRenderer != null
                && client.gameRenderer.gameRenderState() != null
                && client.gameRenderer.gameRenderState().levelRenderState != null
                && client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState != null) {
            var cameraState = client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
            float depthFar = cameraState.depthFar;
            if (Float.isFinite(depthFar) && depthFar > 1.0F) {
                far = depthFar;
            }
        }
        if (client != null && client.options != null) {
            try {
                Integer fovValue = client.options.fov().get();
                if (fovValue != null && fovValue > 1 && fovValue < 179) {
                    tanHalfFov = (float) Math.tan(Math.toRadians(fovValue * 0.5));
                }
            } catch (RuntimeException ignored) {
                // keep fallback FOV
            }
        }
        if (client != null && client.getWindow() != null && client.getWindow().getHeight() > 0) {
            aspect = (float) client.getWindow().getWidth() / (float) client.getWindow().getHeight();
        }
        double now = time == null ? 0.0 : time;
        float shake = time == null ? 0.0F : project.hitAt(HitKeyframe.Kind.SHAKE, now) * 0.01F;
        return new float[]{
                (float) focus.distance(),
                (float) focus.range(),
                focus.enabled() ? focus.blur() : 0.0F,
                render.antiAliasing() ? 1.0F : 0.0F,
                render.ambientOcclusion(),
                near,
                far,
                1.0F,
                render.rayTracing(),
                aspect,
                tanHalfFov,
                time == null ? 0.0F : project.hitAt(HitKeyframe.Kind.ZOOM, now),
                time == null ? 0.0F : project.hitAt(HitKeyframe.Kind.SPLIT, now) * 0.01F,
                time == null ? 0.0F : project.hitAt(HitKeyframe.Kind.FLASH, now),
                time == null ? 0.0F : project.hitAt(HitKeyframe.Kind.INVERT, now),
                // Two frequencies without a common beat, so the picture rattles instead of swinging.
                shake * (float) Math.sin(now * 83.0),
                shake * (float) Math.cos(now * 109.0)
        };
    }

    /** Writes dynamic focus/FXAA/AO values into the loaded post chain's uniform buffer. */
    public static void updateUniforms(List<PostChain> appliedPostEffects) {
        if (appliedPostEffects == null || appliedPostEffects.isEmpty()) {
            return;
        }
        boolean found = false;
        for (PostChain chain : appliedPostEffects) {
            if (chain == null || !EFFECT_ID.equals(chain.id())) {
                continue;
            }
            found = true;
            writeChain(chain, currentUniforms());
        }
        if (!found) {
            return;
        }
    }

    private static void writeChain(PostChain chain, float[] values) {
        if (reflectionFailed) {
            return;
        }
        try {
            if (passesField == null) {
                passesField = PostChain.class.getDeclaredField("passes");
                passesField.setAccessible(true);
                customUniformsField = PostPass.class.getDeclaredField("customUniforms");
                customUniformsField.setAccessible(true);
            }
            Object passesObject = passesField.get(chain);
            if (!(passesObject instanceof List<?> passes)) {
                return;
            }
            // A std140 block ends on a multiple of 16 bytes.
            byte[] bytes = new byte[(values.length + 3) / 4 * 4 * Float.BYTES];
            ByteBuffer packed = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder());
            for (float value : values) {
                packed.putFloat(value);
            }
            for (Object passObject : passes) {
                if (!(passObject instanceof PostPass pass)) {
                    continue;
                }
                Object uniformsObject = customUniformsField.get(pass);
                if (!(uniformsObject instanceof Map<?, ?> rawUniforms)) {
                    continue;
                }
                if (rawUniforms.get(UNIFORM_BLOCK) == null) {
                    continue;
                }
                if (dynamicUniformBuffer == null || dynamicUniformBuffer.isClosed()) {
                    ByteBuffer initial = ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());
                    initial.put(packed.array(), 0, bytes.length);
                    initial.flip();
                    dynamicUniformBuffer = RenderSystem.getDevice().createBuffer(
                            () -> "Boombox cinematic uniforms",
                            GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE,
                            initial);
                }
                @SuppressWarnings("unchecked")
                Map<String, GpuBuffer> uniforms = (Map<String, GpuBuffer>) rawUniforms;
                if (uniforms.get(UNIFORM_BLOCK) != dynamicUniformBuffer) {
                    uniforms.put(UNIFORM_BLOCK, dynamicUniformBuffer);
                }
                try (var view = dynamicUniformBuffer.map(false, true)) {
                    ByteBuffer mapped = view.data().order(ByteOrder.nativeOrder());
                    mapped.clear();
                    mapped.put(packed.array(), 0, bytes.length);
                    mapped.flip();
                }
            }
        } catch (Throwable throwable) {
            reflectionFailed = true;
            if (!updateWarned) {
                updateWarned = true;
                CelerantBoombox.LOGGER.warn("[Boombox] Cinematic post-effect uniform update unavailable; "
                        + "using static JSON defaults: {}", throwable.toString());
            }
        }
    }
}
