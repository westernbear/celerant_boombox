package io.github.singlerr.boombox.mixin;

import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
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

    /** Vivecraft places the cameras of the headset itself and skips the injection below; they keep their own view. */
    @Unique
    private boolean boombox$placed;

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void boombox$applyCamera(CallbackInfo ci) {
        CameraSample sample = BoomboxClient.cameraSample();
        if (sample == null) {
            return;
        }
        boombox$placed = true;
        setPosition(sample.position());
        setRotation(sample.yaw(), sample.pitch());
        if (sample.roll() != 0.0F) {
            // rotateZ composes roll onto the yaw/pitch rotation; rotationZ would overwrite it.
            rotation.rotateZ((float) Math.toRadians(sample.roll()));
        }
    }

    @Inject(method = "calculateFov", at = @At("HEAD"), cancellable = true)
    private void boombox$applyFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        CameraSample sample = boombox$placed ? BoomboxClient.cameraSample() : null;
        boombox$placed = false;
        if (sample != null) {
            cir.setReturnValue(sample.fov());
        }
    }

    /** The game draws the own player for a detached camera only, and in a headset no camera is detached. */
    @Inject(method = "isDetached", at = @At("RETURN"), cancellable = true)
    private void boombox$showTake(CallbackInfoReturnable<Boolean> cir) {
        if (BoomboxClient.shownTake() != null) {
            cir.setReturnValue(true);
        }
    }
}
