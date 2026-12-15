package io.github.singlerr.boombox.mixin;

import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.cinematic.CameraSample;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

/** Replaces the vanilla camera transform with the sampled cinematic keyframe during playback. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    @Final
    private Quaternionf rotation;

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void boombox$applyCamera(CallbackInfo ci) {
        CameraSample sample = BoomboxClient.cameraSampleAndSync();
        if (sample == null) {
            return;
        }
        setPosition(sample.position());
        setRotation(sample.yaw(), sample.pitch());
        if (sample.roll() != 0.0F) {
            // rotateZ composes roll onto the yaw/pitch rotation; rotationZ would overwrite it.
            rotation.rotateZ((float) Math.toRadians(sample.roll()));
        }
    }

    @Inject(method = "calculateFov", at = @At("HEAD"), cancellable = true)
    private void boombox$applyFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        CameraSample sample = BoomboxClient.cameraSample();
        if (sample != null) {
            cir.setReturnValue(sample.fov());
        }
    }
}
