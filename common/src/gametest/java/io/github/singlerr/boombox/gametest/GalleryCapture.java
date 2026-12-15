package io.github.singlerr.boombox.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.ExpressionKeyframe;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.CinematicController;
import io.github.singlerr.boombox.client.editor.BoomboxEditorScreen;
import io.github.singlerr.boombox.client.editor.BoomboxEditorScreen.Track;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Optional README gallery capture. Only runs when the gallery output directory is provided via
 * {@code -Dcelerant_boombox.galleryDir=<dir>} or the {@code BOOMBOX_GALLERY_DIR} environment
 * variable, so normal client GameTests do not write any files.
 */
final class GalleryCapture {
    private GalleryCapture() {
    }

    static void captureIfRequested(GameTestDriver driver) throws Exception {
        String directory = System.getProperty("celerant_boombox.galleryDir");
        if (directory == null || directory.isBlank()) {
            directory = System.getenv("BOOMBOX_GALLERY_DIR");
        }
        if (directory == null || directory.isBlank()) {
            return;
        }
        capture(driver, Path.of(directory).toAbsolutePath().normalize());
    }

    private static void capture(GameTestDriver driver, Path out) throws Exception {
        Files.createDirectories(out);
        System.out.println("[Boombox Gallery] capturing screenshots into " + out);

        driver.runOnClient(client -> {
            if (client.gui.screen() != null) {
                client.gui.setScreen(null);
            }
            CinematicController controller = BoomboxClient.controller();
            if (controller.isRecording() || controller.isPlaying()) {
                controller.stopAnything(client);
            }
            client.getWindow().setWindowed(1280, 720);
        });
        driver.waitTicks(4);
        driver.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.resizeGui();
            System.out.println("[Boombox Gallery] framebuffer=" + client.getWindow().getWidth() + "x"
                    + client.getWindow().getHeight() + " gui=" + client.getWindow().getGuiScaledWidth() + "x"
                    + client.getWindow().getGuiScaledHeight());
            buildScene(client);
        });
        driver.waitTicks(2);
        driver.runOnClient(client -> {
            try {
                setupDemoProjects(client);
            } catch (IOException exception) {
                throw new RuntimeException(exception);
            }
        });
        driver.waitTicks(1);

        // 1) Timeline with a camera key selected and the camera inspector populated.
        reopenEditor(driver);
        driver.runOnClient(client -> {
            BoomboxEditorScreen editor = editor(client);
            editor.seek(3.0);
            editor.select(Track.CAMERA, 2);
            editor.zoom(2.0);
        });
        driver.waitTicks(2);
        captureScreenshot(driver, out, "01-timeline-camera.png");

        // 2) Expression key selected, showing the expression inspector.
        driver.runOnClient(client -> {
            BoomboxEditorScreen editor = editor(client);
            editor.seek(5.4);
            editor.select(Track.EXPRESSION, 2);
        });
        driver.waitTicks(2);
        captureScreenshot(driver, out, "02-expression-inspector.png");

        // 3) Project browser overlay.
        driver.runOnClient(client -> {
            BoomboxEditorScreen editor = editor(client);
            int width = client.getWindow().getGuiScaledWidth();
            int openButtonCenterX = width - 123;
            editor.mouseClicked(new MouseButtonEvent(openButtonCenterX, 13,
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
        });
        driver.waitTicks(2);
        captureScreenshot(driver, out, "03-project-browser.png");

        // 4) Zoomed timeline while the editor preview is playing.
        reopenEditor(driver);
        driver.runOnClient(client -> {
            BoomboxEditorScreen editor = editor(client);
            editor.seek(2.0);
            editor.select(Track.CAMERA, 1);
            editor.zoom(0.6);
            editor.togglePlayback();
        });
        driver.waitTicks(4);
        captureScreenshot(driver, out, "04-playback-zoomed.png");

        // 5) Wide view near the end of the shot with the last camera key selected.
        reopenEditor(driver);
        driver.runOnClient(client -> {
            BoomboxEditorScreen editor = editor(client);
            editor.seek(8.2);
            editor.select(Track.CAMERA, 4);
            editor.zoom(2.0);
        });
        driver.waitTicks(2);
        captureScreenshot(driver, out, "05-wide-end-key.png");

        driver.runOnClient(client -> {
            if (client.gui.screen() != null) {
                client.gui.setScreen(null);
            }
        });
        driver.waitTicks(1);
        System.out.println("[Boombox Gallery] screenshots captured");
    }

    private static void reopenEditor(GameTestDriver driver) throws Exception {
        driver.runOnClient(client -> {
            if (client.gui.screen() != null) {
                client.gui.setScreen(null);
            }
            BoomboxClient.openEditor();
        });
        driver.waitTicks(1);
    }

    private static BoomboxEditorScreen editor(Minecraft client) {
        if (!(client.gui.screen() instanceof BoomboxEditorScreen editor)) {
            throw new AssertionError("Expected BoomboxEditorScreen, got " + client.gui.screen());
        }
        return editor;
    }

    private static void captureScreenshot(GameTestDriver driver, Path out, String fileName) throws Exception {
        Path target = out.resolve(fileName);
        Path temp = out.resolve(fileName + ".tmp");
        Files.deleteIfExists(target);
        Files.deleteIfExists(temp);
        driver.runOnClient(client -> Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
            try {
                image.writeToFile(temp);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException exception) {
                exception.printStackTrace();
            } finally {
                image.close();
            }
        }));
        driver.waitForClient("gallery screenshot " + fileName, client -> {
            try {
                return Files.isRegularFile(target) && Files.size(target) > 1024L;
            } catch (IOException exception) {
                return false;
            }
        }, 10000);
        driver.waitTicks(1);
    }

    // ---- demo project ----

    private static CameraKeyframe lookAt(double time, double px, double py, double pz,
            double tx, double ty, double tz, float fov, Easing easing, float roll) {
        double dx = tx - px;
        double dy = ty - py;
        double dz = tz - pz;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        return new CameraKeyframe(time, px, py, pz, yaw, pitch, roll, fov, easing);
    }

    private static void setupDemoProjects(Minecraft client) throws IOException {
        Path gameDir = client.gameDirectory.toPath();
        int baseY = client.player == null ? -60 : client.player.blockPosition().getY();
        double ground = baseY;

        CinematicController controller = BoomboxClient.controller();
        controller.newProject("gallery_demo");
        CinematicProject project = controller.project();
        project.setFps(60.0);
        project.addCameraKey(lookAt(0.0, 2.5, ground + 2.3, -1.5,
                7.0, ground + 3.0, 12.0, 65.0F, Easing.EASE_IN_OUT, 0.0F));
        project.addCameraKey(lookAt(2.2, 4.0, ground + 2.8, 1.5,
                7.0, ground + 3.2, 12.0, 60.0F, Easing.EASE_IN_OUT, 2.0F));
        project.addCameraKey(lookAt(4.5, 7.0, ground + 3.4, 3.5,
                7.0, ground + 3.2, 12.0, 72.0F, Easing.EASE_IN_OUT, 0.0F));
        project.addCameraKey(lookAt(6.5, 10.0, ground + 2.6, 1.8,
                7.0, ground + 3.0, 12.0, 68.0F, Easing.EASE_OUT, -3.0F));
        project.addCameraKey(lookAt(8.5, 12.5, ground + 5.2, -1.0,
                7.0, ground + 3.5, 12.0, 80.0F, Easing.EASE_IN_OUT, 4.0F));
        project.addExpressionKey(new ExpressionKeyframe(0.0, "happy", 0.7F));
        project.addExpressionKey(new ExpressionKeyframe(2.5, "blink", 1.0F));
        project.addExpressionKey(new ExpressionKeyframe(4.5, "relaxed", 0.4F));
        project.addExpressionKey(new ExpressionKeyframe(6.5, "", 0.0F));
        project.addExpressionKey(new ExpressionKeyframe(8.0, "happy", 1.0F));
        project.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(0.0, 14.0, 3.0, 0.0F));
        project.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(3.0, 9.0, 1.2, 6.0F,
                Easing.EASE_IN_OUT));
        project.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(6.5, 10.0, 1.5, 5.0F));
        project.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(8.5, 16.0, 3.0, 0.0F));
        project.addPoseKey(io.github.singlerr.boombox.cinematic.PoseKeyframe.ofPreset(3.0, "wave", 1.0F, 3.5,
                0.4, 0.5));
        project.setCameraGaze(0.6F);
        ProjectStore.save(gameDir, project);

        List<String> names = List.of("opening_shot", "rooftop_dance", "sunset_walk", "vrm_closeup", "night_drive");
        for (int i = 0; i < names.size(); i++) {
            CinematicProject other = new CinematicProject(names.get(i));
            other.setFps(i % 2 == 0 ? 60.0 : 30.0);
            other.addCameraKey(lookAt(0.0, 2.5, ground + 2.2, 0.0, 7.0, ground + 3.0, 12.0, 70.0F,
                    Easing.EASE_IN_OUT, 0.0F));
            other.addCameraKey(lookAt(3.0 + i, 3.0 + i, ground + 3.0, 2.0, 7.0, ground + 3.0, 12.0, 80.0F,
                    Easing.EASE_OUT, 0.0F));
            other.addExpressionKey(new ExpressionKeyframe(0.5, "happy", 0.8F));
            ProjectStore.save(gameDir, other);
        }
    }

    // ---- demo scene (client-side blocks, visible while the paused editor is open) ----

    private static void buildScene(Minecraft client) {
        Level level = client.level;
        if (level == null || client.player == null) {
            return;
        }
        int baseY = client.player.blockPosition().getY();

        // Everything is built inside the spawn chunk (0..15 x 0..15) so client-side block edits
        // stay in sync while the editor pauses the integrated server.
        // Quartz walkway leading to the plaza.
        for (int z = 0; z <= 6; z++) {
            for (int x = 5; x <= 9; x++) {
                boolean trim = x == 5 || x == 9 || z % 3 == 0;
                place(level, x, baseY - 1, z,
                        trim ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.SMOOTH_QUARTZ);
            }
        }

        // Cherry plaza.
        for (int x = 3; x <= 11; x++) {
            for (int z = 6; z <= 13; z++) {
                boolean border = x == 3 || x == 11 || z == 6 || z == 13;
                place(level, x, baseY - 1, z, border ? Blocks.STONE : Blocks.CHERRY_PLANKS);
            }
        }

        // Cherry/gold arch at the back of the plaza.
        for (int y = 0; y <= 5; y++) {
            place(level, 4, baseY + y, 12, y == 3 ? Blocks.SEA_LANTERN : Blocks.CHERRY_LOG);
            place(level, 10, baseY + y, 12, y == 3 ? Blocks.SEA_LANTERN : Blocks.CHERRY_LOG);
        }
        for (int x = 3; x <= 11; x++) {
            Block beam = x >= 6 && x <= 8 ? Blocks.GOLD_BLOCK : Blocks.CHERRY_PLANKS;
            place(level, x, baseY + 6, 12, beam);
        }
        place(level, 3, baseY + 7, 12, Blocks.SEA_LANTERN);
        place(level, 11, baseY + 7, 12, Blocks.SEA_LANTERN);

        // Lantern pillars around the plaza.
        int[][] pillars = {
                {2, 8, 4}, {12, 9, 4}, {2, 13, 5}, {12, 13, 5},
                {4, 5, 3}, {10, 5, 3}
        };
        Block[] pillarBlocks = {
                Blocks.SANDSTONE, Blocks.OAK_PLANKS, Blocks.QUARTZ_BLOCK,
                Blocks.STONE, Blocks.CHERRY_PLANKS, Blocks.SANDSTONE
        };
        for (int i = 0; i < pillars.length; i++) {
            int x = pillars[i][0];
            int z = pillars[i][1];
            int height = pillars[i][2];
            for (int y = 0; y < height - 1; y++) {
                place(level, x, baseY + y, z, pillarBlocks[i]);
            }
            place(level, x, baseY + height - 1, z, Blocks.SEA_LANTERN);
        }

        // Path lanterns on stone plinths.
        for (int z : new int[]{1, 4}) {
            for (int x : new int[]{4, 10}) {
                place(level, x, baseY - 1, z, Blocks.STONE);
                place(level, x, baseY, z, Blocks.LANTERN);
            }
        }

        // Cherry trees framing the plaza.
        buildTree(level, 2, baseY, 3);
        buildTree(level, 13, baseY, 10);
    }

    private static void buildTree(Level level, int x, int baseY, int z) {
        for (int y = 0; y <= 4; y++) {
            place(level, x, baseY + y, z, Blocks.CHERRY_LOG);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    place(level, x + dx, baseY + 4, z + dz, Blocks.CHERRY_LEAVES);
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) + Math.abs(dz) <= 3) {
                    place(level, x + dx, baseY + 5, z + dz, Blocks.CHERRY_LEAVES);
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                place(level, x + dx, baseY + 6, z + dz, Blocks.CHERRY_LEAVES);
            }
        }
        place(level, x, baseY + 7, z, Blocks.CHERRY_LEAVES);
    }

    private static void place(Level level, int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), 3, 0);
    }
}
