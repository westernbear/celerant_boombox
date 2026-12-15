package io.github.singlerr.boombox.client;

import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.client.editor.BoomboxEditorScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Entry points shared by the Fabric and NeoForge client glue and the client mixins. */
public final class BoomboxClient {
    private static final CinematicController CONTROLLER = new CinematicController();
    private static boolean initialized;
    private static KeyMapping editorKey;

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

    /** Loader glue registers its own {@link KeyMapping} and hands it to the shared client tick. */
    public static void setEditorKey(KeyMapping mapping) {
        editorKey = mapping;
    }

    /** Opens the timeline editor. Fails when the editor would conflict with recording or playback. */
    public static String openEditor() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            throw new IllegalStateException("Join a world first");
        }
        if (CONTROLLER.isRecording()) {
            throw new IllegalStateException("Stop recording first: /boombox record stop");
        }
        if (CONTROLLER.isPlaying() || CONTROLLER.isExporting()) {
            throw new IllegalStateException("Stop playback or export first: /boombox stop");
        }
        client.setScreenAndShow(new BoomboxEditorScreen());
        return "Opened editor for '" + CONTROLLER.project().name() + "'";
    }

    public static void tick() {
        Minecraft client = Minecraft.getInstance();
        if (editorKey != null) {
            while (editorKey.consumeClick()) {
                if (client.gui.screen() == null && client.player != null && client.level != null) {
                    try {
                        openEditor();
                    } catch (RuntimeException exception) {
                        String message = exception.getMessage() == null ? exception.toString() : exception.getMessage();
                        client.player.sendSystemMessage(Component.literal("[Boombox] " + message));
                    }
                }
            }
        }
        WorldReplay.tickRecording(client);
        CONTROLLER.tick(client);
    }

    /** True while an export with {@code render freeze on} is capturing frames. */
    public static boolean shouldFreezeWorld() {
        return CONTROLLER.isExporting() && CONTROLLER.project().renderSettings().freezeWorld();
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
