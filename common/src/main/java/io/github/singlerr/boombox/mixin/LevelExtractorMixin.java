package io.github.singlerr.boombox.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.singlerr.boombox.client.BoomboxClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;

/** The game would cull the player by where they really are, and not by where the take shows them. */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
    @Inject(method = "isEntityVisible", at = @At("HEAD"), cancellable = true)
    private void boombox$keepTake(Entity entity, Frustum frustum, double camX, double camY, double camZ,
            float partialTicks, long chunkFadeDuration, CallbackInfoReturnable<Boolean> cir) {
        if (entity == Minecraft.getInstance().player && BoomboxClient.shownTake() != null) {
            cir.setReturnValue(true);
        }
    }
}
