package io.github.singlerr.boombox.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import io.github.singlerr.boombox.client.BoomboxClient;
import net.minecraft.client.DeltaTracker;

/** Lets the world run at the speed of the film during an export and through speed keys. */
@Mixin(DeltaTracker.Timer.class)
public abstract class DeltaTrackerTimerMixin {
    @Shadow
    private long lastMs;
    @Unique
    private boolean boombox$film;

    @ModifyVariable(method = "advanceGameTime", at = @At("HEAD"), argsOnly = true)
    private long boombox$filmTime(long now) {
        long step = BoomboxClient.controller().gameClockStep(now);
        if (step >= 0L) {
            boombox$film = true;
            return lastMs + step;
        }
        if (boombox$film) {
            boombox$film = false;
            lastMs = now;
        }
        return now;
    }
}
