package io.github.singlerr.boombox.client;

import io.github.singlerr.boombox.cinematic.CameraSample;
import net.minecraft.client.Minecraft;

/** Entry points shared by the Fabric and NeoForge client glue and the client mixins. */
public final class BoomboxClient {
    private static final CinematicController CONTROLLER = new CinematicController();
    private static boolean initialized;

    private BoomboxClient() {
    }

    public static void init(boolean celerantPresent) {
        if (initialized) {
            return;
        }
        initialized = true;
        CelerantBridge.setPresent(celerantPresent);
    }

    public static CinematicController controller() {
        return CONTROLLER;
    }

    public static void tick() {
        CONTROLLER.tick(Minecraft.getInstance());
    }

    public static CameraSample cameraSample() {
        return CONTROLLER.cameraSample();
    }

    public static CameraSample cameraSampleAndSync() {
        return CONTROLLER.cameraSampleAndSync();
    }

    public static void afterFrame(Minecraft client) {
        CONTROLLER.afterFrame(client);
    }
}
