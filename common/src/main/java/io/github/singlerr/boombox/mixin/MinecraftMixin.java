package io.github.singlerr.boombox.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.singlerr.boombox.client.BoomboxClient;
import net.minecraft.client.Minecraft;

/**
 * Brings the world to the film time before a frame, and grabs the frame for the export after it has been presented.
 * The low priority puts the film camera in place before Vivecraft reads it for the same frame.
 */
@Mixin(value = Minecraft.class, priority = 900)
public abstract class MinecraftMixin {
    @Inject(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;update(Lnet/minecraft/client/DeltaTracker;)V"))
    private void boombox$beforeFrame(boolean advanceGameTime, CallbackInfo ci) {
        BoomboxClient.cameraSampleAndSync();
    }

    @Inject(method = "renderFrame", at = @At("RETURN"))
    private void boombox$afterFrame(boolean advanceGameTime, CallbackInfo ci) {
        BoomboxClient.afterFrame((Minecraft) (Object) this);
    }
}
