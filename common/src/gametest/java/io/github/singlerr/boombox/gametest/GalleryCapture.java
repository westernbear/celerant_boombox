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
import io.github.singlerr.boombox.cinematic.PoseKeyframe;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.CelerantBridge;
import io.github.singlerr.boombox.client.CinematicController;
import io.github.singlerr.boombox.client.editor.BoomboxEditorScreen;
import io.github.singlerr.boombox.client.editor.BoomboxEditorScreen.Track;
import net.minecraft.client.CameraType;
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
        int[] baseYHolder = new int[1];
        driver.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.resizeGui();
            System.out.println("[Boombox Gallery] framebuffer=" + client.getWindow().getWidth() + "x"
                    + client.getWindow().getHeight() + " gui=" + client.getWindow().getGuiScaledWidth() + "x"
                    + client.getWindow().getGuiScaledHeight());
            buildScene(client);
            baseYHolder[0] = client.player.blockPosition().getY();
            centerPlayer(client);
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        driver.waitTicks(3);
        boolean avatarLoaded = loadAvatar(driver, baseYHolder[0]);
        System.out.println("[Boombox Gallery] avatarLoaded=" + avatarLoaded);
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

        // 6/7) Live playback of the same project with the real VRM avatar loaded and posed.
        driver.runOnClient(client -> {
            if (client.gui.screen() != null) {
                client.gui.setScreen(null);
            }
            CinematicController controller = BoomboxClient.controller();
            controller.startPlayback();
        });
        driver.waitForClient("gallery preview near 3.0s", client -> {
            Double time = BoomboxClient.controller().activeTime();
            return time != null && time >= 3.0;
        }, 20000);
        captureScreenshot(driver, out, "06-avatar-preview-wave.png");
        driver.waitForClient("gallery preview near 8.2s", client -> {
            Double time = BoomboxClient.controller().activeTime();
            return time != null && time >= 8.2;
        }, 20000);
        captureScreenshot(driver, out, "07-avatar-preview-wide.png");
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            if (controller.isPlaying() || controller.isEditorPreviewActive()) {
                controller.stopAnything(client);
            }
            if (client.gui.screen() != null) {
                client.gui.setScreen(null);
            }
        });
        driver.waitTicks(1);
        System.out.println("[Boombox Gallery] screenshots captured");
    }


    private static Path resolveAvatar() {
        String configured = System.getProperty("celerant_boombox.galleryAvatar");
        if (configured != null && !configured.isBlank()) {
            Path path = Path.of(configured).toAbsolutePath().normalize();
            return Files.isRegularFile(path) ? path : null;
        }
        String env = System.getenv("BOOMBOX_GALLERY_AVATAR");
        if (env != null && !env.isBlank()) {
            Path path = Path.of(env).toAbsolutePath().normalize();
            if (Files.isRegularFile(path)) {
                return path;
            }
        }
        for (String candidate : List.of("assets/mv/shino.vrm", "../assets/mv/shino.vrm", "../../assets/mv/shino.vrm")) {
            Path path = Path.of(candidate).toAbsolutePath().normalize();
            if (Files.isRegularFile(path)) {
                return path;
            }
        }
        return null;
    }

    private static void centerPlayer(Minecraft client) {
        if (client.player == null) {
            return;
        }
        int baseY = client.player.blockPosition().getY();
        client.player.setPos(7.0, baseY, 9.0);
        client.player.setYRot(180.0F);
        client.player.setXRot(0.0F);
        client.player.yBodyRot = 180.0F;
        client.player.yBodyRotO = 180.0F;
        client.player.yHeadRot = 180.0F;
        client.player.yHeadRotO = 180.0F;
        client.player.setDeltaMovement(0.0, 0.0, 0.0);
        client.player.setOldPosAndRot();
    }

    private static boolean loadAvatar(GameTestDriver driver, int baseY) throws Exception {
        Path source = resolveAvatar();
        if (source == null || !driver.isCelerantInstalled()) {
            return false;
        }
        Path modelDir = driver.gameDirectory().resolve("celerant").resolve("models");
        Files.createDirectories(modelDir);
        Files.copy(source, modelDir.resolve("shino.vrm"), StandardCopyOption.REPLACE_EXISTING);
        driver.runOnClient(client -> {
            boolean started = CelerantBridge.loadAvatar("shino.vrm", 7.0, baseY, 9.0);
            if (!started) {
                throw new IllegalStateException("Celerant could not start loading shino.vrm");
            }
        });
        driver.waitForClient("gallery shino.vrm loaded", client -> CelerantBridge.readAvatar()
                .map(info -> info.path() != null && info.path().endsWith("shino.vrm")).orElse(false), 30000);
        driver.runOnClient(client -> {
            if (!CelerantBridge.readAvatar().map(CelerantBridge.AvatarInfo::enabled).orElse(false)) {
                CelerantBridge.setAvatarEnabled(true);
            }
        });
        driver.waitForClient("gallery shino.vrm enabled", client -> CelerantBridge.readAvatar()
                .map(CelerantBridge.AvatarInfo::enabled).orElse(false), 15000);
        driver.waitTicks(20);
        return true;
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

    private static String pick(List<String> available, String... candidates) {
        for (String candidate : candidates) {
            for (String name : available) {
                if (name != null && name.equalsIgnoreCase(candidate)) {
                    return candidate;
                }
            }
        }
        return candidates[candidates.length - 1];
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
        // Cameras frame the loaded Shino avatar standing on the cherry plaza (7, ground, 9).
        project.addCameraKey(lookAt(0.0, 6.0, ground + 1.50, 5.2,
                7.0, ground + 0.55, 9.0, 52.0F, Easing.EASE_IN_OUT, 0.0F));
        project.addCameraKey(lookAt(2.2, 6.6, ground + 1.45, 5.5,
                7.0, ground + 0.60, 9.0, 48.0F, Easing.EASE_IN_OUT, 2.0F));
        project.addCameraKey(lookAt(4.5, 7.4, ground + 1.75, 5.4,
                7.0, ground + 0.55, 9.0, 52.0F, Easing.EASE_IN_OUT, 0.0F));
        project.addCameraKey(lookAt(6.5, 8.2, ground + 1.25, 5.0,
                7.0, ground + 0.50, 9.0, 48.0F, Easing.EASE_OUT, -3.0F));
        project.addCameraKey(lookAt(8.5, 9.6, ground + 2.50, 4.8,
                6.8, ground + 0.55, 9.0, 62.0F, Easing.EASE_IN_OUT, 4.0F));
        List<String> exprNames = CelerantBridge.expressionNames();
        String joy = pick(exprNames, "joy", "happy");
        String fun = pick(exprNames, "fun", "relaxed");
        String blink = pick(exprNames, "blink", "blink_l");
        project.addExpressionKey(new ExpressionKeyframe(0.0, joy, 0.85F));
        project.addExpressionKey(new ExpressionKeyframe(2.5, blink, 1.0F, 0.25, 0.04, 0.06));
        project.addExpressionKey(new ExpressionKeyframe(4.5, fun, 0.8F, 2.0, 0.2, 0.2));
        project.addExpressionKey(new ExpressionKeyframe(6.5, joy, 0.95F, 3.5, 0.2, 0.3));
        project.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(0.0, 3.8, 2.0, 2.0F));
        project.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(3.0, 3.7, 1.0, 5.0F,
                Easing.EASE_IN_OUT));
        project.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(6.5, 3.8, 1.2, 4.0F));
        project.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(8.5, 4.6, 2.5, 2.0F));
        project.addPoseKey(PoseKeyframe.ofPreset(2.0, "wave", 1.0F, 4.0, 0.3, 0.4));
        project.addPoseKey(PoseKeyframe.ofPreset(6.0, "dance", 1.0F, 3.5, 0.3, 0.4));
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
