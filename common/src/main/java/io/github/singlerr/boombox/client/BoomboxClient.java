package io.github.singlerr.boombox.client;

import java.util.function.Supplier;

import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.Take;
import io.github.singlerr.boombox.client.editor.BoomboxEditorScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Entry points shared by the Fabric and NeoForge client glue and the client mixins. */
public final class BoomboxClient {
    private static final CinematicController CONTROLLER = new CinematicController();
    private static boolean initialized;
    private static KeyMapping editorKey;
    private static KeyMapping takeKey;
    private static KeyMapping takeCameraKey;

    private BoomboxClient() {
    }

    public static void init(boolean celerantPresent, boolean vivecraftPresent) {
        if (initialized) {
            return;
        }
        initialized = true;
        CelerantBridge.setPresent(celerantPresent);
        VivecraftBridge.setPresent(vivecraftPresent);
    }

    public static CinematicController controller() {
        return CONTROLLER;
    }

    /** The key mappings that the loader glue registers. In VR, Vivecraft's radial menu can press them as well. */
    public static KeyMapping[] createKeys() {
        editorKey = new KeyMapping("key.celerant_boombox.editor", InputConstants.Type.KEYBOARD, InputConstants.KEY_F6,
                KeyMapping.Category.MISC);
        takeKey = new KeyMapping("key.celerant_boombox.take", InputConstants.Type.KEYBOARD,
                InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);
        takeCameraKey = new KeyMapping("key.celerant_boombox.take_camera", InputConstants.Type.KEYBOARD,
                InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);
        return new KeyMapping[]{editorKey, takeKey, takeCameraKey};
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
        onPress(client, editorKey, () -> {
            openEditor();
            return null;
        });
        onPress(client, takeKey, () -> CONTROLLER.isRecordingTake() ? CONTROLLER.stopTake()
                : CONTROLLER.recordTake("take", 0.0, CinematicController.COUNT_IN));
        onPress(client, takeCameraKey, () -> CONTROLLER.isRecordingTake() ? CONTROLLER.stopTake()
                : CONTROLLER.recordCamera(0.0, CinematicController.COUNT_IN, CinematicController.SMOOTHING));
        WorldReplay.tickRecording(client);
        CONTROLLER.tick(client);
    }

    private static void onPress(Minecraft client, KeyMapping key, Supplier<String> action) {
        while (key != null && key.consumeClick()) {
            if (client.gui.screen() != null || client.player == null || client.level == null) {
                continue;
            }
            String message;
            try {
                message = action.get();
            } catch (RuntimeException exception) {
                message = exception.getMessage() == null ? exception.toString() : exception.getMessage();
            }
            if (message != null) {
                client.player.sendSystemMessage(Component.literal("[Boombox] " + message));
            }
        }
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

    /** The recorded body that the avatar shows now, or null. */
    public static Take.Frame shownTake() {
        return CONTROLLER.shownTake();
    }

    public static void afterFrame(Minecraft client) {
        CONTROLLER.afterFrame(client);
    }
}
