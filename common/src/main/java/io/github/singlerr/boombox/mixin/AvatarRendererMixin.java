package io.github.singlerr.boombox.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.singlerr.boombox.cinematic.Take;
import io.github.singlerr.boombox.client.BoomboxClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Avatar;

/** Draws the player where a recorded take stood. Only the picture moves; the player and the server do not. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void boombox$standInTake(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        Take.Frame take = BoomboxClient.shownTake();
        Minecraft client = Minecraft.getInstance();
        if (take == null || entity != client.player) {
            return;
        }
        state.x = take.x();
        state.y = take.y();
        state.z = take.z();
        state.distanceToCameraSq = client.gameRenderer.mainCamera().position().distanceToSqr(take.x(), take.y(), take.z());
        state.lightCoords = LightCoordsUtil.getLightCoords(entity.level(),
                BlockPos.containing(take.x(), take.y() + state.eyeHeight, take.z()));
        state.isCrouching = false;
        // The one who watches may fly around as a spectator.
        state.isSpectator = false;
        state.isInvisible = false;
    }
}
