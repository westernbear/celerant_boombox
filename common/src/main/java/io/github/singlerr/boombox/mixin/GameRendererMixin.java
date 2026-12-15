package io.github.singlerr.boombox.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.singlerr.boombox.client.BoomboxPostEffect;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;

/** Injects the Boombox cinematic post effect into the level post-effect chain while active. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    private List<PostChain> appliedPostEffects;

    @ModifyVariable(method = "preparePostEffects", at = @At("HEAD"), argsOnly = true)
    private List<Identifier> boombox$addCinematicPostEffect(List<Identifier> requested) {
        if (!BoomboxPostEffect.wantsEffect()) {
            return requested;
        }
        if (requested.contains(BoomboxPostEffect.EFFECT_ID)) {
            return requested;
        }
        List<Identifier> copy = new ArrayList<>(requested);
        copy.add(BoomboxPostEffect.EFFECT_ID);
        return copy;
    }

    @Inject(method = "applyPostEffects", at = @At("HEAD"))
    private void boombox$updateCinematicPostEffect(CallbackInfo ci) {
        BoomboxPostEffect.updateUniforms(appliedPostEffects);
    }
}
