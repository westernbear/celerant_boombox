package io.github.singlerr.boombox.cinematic;

import net.minecraft.world.phys.Vec3;

/** Camera transform sampled from a cinematic project at one point in time. */
public record CameraSample(
        double x, double y, double z,
        float yaw, float pitch, float roll, float fov) {

    public Vec3 position() {
        return new Vec3(x, y, z);
    }
}
