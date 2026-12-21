package io.github.singlerr.boombox.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.singlerr.boombox.cinematic.AudioTrack;
import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.CameraTrack;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.ExpressionKeyframe;
import io.github.singlerr.boombox.cinematic.FocusKeyframe;
import io.github.singlerr.boombox.cinematic.PoseKeyframe;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import io.github.singlerr.boombox.cinematic.RenderSettings;
import io.github.singlerr.boombox.cinematic.ShakeSettings;
import io.github.singlerr.boombox.cinematic.Shot;
import io.github.singlerr.boombox.cinematic.SubtitleCue;
import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.CelerantBridge;
import io.github.singlerr.boombox.client.CinematicController;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Optional reproducible production of the "Neon Blossom" dance music video. Only runs when
 * {@code -Dcelerant_boombox.mvDir=<dir>} (or {@code BOOMBOX_MV_DIR}) is provided.
 */
final class MusicVideoCapture {
    private static final String PROJECT_NAME = "neon_blossom_mv";
    private static final double BPM = 128.0;
    private static final double BEAT = 60.0 / BPM;
    private static final double BAR = BEAT * 4.0;
    private static final int BARS = 12;
    private static final double DURATION = BAR * BARS;

    private MusicVideoCapture() {
    }

    static void captureIfRequested(GameTestDriver driver) throws Exception {
        String directory = System.getProperty("celerant_boombox.mvDir");
        if (directory == null || directory.isBlank()) {
            directory = System.getenv("BOOMBOX_MV_DIR");
        }
        if (directory == null || directory.isBlank()) {
            return;
        }
        Path out = Path.of(directory).toAbsolutePath().normalize();
        String project = System.getProperty("celerant_boombox.mvProject", "neon_blossom");
        if ("magic".equalsIgnoreCase(project)) {
            MagicMvCapture.capture(driver, out);
            return;
        }
        capture(driver, out);
    }

    private static void capture(GameTestDriver driver, Path out) throws Exception {
        Files.createDirectories(out);
        String assetDirProperty = System.getProperty("celerant_boombox.mvAssetDir", "assets/mv");
        Path assetDir = Path.of(assetDirProperty).toAbsolutePath().normalize();
        Path shinoSource = assetDir.resolve("shino.vrm");
        Path audioSource = assetDir.resolve("neon_blossom.wav");
        if (!Files.isRegularFile(shinoSource) || !Files.isRegularFile(audioSource)) {
            throw new IllegalStateException("MV assets missing under " + assetDir
                    + " (need shino.vrm and neon_blossom.wav)");
        }
        Path gameDir = driver.gameDirectory();
        Path modelDir = gameDir.resolve("celerant").resolve("models");
        Files.createDirectories(modelDir);
        Files.copy(shinoSource, modelDir.resolve("shino.vrm"), StandardCopyOption.REPLACE_EXISTING);
        Path audioDir = gameDir.resolve("boombox").resolve("audio");
        Files.createDirectories(audioDir);
        Files.copy(audioSource, audioDir.resolve("neon_blossom.wav"), StandardCopyOption.REPLACE_EXISTING);

        System.out.println("[Boombox MV] preparing Neon Blossom dance MV in " + gameDir);
        int width = Integer.getInteger("celerant_boombox.mvWidth", 720);
        int height = Integer.getInteger("celerant_boombox.mvHeight", 1280);
        int outWidth = Integer.getInteger("celerant_boombox.mvOutWidth", 1080);
        int outHeight = Integer.getInteger("celerant_boombox.mvOutHeight", 1920);
        double fps = Double.parseDouble(System.getProperty("celerant_boombox.mvFps", "30"));

        driver.runOnClient(client -> {
            if (client.gui.screen() != null) {
                client.gui.setScreen(null);
            }
            CinematicController controller = BoomboxClient.controller();
            if (controller.isRecording() || controller.isPlaying() || controller.isExporting()) {
                controller.stopAnything(client);
            }
            client.getWindow().setWindowed(width, height);
        });
        driver.waitTicks(4);

        driver.runOnClient(client -> {
            if (client.gui.screen() != null) {
                client.gui.setScreen(null);
            }
            buildStage(client);
            centerPlayer(client);
            client.level.setTimeFromServer(15_000L);
        });
        driver.waitTicks(3);

        driver.runOnClient(client -> {
            boolean started = CelerantBridge.loadAvatar("shino.vrm", client.player.getX(),
                    client.player.getY(), client.player.getZ());
            if (!started) {
                throw new IllegalStateException("Celerant could not start loading shino.vrm");
            }
        });
        driver.waitForClient("shino.vrm loaded in Celerant", client -> CelerantBridge.readAvatar()
                .map(info -> info.path() != null && info.path().endsWith("shino.vrm")).orElse(false), 30000);
        driver.runOnClient(client -> {
            if (!CelerantBridge.readAvatar().map(CelerantBridge.AvatarInfo::enabled).orElse(false)) {
                CelerantBridge.setAvatarEnabled(true);
            }
        });
        driver.waitForClient("shino.vrm avatar enabled", client -> CelerantBridge.readAvatar()
                .map(CelerantBridge.AvatarInfo::enabled).orElse(false), 15000);
        // Give automatic toon-sidecar derivation / texture upload a moment to settle.
        driver.waitTicks(30);
        driver.runOnClient(client -> {
            List<String> expressions = CelerantBridge.expressionNames();
            System.out.println("[Boombox MV] Celerant expressions: " + expressions);
            CinematicProject project = buildProject(client, expressions, outWidth, outHeight);
            try {
                ProjectStore.save(gameDir, project);
            } catch (IOException exception) {
                throw new RuntimeException("Could not save MV project", exception);
            }
            CinematicController controller = BoomboxClient.controller();
            controller.replaceProject(project);
            project.setAvatarMetadata(CelerantBridge.readAvatar()
                    .map(CelerantBridge.AvatarInfo::path).orElse(null),
                    CelerantBridge.readAvatar().map(CelerantBridge.AvatarInfo::scale).orElse(1.0F));
            centerPlayer(client);
            client.level.setTimeFromServer(15_000L);
            String started = controller.startExport(fps);
            System.out.println("[Boombox MV] " + started);
        });

        // Use the loader's wait primitive so the client keeps ticking/rendering while frames are captured.
        driver.waitForClient("Neon Blossom frames captured", client -> {
            CinematicController controller = BoomboxClient.controller();
            return !controller.isExporting() && !controller.isPlaying();
        }, 1_800_000L);
        System.out.println("[Boombox MV] frame capture finished; waiting for ffmpeg encode");

        Path exportsRoot = gameDir.resolve("boombox").resolve("exports");
        Path exportDir = null;
        if (Files.isDirectory(exportsRoot)) {
            try (var stream = Files.list(exportsRoot)) {
                exportDir = stream.filter(path -> path.getFileName().toString().startsWith(PROJECT_NAME + "-"))
                        .max(java.util.Comparator.comparing(path -> path.getFileName().toString()))
                        .orElse(null);
            }
        }
        if (exportDir == null) {
            throw new AssertionError("Music video export folder was never created");
        }
        Path mp4 = exportDir.resolve("cinematic.mp4");
        // Keep driving the Fabric client while ffmpeg encodes: the GameTest harness parks the
        // render/server threads whenever the test thread stops calling waitFor/waitTicks.
        long[] stable = {0L, -1L};
        driver.waitForClient("Neon Blossom cinematic.mp4 encoded", client -> {
            try {
                if (!Files.isRegularFile(mp4)) {
                    return false;
                }
                long size = Files.size(mp4);
                if (size <= 100_000L) {
                    return false;
                }
                long now = System.currentTimeMillis();
                if (size != stable[1]) {
                    stable[1] = size;
                    stable[0] = now;
                    return false;
                }
                return now - stable[0] > 1500L;
            } catch (IOException exception) {
                return false;
            }
        }, 600_000L);
        if (!Files.isRegularFile(mp4) || Files.size(mp4) <= 100_000L) {
            throw new AssertionError("Music video export did not produce " + mp4);
        }
        Path target = out.resolve("neon_blossom_mv.mp4");
        Files.copy(mp4, target, StandardCopyOption.REPLACE_EXISTING);
        Path captions = exportDir.resolve("captions.ass");
        if (Files.isRegularFile(captions)) {
            Files.copy(captions, out.resolve("neon_blossom_mv.ass"), StandardCopyOption.REPLACE_EXISTING);
        }
        // Keep a handful of rendered frames as stills for review/poster use.
        Path framesDir = exportDir.resolve("frames");
        if (Files.isDirectory(framesDir)) {
            int total = (int) (DURATION * fps);
            int[] picks = {0, total / 4, total / 2, (total * 3) / 4, Math.max(0, total - 2)};
            for (int index = 0; index < picks.length; index++) {
                Path frame = framesDir.resolve(String.format(Locale.ROOT, "frame_%06d.png", picks[index]));
                if (Files.isRegularFile(frame)) {
                    Files.copy(frame, out.resolve("still_" + (index + 1) + ".png"),
                            StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        System.out.println("[Boombox MV] finished: " + target + " (" + Files.size(target) + " bytes)");
    }

    // ---- stage ----

    private static void centerPlayer(Minecraft client) {
        if (client.player == null) {
            return;
        }
        int cx = client.player.blockPosition().getX();
        int cy = client.player.blockPosition().getY();
        int cz = client.player.blockPosition().getZ();
        client.player.setPos(cx + 0.5, cy, cz + 0.5);
        client.player.setYRot(180.0F);
        client.player.setXRot(0.0F);
        client.player.yBodyRot = 180.0F;
        client.player.yBodyRotO = 180.0F;
        client.player.yHeadRot = 180.0F;
        client.player.yHeadRotO = 180.0F;
        client.player.setDeltaMovement(0.0, 0.0, 0.0);
        client.player.setOldPosAndRot();
    }

    private static void buildStage(Minecraft client) {
        Level level = client.level;
        if (level == null || client.player == null) {
            return;
        }
        int cx = client.player.blockPosition().getX();
        int cy = client.player.blockPosition().getY();
        int cz = client.player.blockPosition().getZ();

        // Clear the filming volume so cameras never clip terrain/trees.
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                for (int y = 0; y <= 11; y++) {
                    place(level, cx + x, cy + y, cz + z, Blocks.AIR);
                }
            }
        }
        // Ground apron + neon dance floor.
        for (int x = -11; x <= 11; x++) {
            for (int z = -11; z <= 11; z++) {
                int ax = Math.abs(x);
                int az = Math.abs(z);
                Block floor;
                if (ax == 11 || az == 11) {
                    floor = Blocks.CHISELED_QUARTZ_BLOCK;
                } else if (ax == 10 || az == 10) {
                    floor = ((ax + az) % 2 == 0) ? Blocks.SEA_LANTERN : Blocks.POLISHED_BLACKSTONE;
                } else if ((ax == 5 || az == 5) && ax <= 8 && az <= 8) {
                    floor = ((x + z) & 1) == 0 ? Blocks.GLAZED_TERRACOTTA.magenta() : Blocks.SEA_LANTERN;
                } else if ((ax == 8 || az == 8) && ax <= 9 && az <= 9) {
                    floor = Blocks.GLAZED_TERRACOTTA.pink();
                } else if (ax <= 2 && az <= 2) {
                    floor = ((x + z) & 1) == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.CONCRETE.magenta();
                } else {
                    floor = ((x + z) & 1) == 0 ? Blocks.POLISHED_BLACKSTONE : Blocks.CONCRETE.black();
                }
                place(level, cx + x, cy - 1, cz + z, floor);
            }
        }

        // Backdrop arch behind the performer (performer faces -Z).
        int backZ = cz + 6;
        for (int y = 0; y <= 8; y++) {
            Block pillar = y % 3 == 0 ? Blocks.STAINED_GLASS.magenta()
                    : (y % 3 == 1 ? Blocks.POLISHED_BLACKSTONE : Blocks.CHERRY_LOG);
            place(level, cx - 6, cy + y, backZ, pillar);
            place(level, cx + 6, cy + y, backZ, pillar);
        }
        for (int x = -7; x <= 7; x++) {
            Block beam = Math.abs(x) <= 2 ? Blocks.GOLD_BLOCK
                    : (Math.abs(x) == 5 ? Blocks.SEA_LANTERN : Blocks.CHERRY_PLANKS);
            place(level, cx + x, cy + 8, backZ, beam);
            place(level, cx + x, cy + 9, backZ, Math.abs(x) <= 3 ? Blocks.SEA_LANTERN : Blocks.STAINED_GLASS.pink());
        }
        // Neon halo ring behind the dancer.
        int haloZ = cz + 5;
        for (int x = -5; x <= 5; x++) {
            for (int y = 0; y <= 9; y++) {
                double dx = x;
                double dy = y - 4.5;
                double distance = Math.sqrt(dx * dx + dy * dy);
                if (distance >= 2.8 && distance <= 3.7) {
                    Block ring = Math.abs(x) <= 1 && y >= 4 && y <= 5 ? Blocks.SEA_LANTERN
                            : ((x + y) % 3 == 0 ? Blocks.STAINED_GLASS.pink() : Blocks.STAINED_GLASS.magenta());
                    place(level, cx + x, cy + y, haloZ, ring);
                }
            }
        }
        // Side pillars with lanterns.
        for (int side : new int[]{-1, 1}) {
            int px = cx + side * 9;
            int pz = cz - 1;
            for (int y = 0; y <= 5; y++) {
                Block pillar = y == 2 ? Blocks.STAINED_GLASS.magenta() : Blocks.QUARTZ_PILLAR;
                place(level, px, cy + y, pz, pillar);
            }
            place(level, px, cy + 6, pz, Blocks.SEA_LANTERN);
        }
        // Floating light bars / chandeliers.
        for (int x = -8; x <= 8; x += 4) {
            for (int z : new int[]{-3, 1}) {
                place(level, cx + x, cy + 7, cz + z, Blocks.IRON_CHAIN);
                place(level, cx + x, cy + 6, cz + z, Blocks.LANTERN);
            }
        }
        // Cherry blossom trees in the four corners.
        buildTree(level, cx - 10, cy, cz + 3);
        buildTree(level, cx + 10, cy, cz + 3);
        buildTree(level, cx - 10, cy, cz - 4);
        buildTree(level, cx + 10, cy, cz - 4);
        // Extra pink petals/leaf clusters floating near the arch.
        for (int x = -8; x <= 8; x += 2) {
            if (Math.abs(x) >= 3) {
                place(level, cx + x, cy + 10, cz + 4, Blocks.STAINED_GLASS.pink());
            }
        }
    }

    private static void buildTree(Level level, int x, int baseY, int z) {
        for (int y = 0; y <= 4; y++) {
            place(level, x, baseY + y, z, Blocks.CHERRY_LOG);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) + Math.abs(dz) <= 3) {
                    place(level, x + dx, baseY + 5, z + dz, Blocks.CHERRY_LEAVES);
                }
                if (Math.abs(dx) + Math.abs(dz) <= 2) {
                    place(level, x + dx, baseY + 6, z + dz, Blocks.CHERRY_LEAVES);
                }
            }
        }
        place(level, x, baseY + 7, z, Blocks.CHERRY_LEAVES);
    }

    private static void place(Level level, int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), 3, 0);
    }

    // ---- project / choreography ----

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

    private static CinematicProject buildProject(Minecraft client, List<String> available, int outWidth, int outHeight) {
        int cx = client.player.blockPosition().getX();
        int cy = client.player.blockPosition().getY();
        int cz = client.player.blockPosition().getZ();
        double centerX = cx + 0.5;
        double centerZ = cz + 0.5;
        double targetY = cy + 1.15;

        String joy = pick(available, "joy", "happy");
        String fun = pick(available, "fun", "relaxed");
        String surprised = pick(available, "surprised", "angry");
        String blink = pick(available, "blink", "blink_l");
        String[] vowels = {
                pick(available, "a", "aa"), pick(available, "i", "ih"),
                pick(available, "u", "ou"), pick(available, "e", "ee"), pick(available, "o", "oh")};

        CinematicProject project = new CinematicProject(PROJECT_NAME);
        project.setFps(30.0);
        project.setCameraGaze(0.55F);
        project.setAudioTrack(new AudioTrack("neon_blossom.wav", 0.0, 1.0F, DURATION));

        // ---- cameras ----
        CameraTrack main = project.mainCamera();
        addLookAtKey(main, 0.0, centerX - 2.2, cy + 5.4, centerZ - 9.2,
                centerX, cy + 1.25, centerZ, 62.0F, Easing.EASE_IN_OUT, 0.0F);
        addLookAtKey(main, 1.875, centerX - 1.0, cy + 3.8, centerZ - 8.2,
                centerX, cy + 1.25, centerZ, 57.0F, Easing.EASE_IN_OUT, -1.0F);
        addLookAtKey(main, 3.75, centerX, cy + 2.6, centerZ - 7.2,
                centerX, cy + 1.25, centerZ, 52.0F, Easing.EASE_IN_OUT, 0.0F);
        addLookAtKey(main, 18.75, centerX, cy + 2.4, centerZ - 6.9,
                centerX, cy + 1.20, centerZ, 52.0F, Easing.EASE_IN_OUT, 0.0F);
        addLookAtKey(main, 20.625, centerX + 2.0, cy + 4.4, centerZ - 8.8,
                centerX, cy + 1.25, centerZ, 61.0F, Easing.EASE_IN_OUT, 2.0F);
        addLookAtKey(main, 22.5, centerX + 4.0, cy + 6.6, centerZ - 10.6,
                centerX, cy + 1.35, centerZ, 68.0F, Easing.EASE_IN_OUT, 0.0F);
        main.modifiers().setShake(new ShakeSettings(ShakeSettings.ShakeMode.HANDHELD, 0.02F, 0.35F, 0.9F, 11));

        String[] tracks = {"front", "close", "low", "sideL", "sideR", "top"};
        for (String name : tracks) {
            project.addCamera(name);
        }
        for (double time = 0.0; time <= DURATION + 1e-6; time += BEAT) {
            addLookAtKey(project.requireCamera("front"), time,
                    centerX + 0.5 * Math.sin(time * 0.7), cy + 2.0 + 0.25 * Math.sin(time * 0.9),
                    centerZ - 7.0 - 0.5 * Math.sin(time * 0.6),
                    centerX, targetY, centerZ, 52.0F, Easing.LINEAR, 0.0F);
            addLookAtKey(project.requireCamera("close"), time,
                    centerX + 0.55 * Math.sin(time * 0.55 + 0.4), cy + 1.5 + 0.08 * Math.sin(time * 0.9),
                    centerZ - 4.7 - 0.25 * Math.sin(time * 0.5),
                    centerX, cy + 1.36, centerZ, 42.0F, Easing.LINEAR, 0.0F);
            addLookAtKey(project.requireCamera("low"), time,
                    centerX + 0.9 * Math.sin(time * 0.6), cy + 0.6 + 0.08 * Math.sin(time * 1.1),
                    centerZ - 6.4 - 0.3 * Math.sin(time * 0.45),
                    centerX, cy + 1.35, centerZ, 63.0F, Easing.LINEAR, 0.0F);
            addOrbitKey(project.requireCamera("sideL"), time, centerX, cy + 2.1, centerZ,
                    -0.95 + 0.16 * Math.sin(time * 0.55), 7.4, targetY, 55.0F, 0.0F);
            addOrbitKey(project.requireCamera("sideR"), time, centerX, cy + 2.0, centerZ,
                    0.95 + 0.16 * Math.sin(time * 0.65 + 1.0), 7.4, targetY, 55.0F, 0.0F);
            addOrbitKey(project.requireCamera("top"), time, centerX, cy + 5.9 + 0.3 * Math.sin(time * 0.7),
                    centerZ, 0.22 * Math.sin(time * 0.45), 5.1, cy + 1.05, 55.0F, 0.0F);
        }
        project.requireCamera("low").modifiers().setShake(
                new ShakeSettings(ShakeSettings.ShakeMode.HANDHELD, 0.03F, 0.65F, 1.7F, 5));
        project.requireCamera("sideL").modifiers().setShake(
                new ShakeSettings(ShakeSettings.ShakeMode.HANDHELD, 0.025F, 0.5F, 1.4F, 7));
        project.requireCamera("sideR").modifiers().setShake(
                new ShakeSettings(ShakeSettings.ShakeMode.HANDHELD, 0.025F, 0.5F, 1.5F, 9));
        project.requireCamera("top").modifiers().setShake(
                new ShakeSettings(ShakeSettings.ShakeMode.HANDHELD, 0.02F, 0.45F, 1.1F, 13));

        // ---- shot list (cuts on bar/beat boundaries) ----
        project.addShot(new Shot("main", 0.0, 2.0 * BAR, 0.0));
        project.addShot(new Shot("sideL", 2.0 * BAR, 3.0 * BAR, 0.0));
        project.addShot(new Shot("front", 3.0 * BAR, 4.0 * BAR, 0.0));
        project.addShot(new Shot("low", 4.0 * BAR, 5.0 * BAR, 0.0));
        project.addShot(new Shot("close", 5.0 * BAR, 6.0 * BAR, 0.0));
        project.addShot(new Shot("sideR", 6.0 * BAR, 6.5 * BAR, 0.0));
        project.addShot(new Shot("low", 6.5 * BAR, 7.0 * BAR, 0.0));
        project.addShot(new Shot("top", 7.0 * BAR, 7.5 * BAR, 0.0));
        project.addShot(new Shot("close", 7.5 * BAR, 8.0 * BAR, 0.0));
        project.addShot(new Shot("sideL", 8.0 * BAR, 8.5 * BAR, 0.0));
        project.addShot(new Shot("front", 8.5 * BAR, 9.0 * BAR, 0.0));
        project.addShot(new Shot("low", 9.0 * BAR, 9.5 * BAR, 0.0));
        project.addShot(new Shot("top", 9.5 * BAR, 10.0 * BAR, 0.0));
        project.addShot(new Shot("main", 10.0 * BAR, 12.0 * BAR, 0.35));

        // ---- expressions ----
        project.addExpressionKey(new ExpressionKeyframe(0.0, joy, 0.65F, 3.9, 0.5, 0.5));
        project.addExpressionKey(new ExpressionKeyframe(3.55, fun, 0.85F, 3.9, 0.3, 0.4));
        project.addExpressionKey(new ExpressionKeyframe(7.1, joy, 0.9F, 2.6, 0.3, 0.3));
        project.addExpressionKey(new ExpressionKeyframe(9.35, surprised, 0.55F, 2.1, 0.2, 0.3));
        project.addExpressionKey(new ExpressionKeyframe(11.1, joy, 1.0F, 3.8, 0.2, 0.3));
        project.addExpressionKey(new ExpressionKeyframe(14.7, fun, 0.95F, 4.1, 0.3, 0.3));
        project.addExpressionKey(new ExpressionKeyframe(18.75, joy, 1.0F, 3.75, 0.25, 1.3));
        double[] blinks = {1.4, 3.2, 5.1, 6.9, 8.5, 10.4, 11.9, 13.6, 15.1, 16.8, 18.3, 19.8, 21.4};
        for (double t : blinks) {
            project.addExpressionKey(new ExpressionKeyframe(t, blink, 1.0F, 0.12, 0.03, 0.05));
        }
        for (double t = 2.0 * BAR; t < DURATION - 0.6; t += BEAT * 0.5) {
            int beat = (int) Math.round(t / (BEAT * 0.5));
            String vowel = vowels[beat % vowels.length];
            project.addExpressionKey(new ExpressionKeyframe(t, vowel, 0.32F, 0.21, 0.04, 0.05));
        }

        // ---- dance pose track sampled every 16th note ----
        double stepSeconds = BEAT / 4.0;
        int samples = (int) Math.ceil(DURATION / stepSeconds);
        for (int i = 0; i < samples; i++) {
            double time = i * stepSeconds;
            double beatIndex = time / BEAT;
            PoseFrame frame = poseAt(beatIndex);
            double keyDuration = stepSeconds * 1.35;
            double fade = i == 0 ? 0.02 : stepSeconds * 0.45;
            project.addPoseKey(new PoseKeyframe(time, "custom", 1.0F, keyDuration, fade, fade,
                    frame.bones(), frame.translations()));
        }

        // ---- focus pulls following the camera distance ----
        double[] focusTimes = {0.0, 2.0 * BAR, 4.0 * BAR, 6.0 * BAR, 8.0 * BAR, 10.0 * BAR, 12.0 * BAR};
        for (double time : focusTimes) {
            CameraSample sample = project.sampleCamera(Math.min(time, DURATION - 1e-4)).orElse(null);
            double distance = sample == null ? 8.0 : Math.sqrt(
                    Math.pow(sample.x() - centerX, 2) + Math.pow(sample.y() - targetY, 2)
                            + Math.pow(sample.z() - centerZ, 2));
            project.addFocusKey(new FocusKeyframe(time, Math.max(2.0, distance), 4.0, 3.2F,
                    Easing.EASE_IN_OUT));
        }

        // ---- captions & end card (render-cinematic-music-video skill format) ----
        project.addSubtitle(new SubtitleCue(0.25, 3.35,
                "NEON BLOSSOM", SubtitleCue.SubtitlePosition.TOP));
        project.addSubtitle(new SubtitleCue(0.45, 3.35,
                "Sendagaya Shino - Dance MV", SubtitleCue.SubtitlePosition.BOTTOM));
        project.addSubtitle(new SubtitleCue(3.85, 7.2,
                "Light it up, step to the beat", SubtitleCue.SubtitlePosition.BOTTOM));
        project.addSubtitle(new SubtitleCue(7.55, 10.9,
                "Cherry petals in the neon night", SubtitleCue.SubtitlePosition.BOTTOM));
        // Hook line lands on the chorus drop at bar 7 (11.25s).
        project.addSubtitle(new SubtitleCue(11.3, 14.8,
                "NEON BLOSSOM, DANCE FOREVER", SubtitleCue.SubtitlePosition.TOP));
        project.addSubtitle(new SubtitleCue(11.35, 14.7,
                "Hands up, feel the rhythm", SubtitleCue.SubtitlePosition.BOTTOM));
        project.addSubtitle(new SubtitleCue(15.05, 18.4,
                "Spin the world in pink and gold", SubtitleCue.SubtitlePosition.BOTTOM));
        project.addSubtitle(new SubtitleCue(18.95, 20.95,
                "Neon blossom, dance forever", SubtitleCue.SubtitlePosition.BOTTOM));
        // End card: brand lockup over the fade-out.
        project.addSubtitle(new SubtitleCue(21.05, 22.35,
                "CELERANT BOOMBOX", SubtitleCue.SubtitlePosition.CENTER));
        project.addSubtitle(new SubtitleCue(21.25, 22.35,
                "Dance MV rendered in-game", SubtitleCue.SubtitlePosition.BOTTOM));

        // ---- render preset ----
        RenderSettings render = project.renderSettings();
        render.setAspect(RenderSettings.OutputAspect.VERTICAL_9_16);
        render.setSize(outWidth, outHeight);
        render.setFit(RenderSettings.FitMode.CROP);
        render.setSupersample(1);
        render.setCrf(18);
        render.setPreset("fast");
        render.setGrade(0.02F, 1.08F, 1.22F, 1.0F, 0.35F, 2.5F);
        render.setFade(0.6, 1.4);
        render.setBurnSubtitles(true);
        render.setAntiAliasing(true);
        render.setAmbientOcclusion(0.45F);
        render.setRayTracing(0.35F);
        render.setFreezeWorld(true);
        return project;
    }

    private static CameraKeyframe lookAt(double time, double px, double py, double pz,
            double tx, double ty, double tz, float fov, Easing easing, float roll) {
        double dx = tx - px;
        double dy = ty - py;
        double dz = tz - pz;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 1e-4)));
        return new CameraKeyframe(time, px, py, pz, yaw, pitch, roll, fov, easing);
    }

    private static void addLookAtKey(CameraTrack track, double time, double px, double py, double pz,
            double tx, double ty, double tz, float fov, Easing easing, float roll) {
        track.addKey(lookAt(time, px, py, pz, tx, ty, tz, fov, easing, roll), 10_000);
    }

    private static void addOrbitKey(CameraTrack track, double time, double centerX, double y, double centerZ,
            double angle, double radius, double targetY, float fov, float roll) {
        double x = centerX + Math.sin(angle) * radius;
        double z = centerZ - Math.cos(angle) * radius;
        addLookAtKey(track, time, x, y, z, centerX, targetY, centerZ, fov, Easing.LINEAR, roll);
    }

    private record PoseFrame(Map<String, float[]> bones, Map<String, float[]> translations) {
    }

    private static void addDeg(Map<String, float[]> map, String bone, float x, float y, float z) {
        map.put(bone, new float[]{(float) Math.toRadians(x), (float) Math.toRadians(y), (float) Math.toRadians(z)});
    }

    private static void moveDeg(Map<String, float[]> map, String bone, float dx, float dy, float dz) {
        float[] existing = map.get(bone);
        if (existing == null) {
            addDeg(map, bone, dx, dy, dz);
        } else {
            existing[0] += (float) Math.toRadians(dx);
            existing[1] += (float) Math.toRadians(dy);
            existing[2] += (float) Math.toRadians(dz);
        }
    }

    private static PoseFrame poseAt(double beatIndex) {
        double bars = beatIndex / 4.0;
        double sway = Math.cos(Math.PI * beatIndex);
        double swayHalf = Math.sin(Math.PI * beatIndex);
        double bounce = 0.5 + 0.5 * Math.sin(2.0 * Math.PI * beatIndex);
        java.util.LinkedHashMap<String, float[]> bones = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, float[]> translations = new java.util.LinkedHashMap<>();
        double energy;
        if (bars < 2.0) {
            // Intro: slow rise into an open stance.
            double progress = Math.max(0.0, Math.min(1.0, beatIndex / 8.0));
            double wave = Math.sin(Math.PI * beatIndex * 0.5);
            addDeg(bones, "rightUpperArm", (float) (-18.0 - 42.0 * progress - 7.0 * wave), 0.0F,
                    (float) (12.0 + 16.0 * progress));
            addDeg(bones, "leftUpperArm", (float) (-18.0 - 42.0 * progress + 7.0 * wave), 0.0F,
                    (float) (-(12.0 + 16.0 * progress)));
            addDeg(bones, "rightLowerArm", 0.0F, 0.0F, (float) (15.0 + 30.0 * progress + 8.0 * sway));
            addDeg(bones, "leftLowerArm", 0.0F, 0.0F, (float) (-(15.0 + 30.0 * progress) + 8.0 * sway));
            addDeg(bones, "spine", (float) (4.0 * progress), (float) (6.0 * Math.sin(Math.PI * beatIndex * 0.25)),
                    (float) (5.0 * sway));
            addDeg(bones, "chest", 0.0F, (float) (4.0 * Math.sin(Math.PI * beatIndex * 0.25)),
                    (float) (3.0 * sway));
            addDeg(bones, "neck", 0.0F, (float) (3.0 * sway), 0.0F);
            addDeg(bones, "head", 0.0F, (float) (5.0 * sway), (float) (4.0 * sway));
            addDeg(bones, "leftUpperLeg", (float) (5.0 * sway), 0.0F, 0.0F);
            addDeg(bones, "rightUpperLeg", (float) (-5.0 * sway), 0.0F, 0.0F);
            addDeg(bones, "leftLowerLeg", (float) (4.0 + 10.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "rightLowerLeg", (float) (4.0 + 10.0 * bounce), 0.0F, 0.0F);
            energy = 0.25;
        } else if (bars < 6.0) {
            // Verse: step-touch with alternating arm reaches.
            double wave = Math.sin(Math.PI * beatIndex * 0.5);
            addDeg(bones, "rightUpperArm", (float) (-50.0 - 26.0 * wave), 0.0F, (float) (28.0 + 5.0 * sway));
            addDeg(bones, "rightLowerArm", 0.0F, 0.0F, (float) (44.0 + 18.0 * sway));
            addDeg(bones, "leftUpperArm", (float) (-50.0 + 26.0 * wave), 0.0F, (float) (-28.0 + 5.0 * sway));
            addDeg(bones, "leftLowerArm", 0.0F, 0.0F, (float) (-44.0 + 18.0 * sway));
            addDeg(bones, "hips", 0.0F, (float) (9.0 * sway),
                    (float) (3.0 * swayHalf));
            addDeg(bones, "spine", (float) (5.0 + 2.0 * bounce), (float) (12.0 * sway), (float) (7.0 * sway));
            addDeg(bones, "chest", 0.0F, (float) (8.0 * sway), (float) (4.0 * sway));
            addDeg(bones, "neck", (float) (-3.0), (float) (-3.0 * sway), 0.0F);
            addDeg(bones, "head", (float) (3.0 * bounce), (float) (8.0 * sway), (float) (6.0 * sway));
            addDeg(bones, "leftUpperLeg", (float) (14.0 * sway + 5.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "rightUpperLeg", (float) (-14.0 * sway + 5.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "leftLowerLeg", (float) (12.0 + 18.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "rightLowerLeg", (float) (10.0 + 16.0 * bounce), 0.0F, 0.0F);
            energy = 0.7;
        } else if (bars < 10.0) {
            // Chorus: 8-step arm sequence on half-beats.
            int step = Math.floorMod((int) Math.floor(beatIndex * 2.0), 8);
            switch (step) {
                case 0 -> {
                    addDeg(bones, "leftUpperArm", -82.0F, 0.0F, -22.0F);
                    addDeg(bones, "rightUpperArm", -82.0F, 0.0F, 22.0F);
                    addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -10.0F);
                    addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 10.0F);
                    addDeg(bones, "spine", -4.0F, 0.0F, 0.0F);
                    addDeg(bones, "head", -6.0F, 0.0F, 0.0F);
                }
                case 1 -> {
                    addDeg(bones, "rightUpperArm", -84.0F, 0.0F, 10.0F);
                    addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 3.0F);
                    addDeg(bones, "leftUpperArm", -25.0F, 0.0F, -35.0F);
                    addDeg(bones, "leftLowerArm", -20.0F, 0.0F, -70.0F);
                    addDeg(bones, "spine", 0.0F, 10.0F, 0.0F);
                    addDeg(bones, "head", 0.0F, 12.0F, 0.0F);
                }
                case 2 -> {
                    addDeg(bones, "leftUpperArm", -60.0F, 0.0F, -30.0F);
                    addDeg(bones, "rightUpperArm", -60.0F, 0.0F, 30.0F);
                    addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -55.0F);
                    addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 55.0F);
                    addDeg(bones, "spine", 6.0F, 0.0F, 0.0F);
                    addDeg(bones, "head", 4.0F, 0.0F, 0.0F);
                }
                case 3 -> {
                    addDeg(bones, "leftUpperArm", -84.0F, 0.0F, -10.0F);
                    addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -3.0F);
                    addDeg(bones, "rightUpperArm", -25.0F, 0.0F, 35.0F);
                    addDeg(bones, "rightLowerArm", -20.0F, 0.0F, 70.0F);
                    addDeg(bones, "spine", 0.0F, -10.0F, 0.0F);
                    addDeg(bones, "head", 0.0F, -12.0F, 0.0F);
                }
                case 4 -> {
                    addDeg(bones, "leftUpperArm", -34.0F, 0.0F, -46.0F);
                    addDeg(bones, "rightUpperArm", -86.0F, 0.0F, 30.0F);
                    addDeg(bones, "spine", 14.0F, 9.0F, 0.0F);
                    addDeg(bones, "head", -12.0F, -9.0F, 3.0F);
                    addDeg(bones, "leftUpperLeg", -14.0F, 0.0F, 0.0F);
                    addDeg(bones, "rightUpperLeg", 12.0F, 0.0F, 0.0F);
                }
                case 5 -> {
                    addDeg(bones, "leftUpperArm", -88.0F, 0.0F, -18.0F);
                    addDeg(bones, "rightUpperArm", -88.0F, 0.0F, 18.0F);
                    addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -8.0F);
                    addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 8.0F);
                    addDeg(bones, "spine", -6.0F, 0.0F, 0.0F);
                    addDeg(bones, "head", -8.0F, 0.0F, 0.0F);
                }
                case 6 -> {
                    addDeg(bones, "rightUpperArm", -72.0F, 0.0F, 26.0F);
                    addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 48.0F);
                    addDeg(bones, "leftUpperArm", -20.0F, 0.0F, -25.0F);
                    addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -40.0F);
                    addDeg(bones, "spine", 0.0F, 6.0F, -4.0F);
                    addDeg(bones, "head", 0.0F, 8.0F, 5.0F);
                }
                default -> {
                    addDeg(bones, "leftUpperArm", -72.0F, 0.0F, -26.0F);
                    addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -48.0F);
                    addDeg(bones, "rightUpperArm", -20.0F, 0.0F, 25.0F);
                    addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 40.0F);
                    addDeg(bones, "spine", 0.0F, -6.0F, 4.0F);
                    addDeg(bones, "head", 0.0F, -8.0F, -5.0F);
                }
            }
            moveDeg(bones, "spine", (float) (4.0 * bounce), (float) (10.0 * sway), (float) (6.0 * sway));
            moveDeg(bones, "chest", 0.0F, (float) (6.0 * sway), (float) (3.0 * sway));
            moveDeg(bones, "hips", 0.0F, (float) (10.0 * sway), (float) (4.0 * swayHalf));
            moveDeg(bones, "neck", 0.0F, (float) (-4.0 * sway), 0.0F);
            moveDeg(bones, "head", (float) (4.0 * bounce), (float) (5.0 * sway), (float) (5.0 * sway));
            addDeg(bones, "leftUpperLeg", (float) (16.0 * sway + 7.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "rightUpperLeg", (float) (-16.0 * sway + 7.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "leftLowerLeg", (float) (12.0 + 24.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "rightLowerLeg", (float) (10.0 + 22.0 * bounce), 0.0F, 0.0F);
            energy = 1.0;
        } else {
            // Finale: cheer + big wave, then hold the pose for the pull-back.
            double wave = Math.sin(2.0 * Math.PI * beatIndex);
            double tail = Math.max(0.0, Math.min(1.0, (beatIndex - 44.0) / 4.0));
            addDeg(bones, "leftUpperArm", (float) (-82.0 + 4.0 * wave), 0.0F, (float) (-22.0 + 5.0 * sway));
            addDeg(bones, "rightUpperArm", (float) (-82.0 - 4.0 * wave), 0.0F, (float) (22.0 + 5.0 * sway));
            addDeg(bones, "leftLowerArm", 0.0F, 0.0F, (float) (-10.0 + 8.0 * wave));
            addDeg(bones, "rightLowerArm", 0.0F, 0.0F, (float) (10.0 + 16.0 * wave + 38.0 * tail));
            addDeg(bones, "spine", (float) (-4.0 + 2.0 * bounce), (float) (6.0 * sway), (float) (4.0 * sway));
            addDeg(bones, "chest", 0.0F, (float) (4.0 * sway), (float) (2.0 * sway));
            addDeg(bones, "neck", 0.0F, 0.0F, 0.0F);
            addDeg(bones, "head", (float) (-3.0 + 2.0 * bounce), (float) (5.0 * sway), (float) (4.0 * sway));
            addDeg(bones, "leftUpperLeg", (float) (8.0 * sway + 5.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "rightUpperLeg", (float) (-8.0 * sway + 5.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "leftLowerLeg", (float) (8.0 + 18.0 * bounce), 0.0F, 0.0F);
            addDeg(bones, "rightLowerLeg", (float) (8.0 + 18.0 * bounce), 0.0F, 0.0F);
            energy = 0.9;
        }
        // Shared groove: hip bounce, slight side shift and knee sway.
        translations.put("hips", new float[]{
                (float) (0.035 * sway * energy),
                (float) (-0.012 - 0.028 * bounce * energy),
                (float) (0.010 * Math.sin(Math.PI * beatIndex * 0.5) * energy)});
        return new PoseFrame(bones, translations);
    }
}

