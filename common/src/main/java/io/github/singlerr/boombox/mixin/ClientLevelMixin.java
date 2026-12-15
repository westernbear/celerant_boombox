package io.github.singlerr.boombox.mixin;

import java.util.function.BooleanSupplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.WorldReplay;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Optional deterministic export: freezes client-side world/entity/particle ticking while the
 * controller exports a project with {@code render freeze on}. The render timeline keeps advancing
 * because capture happens in the frame loop.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void boombox$freezeDuringExport(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (BoomboxClient.shouldFreezeWorld()) {
            ci.cancel();
        }
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"))
    private void boombox$recordWorldBlockChange(BlockPos pos, BlockState state, int flags, int recursion,
            CallbackInfoReturnable<Boolean> cir) {
        if (WorldReplay.isRecording() && !WorldReplay.isApplying()) {
            ClientLevel level = (ClientLevel) (Object) this;
            WorldReplay.onBlockChange(level, pos, level.getBlockState(pos), state);
        }
    }
}
