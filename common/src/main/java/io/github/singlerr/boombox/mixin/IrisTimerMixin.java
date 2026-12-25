package io.github.singlerr.boombox.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import io.github.singlerr.boombox.client.BoomboxClient;

/** ShaderPacks move water, clouds and rain with Iris' own clock, which has to follow the film as well. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.SystemTimeUniforms$Timer", remap = false)
public abstract class IrisTimerMixin {
    @ModifyVariable(method = "beginFrame", at = @At("HEAD"), argsOnly = true, require = 0)
    private long boombox$filmTime(long now) {
        return BoomboxClient.controller().shaderClock(now);
    }
}
