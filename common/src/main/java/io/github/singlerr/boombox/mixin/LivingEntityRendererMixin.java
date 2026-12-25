package io.github.singlerr.boombox.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.mojang.blaze3d.vertex.PoseStack;

import io.github.singlerr.boombox.cinematic.Take;
import io.github.singlerr.boombox.client.BoomboxClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** Turns the player like the take. Vivecraft writes the live body yaw just before this, so the render state is too early. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @ModifyVariable(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float boombox$turnLikeTake(float bodyRot, LivingEntityRenderState state, PoseStack poseStack,
            float originalBodyRot, float entityScale) {
        Take.Frame take = BoomboxClient.shownTake();
        Minecraft client = Minecraft.getInstance();
        return take != null && client.player != null && state instanceof AvatarRenderState avatar
                && avatar.id == client.player.getId() ? take.yaw() : bodyRot;
    }
}
