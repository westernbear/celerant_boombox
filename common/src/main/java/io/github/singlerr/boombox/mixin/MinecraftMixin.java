package io.github.singlerr.boombox.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.singlerr.boombox.client.BoomboxClient;
import net.minecraft.client.Minecraft;

/** Grabs each rendered frame for cinematic export after the frame has been presented. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "renderFrame", at = @At("RETURN"))
    private void boombox$afterFrame(boolean advanceGameTime, CallbackInfo ci) {
        BoomboxClient.afterFrame((Minecraft) (Object) this);
    }
}
