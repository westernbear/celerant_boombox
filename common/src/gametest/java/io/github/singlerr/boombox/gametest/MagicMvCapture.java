package io.github.singlerr.boombox.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
 * Optional reproducible production of the "Magic" AMV recreation: a 202s, 16:9, 118-cut lyric
 * music video built from the mod's own project model (multi-set stage, shot/camera/pose/expression
 * tracks, subtitle styles, focus pulls, audio bed and ffmpeg export). Runs only when
 * {@code celerant_boombox.mvProject=magic} together with {@code celerant_boombox.mvDir}.
 */
final class MagicMvCapture {
    private static final String PROJECT_NAME = "magic_mv";
    private static final String AUDIO_FILE = "magic_dawn.wav";
    private static final double BPM = 126.0;
    private static final double BEAT = 60.0 / BPM;
    private static final double DURATION = 202.0;

    // Eight themed backdrops around the avatar, degrees clockwise from +Z (behind the avatar).
    private static final String[] SET_NAMES = {
            "meadow", "ruin", "canyon", "autumn", "night", "statue", "cream", "cliff"};
    private static final double[] SET_ANGLES = {0, 45, 90, 135, 180, 225, 270, 315};

    private enum Move {
        STATIC, PUSH_IN, PULL_OUT, ORBIT_L, ORBIT_R, PAN_L, PAN_R,
        CRANE_UP, CRANE_DOWN, SKY, SKY_R, WALL, TOP_DOWN
    }

    private enum Act {
        IDLE, WALK, DANCE, WIND, SIT, REACH, ARMS_WIDE, WISH, LEAP, RESOLVE, LOOK_UP, WAVE, CHEER
    }

    private record ShotSpec(double end, String camera, Move move, Act act) {
    }

    private record CamDef(String name, int set, double radius, double height, double targetY,
            float fov, double shake, int seed) {
    }

    private MagicMvCapture() {
    }

    static void capture(GameTestDriver driver, Path out) throws Exception {
        Files.createDirectories(out);
        String assetDirProperty = System.getProperty("celerant_boombox.mvAssetDir", "assets/mv");
        Path assetDir = Path.of(assetDirProperty).toAbsolutePath().normalize();
        String avatarName = System.getProperty("celerant_boombox.mvAvatar", "furina.vrm");
        Path avatarSource = assetDir.resolve(avatarName);
        if (!Files.isRegularFile(avatarSource)) {
            avatarSource = assetDir.resolve("shino.vrm");
            avatarName = "shino.vrm";
        }
        final String avatarFile = avatarName;
        Path audioSource = assetDir.resolve(AUDIO_FILE);
        if (!Files.isRegularFile(avatarSource) || !Files.isRegularFile(audioSource)) {
            throw new IllegalStateException("Magic MV assets missing under " + assetDir
                    + " (need " + avatarName + " and " + AUDIO_FILE + ")");
        }
        Path gameDir = driver.gameDirectory();
        Path modelDir = gameDir.resolve("celerant").resolve("models");
        Files.createDirectories(modelDir);
        Files.copy(avatarSource, modelDir.resolve(avatarFile), StandardCopyOption.REPLACE_EXISTING);
        Path audioDir = gameDir.resolve("boombox").resolve("audio");
        Files.createDirectories(audioDir);
        Files.copy(audioSource, audioDir.resolve(AUDIO_FILE), StandardCopyOption.REPLACE_EXISTING);

        System.out.println("[Boombox MV] preparing Magic AMV recreation in " + gameDir);
        int width = Integer.getInteger("celerant_boombox.mvWidth", 1280);
        int height = Integer.getInteger("celerant_boombox.mvHeight", 720);
        int outWidth = Integer.getInteger("celerant_boombox.mvOutWidth", 1920);
        int outHeight = Integer.getInteger("celerant_boombox.mvOutHeight", 1080);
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
            client.level.setTimeFromServer(6_000L);
        });
        driver.waitTicks(6);

        driver.runOnClient(client -> {
            boolean started = CelerantBridge.loadAvatar(avatarFile, client.player.getX(),
                    client.player.getY(), client.player.getZ());
            if (!started) {
                throw new IllegalStateException("Celerant could not start loading " + avatarFile);
            }
        });
        driver.waitForClient(avatarFile + " loaded in Celerant", client -> CelerantBridge.readAvatar()
                .map(info -> info.path() != null && info.path().endsWith(avatarFile)).orElse(false), 30000);
        driver.runOnClient(client -> {
            if (!CelerantBridge.readAvatar().map(CelerantBridge.AvatarInfo::enabled).orElse(false)) {
                CelerantBridge.setAvatarEnabled(true);
            }
        });
        driver.waitForClient(avatarFile + " avatar enabled", client -> CelerantBridge.readAvatar()
                .map(CelerantBridge.AvatarInfo::enabled).orElse(false), 15000);
        driver.waitTicks(30);
        driver.runOnClient(client -> {
            List<String> expressions = CelerantBridge.expressionNames();
            System.out.println("[Boombox MV] Celerant expressions: " + expressions);
            CinematicProject project = buildProject(client, expressions, outWidth, outHeight);
            String range = System.getProperty("celerant_boombox.mvRange", "");
            if (range.contains(",")) {
                String[] parts = range.split(",", 2);
                project.renderSettings().setRange(Double.parseDouble(parts[0].trim()),
                        Double.parseDouble(parts[1].trim()));
            }
            try {
                ProjectStore.save(gameDir, project);
            } catch (IOException exception) {
                throw new RuntimeException("Could not save Magic MV project", exception);
            }
            CinematicController controller = BoomboxClient.controller();
            controller.replaceProject(project);
            project.setAvatarMetadata(CelerantBridge.readAvatar()
                    .map(CelerantBridge.AvatarInfo::path).orElse(null),
                    CelerantBridge.readAvatar().map(CelerantBridge.AvatarInfo::scale).orElse(1.0F));
            centerPlayer(client);
            client.level.setTimeFromServer(6_000L);
            String started = controller.startExport(fps);
            System.out.println("[Boombox MV] " + started);
        });

        driver.waitForClient("Magic MV frames captured", client -> {
            CinematicController controller = BoomboxClient.controller();
            return !controller.isExporting() && !controller.isPlaying();
        }, 3_600_000L);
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
            throw new AssertionError("Magic MV export folder was never created");
        }
        Path mp4 = exportDir.resolve("cinematic.mp4");
        long[] stable = {0L, -1L};
        driver.waitForClient("Magic MV cinematic.mp4 encoded", client -> {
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
                return now - stable[0] > 2000L;
            } catch (IOException exception) {
                return false;
            }
        }, 1_200_000L);
        if (!Files.isRegularFile(mp4) || Files.size(mp4) <= 100_000L) {
            throw new AssertionError("Magic MV export did not produce " + mp4);
        }
        Path target = out.resolve("magic_mv.mp4");
        Files.copy(mp4, target, StandardCopyOption.REPLACE_EXISTING);
        Path captions = exportDir.resolve("captions.ass");
        if (Files.isRegularFile(captions)) {
            Files.copy(captions, out.resolve("magic_mv.ass"), StandardCopyOption.REPLACE_EXISTING);
        }
        Path framesDir = exportDir.resolve("frames");
        if (Files.isDirectory(framesDir)) {
            int total = (int) Math.round(DURATION * fps);
            int[] picks = {total / 12, total / 3, total / 2, (total * 3) / 4, Math.max(0, total - 12)};
            for (int index = 0; index < picks.length; index++) {
                Path frame = framesDir.resolve(String.format(Locale.ROOT, "frame_%06d.png", picks[index]));
                if (Files.isRegularFile(frame)) {
                    Files.copy(frame, out.resolve("magic_still_" + (index + 1) + ".png"),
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

        for (int x = -18; x <= 18; x++) {
            for (int z = -18; z <= 18; z++) {
                for (int y = 0; y <= 13; y++) {
                    place(level, cx + x, cy + y, cz + z, Blocks.AIR);
                }
            }
        }
        // Center dais + eight themed floor wedges.
        for (int x = -16; x <= 16; x++) {
            for (int z = -16; z <= 16; z++) {
                double dist = Math.sqrt(x * x + z * z);
                if (dist > 16.4) {
                    continue;
                }
                int ax = Math.abs(x);
                int az = Math.abs(z);
                Block block;
                if (ax <= 1 && az <= 1) {
                    block = ((x + z) & 1) == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_DEEPSLATE;
                } else if (ax == 2 && az <= 2 || az == 2 && ax <= 2) {
                    block = Blocks.GOLD_BLOCK;
                } else if ((ax == 3 && az == 0) || (az == 3 && ax == 0)) {
                    block = Blocks.SEA_LANTERN;
                } else {
                    double angle = Math.toDegrees(Math.atan2(x, z));
                    if (angle < 0) {
                        angle += 360.0;
                    }
                    int sector = (int) Math.round(angle / 45.0) % 8;
                    block = floorBlock(sector, x, z);
                }
                place(level, cx + x, cy - 1, cz + z, block);
            }
        }
        // Continuous cylindrical mural ring: each 45-degree zone carries one palette, so a camera
        // looking outward from the open centre sees a single clean theme.
        buildMuralRing(level, cx, cy, cz);
    }

    private static int hash(int a, int b, int salt) {
        int h = a * 374761393 + b * 668265263 + salt * 2147483647;
        h = (h ^ (h >>> 13)) * 1274126177;
        return Math.abs(h ^ (h >>> 16));
    }

    private static Block floorBlock(int sector, int x, int z) {
        int h = hash(x, z, sector + 1);
        return switch (sector) {
            case 0 -> h % 17 == 0 ? Blocks.WOOL.pink()
                    : (h % 13 == 0 ? Blocks.WOOL.white()
                    : (h % 11 == 0 ? Blocks.WOOL.red() : (h % 7 == 0 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK)));
            case 1 -> h % 9 == 0 ? Blocks.DYED_TERRACOTTA.orange()
                    : (h % 5 == 0 ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.RED_SANDSTONE);
            case 2 -> {
                if (x >= 4 && Math.abs(z) <= 1) {
                    yield (x % 3 == 0) ? Blocks.SEA_LANTERN : Blocks.CONCRETE.lightBlue();
                }
                yield h % 9 == 0 ? Blocks.PRISMARINE
                        : (h % 6 == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE);
            }
            case 3 -> h % 23 == 0 ? Blocks.PUMPKIN
                    : (h % 9 == 0 ? Blocks.CONCRETE.orange()
                    : (h % 5 == 0 ? Blocks.COARSE_DIRT : Blocks.PODZOL));
            case 4 -> h % 29 == 0 ? Blocks.SEA_LANTERN
                    : (h % 11 == 0 ? Blocks.CONCRETE.cyan()
                    : (h % 6 == 0 ? Blocks.CONCRETE.blue() : Blocks.DEEPSLATE_TILES));
            case 5 -> h % 13 == 0 ? Blocks.PRISMARINE_BRICKS
                    : (h % 7 == 0 ? Blocks.STONE_BRICKS
                    : (h % 5 == 0 ? Blocks.MOSS_BLOCK : Blocks.MOSSY_STONE_BRICKS));
            case 6 -> h % 31 == 0 ? Blocks.GOLD_BLOCK
                    : (h % 7 == 0 ? Blocks.CONCRETE.white()
                    : (h % 4 == 0 ? Blocks.QUARTZ_BLOCK : Blocks.SMOOTH_QUARTZ));
            default -> h % 17 == 0 ? Blocks.CONCRETE.yellow()
                    : (h % 11 == 0 ? Blocks.CONCRETE.orange()
                    : (h % 6 == 0 ? Blocks.PACKED_MUD : Blocks.GRASS_BLOCK));
        };
    }

    private static void buildMuralRing(Level level, int cx, int cy, int cz) {
        double radius = 16.5;
        for (double deg = 0.0; deg < 360.0; deg += 0.4) {
            int sector = ((int) Math.floor((deg + 22.5) / 45.0)) % 8;
            double diff = deg - SET_ANGLES[sector];
            while (diff > 180.0) {
                diff -= 360.0;
            }
            while (diff < -180.0) {
                diff += 360.0;
            }
            double u = Math.toRadians(diff) * radius;
            double a = Math.toRadians(deg);
            double dx = Math.sin(a);
            double dz = Math.cos(a);
            for (int v = 0; v <= 10; v++) {
                Block block = backdropBlock(sector, u, v);
                for (double depth : new double[]{radius, radius + 0.5, radius + 1.0}) {
                    int bx = (int) Math.floor(cx + 0.5 + dx * depth);
                    int bz = (int) Math.floor(cz + 0.5 + dz * depth);
                    place(level, bx, cy + v, bz, block);
                }
            }
        }
    }

    private static Block backdropBlock(int sector, double u, int v) {
        int ui = (int) Math.round(u * 2.0);
        int h = hash(ui, v, sector + 11);
        double au = Math.abs(u);
        return switch (sector) {
            case 0 -> { // blossom meadow
                if (au > 4.4 && au < 5.0) {
                    yield Blocks.CHERRY_LOG;
                }
                if (v == 0) {
                    yield (h % 3 == 0) ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
                }
                if (h % 17 == 0) {
                    yield Blocks.SEA_LANTERN;
                }
                yield switch (h % 7) {
                    case 0 -> Blocks.STAINED_GLASS.pink();
                    case 1 -> Blocks.STAINED_GLASS.white();
                    case 2 -> Blocks.DYED_TERRACOTTA.pink();
                    case 3, 4 -> Blocks.CHERRY_LEAVES;
                    case 5 -> Blocks.AZALEA_LEAVES;
                    default -> Blocks.CHERRY_LEAVES;
                };
            }
            case 1 -> { // golden sunset ruin
                if (v >= 8) {
                    yield (h % 5 == 0) ? Blocks.GOLD_BLOCK : Blocks.CUT_RED_SANDSTONE;
                }
                if (h % 19 == 0) {
                    yield Blocks.SHROOMLIGHT;
                }
                yield switch (h % 7) {
                    case 0 -> Blocks.DYED_TERRACOTTA.orange();
                    case 1 -> Blocks.TERRACOTTA;
                    case 2 -> Blocks.CHISELED_RED_SANDSTONE;
                    case 3 -> Blocks.SMOOTH_RED_SANDSTONE;
                    default -> Blocks.RED_SANDSTONE;
                };
            }
            case 2 -> { // waterfall canyon
                if (au <= 1.5) {
                    if (h % 7 == 0) {
                        yield Blocks.SEA_LANTERN;
                    }
                    yield (v % 3 == 0) ? Blocks.CONCRETE.lightBlue() : Blocks.STAINED_GLASS.lightBlue();
                }
                if (v == 0) {
                    yield Blocks.PRISMARINE;
                }
                if (h % 21 == 0) {
                    yield Blocks.SEA_LANTERN;
                }
                yield switch (h % 6) {
                    case 0 -> Blocks.MOSSY_COBBLESTONE;
                    case 1 -> Blocks.MOSS_BLOCK;
                    case 2 -> Blocks.ANDESITE;
                    case 3 -> Blocks.COBBLESTONE;
                    default -> Blocks.STONE;
                };
            }
            case 3 -> { // autumn forest
                if ((au > 4.4 && au < 5.0) || (au > 1.9 && au < 2.5)) {
                    yield Blocks.DARK_OAK_LOG;
                }
                if (h % 19 == 0) {
                    yield Blocks.SHROOMLIGHT;
                }
                if (v == 0) {
                    yield (h % 3 == 0) ? Blocks.PUMPKIN : Blocks.COARSE_DIRT;
                }
                yield switch (h % 6) {
                    case 0 -> Blocks.WOOL.orange();
                    case 1 -> Blocks.WOOL.red();
                    case 2 -> Blocks.WOOL.yellow();
                    case 3 -> Blocks.DYED_TERRACOTTA.orange();
                    case 4 -> Blocks.ACACIA_LEAVES;
                    default -> Blocks.WOOL.orange();
                };
            }
            case 4 -> { // night starfield
                if (u * u + (v - 6.4) * (v - 6.4) <= 5.2) {
                    yield Blocks.PEARLESCENT_FROGLIGHT;
                }
                if (h % 13 == 0) {
                    yield Blocks.STAINED_GLASS.white();
                }
                if (h % 23 == 0) {
                    yield Blocks.SEA_LANTERN;
                }
                if (v == 1 && au > 4.0 && au < 4.8) {
                    yield Blocks.SOUL_LANTERN;
                }
                yield switch (h % 5) {
                    case 0 -> Blocks.CONCRETE.blue();
                    case 1 -> Blocks.CONCRETE.cyan();
                    case 2 -> Blocks.DEEPSLATE;
                    default -> Blocks.CONCRETE.black();
                };
            }
            case 5 -> { // hero statue glade
                if (au <= 1.2 && v >= 7 && v <= 8) {
                    yield Blocks.PRISMARINE_BRICKS;
                }
                if (au <= 2.3 && v >= 2 && v <= 6) {
                    yield (v % 2 == 0) ? Blocks.PRISMARINE_BRICKS : Blocks.DARK_PRISMARINE;
                }
                if (au > 2.3 && au <= 4.0 && (v == 4 || v == 5)) {
                    yield Blocks.PRISMARINE_BRICKS;
                }
                if (u * u + (v - 6.0) * (v - 6.0) <= 2.0) {
                    yield Blocks.SEA_LANTERN;
                }
                if (h % 17 == 0) {
                    yield Blocks.STAINED_GLASS.lime();
                }
                yield switch (h % 5) {
                    case 0 -> Blocks.MOSSY_STONE_BRICKS;
                    case 1 -> Blocks.STONE_BRICKS;
                    case 2 -> Blocks.MOSS_BLOCK;
                    default -> Blocks.MOSSY_STONE_BRICKS;
                };
            }
            case 6 -> { // cream dream gallery
                boolean frameOuter = (au >= 1.9 && au <= 4.6 && (v == 2 || v == 7));
                boolean frameSide = (v >= 2 && v <= 7 && (Math.abs(au - 1.9) < 0.3 || Math.abs(au - 4.6) < 0.3));
                if (frameOuter || frameSide) {
                    yield Blocks.CONCRETE.black();
                }
                if (au > 1.9 && au < 4.6 && v > 2 && v < 7) {
                    yield switch ((ui + v) % 4) {
                        case 0 -> Blocks.CONCRETE.cyan();
                        case 1 -> Blocks.CONCRETE.lightBlue();
                        case 2 -> Blocks.CONCRETE.orange();
                        default -> Blocks.CONCRETE.white();
                    };
                }
                if (v >= 8) {
                    yield (h % 5 == 0) ? Blocks.GOLD_BLOCK : Blocks.CONCRETE.white();
                }
                if (h % 23 == 0) {
                    yield Blocks.PEARLESCENT_FROGLIGHT;
                }
                yield switch (h % 4) {
                    case 0 -> Blocks.QUARTZ_BLOCK;
                    case 1 -> Blocks.CONCRETE.white();
                    default -> Blocks.SMOOTH_QUARTZ;
                };
            }
            default -> { // sunset cliff
                double hillTop = 1.6 + 1.0 * Math.cos(u * 0.55);
                if (v <= hillTop) {
                    yield (h % 3 == 0) ? Blocks.CONCRETE.black() : Blocks.DEEPSLATE;
                }
                if (u * u + (v - 6.4) * (v - 6.4) <= 4.2) {
                    yield (h % 3 == 0) ? Blocks.GLOWSTONE : Blocks.SHROOMLIGHT;
                }
                if ((v == 5 || v == 8) && h % 5 == 0 && au > 2.0) {
                    yield Blocks.STAINED_GLASS.white();
                }
                yield switch (v % 4) {
                    case 0 -> Blocks.DYED_TERRACOTTA.orange();
                    case 1 -> Blocks.CONCRETE.orange();
                    case 2 -> Blocks.CONCRETE.yellow();
                    default -> Blocks.RED_SANDSTONE;
                };
            }
        };
    }

    private static void place(Level level, int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), 3, 0);
    }

    // ---- production tables ----

    private static Map<String, CamDef> cameraDefs() {
        Map<String, CamDef> defs = new LinkedHashMap<>();
        for (int set = 0; set < SET_NAMES.length; set++) {
            String n = SET_NAMES[set];
            defs.put(n + "_wide", new CamDef(n + "_wide", set, 10.5, 2.30, 1.12, 15.1F, 0.016F, 101 + set));
            defs.put(n + "_mid", new CamDef(n + "_mid", set, 6.4, 1.75, 1.22, 18.0F, 0.020F, 201 + set));
            defs.put(n + "_close", new CamDef(n + "_close", set, 2.4, 1.52, 1.42, 22.0F, 0.012F, 301 + set));
        }
        defs.put("meadow_low", new CamDef("meadow_low", 0, 9.0, 0.55, 1.45, 16.0F, 0.030F, 401));
        defs.put("canyon_low", new CamDef("canyon_low", 2, 9.0, 0.55, 1.45, 16.0F, 0.030F, 402));
        defs.put("statue_low", new CamDef("statue_low", 5, 9.0, 0.55, 1.45, 16.0F, 0.030F, 403));
        defs.put("cliff_low", new CamDef("cliff_low", 7, 9.0, 0.55, 1.45, 16.0F, 0.030F, 404));
        defs.put("top_down", new CamDef("top_down", 0, 0.0, 8.2, 1.05, 22.0F, 0.022F, 501));
        return defs;
    }

    private static List<ShotSpec> shotSpecs() {
        List<ShotSpec> shots = new ArrayList<>();
        // Cut boundaries transcribed from the reference AMV's 118 shots.
        add(shots, 3.30, "meadow_wide", Move.SKY, Act.LOOK_UP);
        add(shots, 5.27, "cliff_wide", Move.SKY_R, Act.LOOK_UP);
        add(shots, 6.13, "autumn_mid", Move.PUSH_IN, Act.IDLE);
        add(shots, 7.13, "autumn_wide", Move.PAN_L, Act.IDLE);
        add(shots, 9.03, "autumn_close", Move.PUSH_IN, Act.WIND);
        add(shots, 11.80, "autumn_wide", Move.CRANE_UP, Act.WIND);
        add(shots, 13.73, "cliff_wide", Move.SKY, Act.LOOK_UP);
        add(shots, 14.70, "meadow_wide", Move.SKY_R, Act.LOOK_UP);
        add(shots, 20.33, "meadow_wide", Move.PUSH_IN, Act.IDLE);
        add(shots, 23.53, "meadow_low", Move.PAN_R, Act.WALK);
        add(shots, 27.23, "ruin_close", Move.PUSH_IN, Act.WALK);
        add(shots, 29.10, "canyon_wide", Move.PUSH_IN, Act.WIND);
        add(shots, 30.53, "canyon_close", Move.PUSH_IN, Act.WIND);
        add(shots, 31.37, "ruin_mid", Move.ORBIT_R, Act.SIT);
        add(shots, 31.77, "ruin_close", Move.PAN_L, Act.DANCE);
        add(shots, 33.73, "cliff_wide", Move.SKY, Act.WIND);
        add(shots, 34.67, "meadow_wide", Move.SKY_R, Act.WIND);
        add(shots, 35.53, "meadow_close", Move.PUSH_IN, Act.WIND);
        add(shots, 36.60, "autumn_mid", Move.CRANE_DOWN, Act.SIT);
        add(shots, 37.53, "autumn_wide", Move.PAN_L, Act.WALK);
        add(shots, 39.50, "statue_wide", Move.PUSH_IN, Act.WALK);
        add(shots, 41.90, "statue_mid", Move.ORBIT_R, Act.IDLE);
        add(shots, 42.30, "statue_close", Move.PUSH_IN, Act.IDLE);
        add(shots, 43.27, "meadow_wide", Move.PAN_R, Act.DANCE);
        add(shots, 47.03, "meadow_close", Move.PUSH_IN, Act.IDLE);
        add(shots, 48.97, "ruin_close", Move.PUSH_IN, Act.REACH);
        add(shots, 50.80, "meadow_mid", Move.WALL, Act.WIND);
        add(shots, 52.23, "cream_wide", Move.PUSH_IN, Act.IDLE);
        add(shots, 54.80, "ruin_close", Move.ORBIT_L, Act.DANCE);
        add(shots, 55.60, "cliff_wide", Move.PUSH_IN, Act.LOOK_UP);
        add(shots, 56.53, "cliff_wide", Move.SKY_R, Act.ARMS_WIDE);
        add(shots, 57.57, "statue_mid", Move.PUSH_IN, Act.WISH);
        add(shots, 58.47, "night_mid", Move.ORBIT_L, Act.WISH);
        add(shots, 59.37, "top_down", Move.PUSH_IN, Act.WALK);
        add(shots, 61.30, "cream_mid", Move.ORBIT_R, Act.DANCE);
        add(shots, 62.27, "cream_mid", Move.PUSH_IN, Act.CHEER);
        add(shots, 63.27, "cream_wide", Move.WALL, Act.WAVE);
        add(shots, 65.27, "autumn_mid", Move.ORBIT_L, Act.WALK);
        add(shots, 66.10, "top_down", Move.ORBIT_R, Act.WALK);
        add(shots, 67.10, "night_mid", Move.PAN_L, Act.IDLE);
        add(shots, 67.60, "night_close", Move.PUSH_IN, Act.IDLE);
        add(shots, 68.77, "night_close", Move.PUSH_IN, Act.LOOK_UP);
        add(shots, 70.83, "night_wide", Move.CRANE_UP, Act.LOOK_UP);
        add(shots, 71.43, "night_close", Move.PUSH_IN, Act.WISH);
        add(shots, 71.93, "night_close", Move.PAN_L, Act.WISH);
        add(shots, 73.33, "ruin_mid", Move.ORBIT_R, Act.WISH);
        add(shots, 75.60, "meadow_wide", Move.PAN_L, Act.WALK);
        add(shots, 77.60, "autumn_wide", Move.CRANE_UP, Act.DANCE);
        add(shots, 78.37, "cliff_wide", Move.SKY_R, Act.DANCE);
        add(shots, 79.40, "cliff_close", Move.PUSH_IN, Act.WIND);
        add(shots, 80.40, "meadow_mid", Move.WALL, Act.DANCE);
        add(shots, 83.20, "ruin_close", Move.PUSH_IN, Act.IDLE);
        add(shots, 83.90, "meadow_close", Move.PUSH_IN, Act.IDLE);
        add(shots, 85.03, "autumn_close", Move.PUSH_IN, Act.IDLE);
        add(shots, 89.80, "meadow_close", Move.PUSH_IN, Act.LOOK_UP);
        add(shots, 91.43, "meadow_wide", Move.PAN_R, Act.DANCE);
        add(shots, 92.27, "canyon_close", Move.PUSH_IN, Act.WIND);
        add(shots, 92.63, "ruin_close", Move.PAN_L, Act.IDLE);
        add(shots, 94.60, "ruin_close", Move.ORBIT_R, Act.WISH);
        add(shots, 95.53, "cream_mid", Move.PUSH_IN, Act.IDLE);
        add(shots, 96.40, "cliff_wide", Move.SKY, Act.LOOK_UP);
        add(shots, 97.47, "cliff_low", Move.PUSH_IN, Act.LEAP);
        add(shots, 98.40, "autumn_wide", Move.PUSH_IN, Act.WALK);
        add(shots, 100.37, "canyon_wide", Move.ORBIT_L, Act.DANCE);
        add(shots, 102.77, "canyon_mid", Move.WALL, Act.WIND);
        add(shots, 103.17, "cliff_wide", Move.CRANE_UP, Act.REACH);
        add(shots, 104.13, "cliff_wide", Move.SKY_R, Act.LOOK_UP);
        add(shots, 107.90, "meadow_wide", Move.SKY_R, Act.LOOK_UP);
        add(shots, 109.83, "cream_wide", Move.WALL, Act.WAVE);
        add(shots, 111.67, "autumn_mid", Move.PUSH_IN, Act.WISH);
        add(shots, 113.10, "ruin_mid", Move.PUSH_IN, Act.WISH);
        add(shots, 115.67, "statue_wide", Move.PAN_L, Act.IDLE);
        add(shots, 116.47, "meadow_wide", Move.CRANE_UP, Act.DANCE);
        add(shots, 117.40, "night_wide", Move.PUSH_IN, Act.LOOK_UP);
        add(shots, 118.43, "night_close", Move.PUSH_IN, Act.WISH);
        add(shots, 119.33, "cream_mid", Move.PUSH_IN, Act.CHEER);
        add(shots, 120.23, "night_mid", Move.PAN_R, Act.IDLE);
        add(shots, 122.13, "ruin_mid", Move.ORBIT_L, Act.ARMS_WIDE);
        add(shots, 122.97, "meadow_mid", Move.ORBIT_R, Act.REACH);
        add(shots, 125.97, "night_wide", Move.PAN_L, Act.IDLE);
        add(shots, 126.97, "autumn_close", Move.PUSH_IN, Act.WIND);
        add(shots, 127.90, "autumn_wide", Move.PAN_R, Act.WALK);
        add(shots, 129.57, "cliff_wide", Move.PUSH_IN, Act.REACH);
        add(shots, 131.67, "meadow_wide", Move.CRANE_UP, Act.LOOK_UP);
        add(shots, 132.80, "cliff_low", Move.ORBIT_R, Act.REACH);
        add(shots, 134.17, "night_wide", Move.ORBIT_L, Act.LOOK_UP);
        add(shots, 134.63, "night_close", Move.PUSH_IN, Act.WISH);
        add(shots, 136.47, "cream_mid", Move.PUSH_IN, Act.RESOLVE);
        add(shots, 139.63, "ruin_close", Move.PUSH_IN, Act.WISH);
        add(shots, 141.20, "cliff_low", Move.PUSH_IN, Act.LEAP);
        add(shots, 145.13, "autumn_mid", Move.ORBIT_R, Act.DANCE);
        add(shots, 146.03, "cliff_wide", Move.PUSH_IN, Act.LOOK_UP);
        add(shots, 153.63, "statue_wide", Move.CRANE_UP, Act.WISH);
        add(shots, 155.57, "statue_low", Move.PUSH_IN, Act.WISH);
        add(shots, 157.40, "cliff_wide", Move.PUSH_IN, Act.ARMS_WIDE);
        add(shots, 158.83, "meadow_wide", Move.SKY, Act.LOOK_UP);
        add(shots, 160.33, "meadow_mid", Move.PUSH_IN, Act.DANCE);
        add(shots, 161.13, "autumn_mid", Move.PAN_L, Act.WISH);
        add(shots, 162.03, "cliff_wide", Move.PAN_L, Act.LOOK_UP);
        add(shots, 163.23, "ruin_mid", Move.ORBIT_R, Act.WISH);
        add(shots, 165.03, "statue_wide", Move.ORBIT_L, Act.WISH);
        add(shots, 170.47, "ruin_mid", Move.CRANE_UP, Act.WISH);
        add(shots, 172.70, "meadow_wide", Move.CRANE_UP, Act.DANCE);
        add(shots, 173.53, "canyon_mid", Move.PUSH_IN, Act.CHEER);
        add(shots, 176.23, "night_wide", Move.PAN_R, Act.RESOLVE);
        add(shots, 180.80, "cream_mid", Move.PUSH_IN, Act.WISH);
        add(shots, 186.97, "cliff_low", Move.ORBIT_L, Act.ARMS_WIDE);
        add(shots, 187.90, "meadow_mid", Move.PUSH_IN, Act.DANCE);
        add(shots, 188.87, "autumn_mid", Move.PUSH_IN, Act.WISH);
        add(shots, 189.30, "cliff_wide", Move.PUSH_IN, Act.LOOK_UP);
        add(shots, 190.53, "ruin_mid", Move.PUSH_IN, Act.WISH);
        add(shots, 192.63, "statue_wide", Move.PUSH_IN, Act.WISH);
        add(shots, 193.30, "ruin_close", Move.PUSH_IN, Act.WISH);
        add(shots, 194.13, "meadow_wide", Move.PUSH_IN, Act.DANCE);
        add(shots, 195.13, "canyon_mid", Move.PUSH_IN, Act.CHEER);
        add(shots, 195.63, "night_wide", Move.PUSH_IN, Act.RESOLVE);
        add(shots, 199.37, "cream_mid", Move.PUSH_IN, Act.WISH);
        add(shots, 202.00, "meadow_wide", Move.SKY, Act.LOOK_UP);
        return shots;
    }

    private static void add(List<ShotSpec> shots, double end, String camera, Move move, Act act) {
        shots.add(new ShotSpec(end, camera, move, act));
    }

    // ---- project ----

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

    private static CinematicProject buildProject(Minecraft client, List<String> available,
            int outWidth, int outHeight) {
        int cx = client.player.blockPosition().getX();
        int cy = client.player.blockPosition().getY();
        int cz = client.player.blockPosition().getZ();
        double centerX = cx + 0.5;
        double centerZ = cz + 0.5;

        String joy = pick(available, "joy", "happy");
        String fun = pick(available, "fun", "relaxed");
        String sorrow = pick(available, "sorrow", "sad");
        String surprised = pick(available, "Surprised", "surprised", "angry");
        String angry = pick(available, "angry", "Surprised");
        String extra = pick(available, "Extra", "fun");
        String blink = pick(available, "blink", "blink_l");
        String[] vowels = {
                pick(available, "a", "aa"), pick(available, "i", "ih"),
                pick(available, "u", "ou"), pick(available, "e", "ee"), pick(available, "o", "oh")};

        List<ShotSpec> specs = shotSpecs();
        Map<String, CamDef> defs = cameraDefs();

        CinematicProject project = new CinematicProject(PROJECT_NAME);
        project.setFps(30.0);
        project.setCameraGaze(0.4F);
        project.setAudioTrack(new AudioTrack(AUDIO_FILE, 0.0, 1.0F, DURATION));

        // ---- cameras + shot cuts ----
        project.mainCamera();
        for (CamDef def : defs.values()) {
            project.addCamera(def.name());
            CameraTrack track = project.requireCamera(def.name());
            track.modifiers().setShake(new ShakeSettings(ShakeSettings.ShakeMode.HANDHELD,
                    (float) def.shake(), 0.45F, 1.15F, def.seed()));
        }

        double start = 0.0;
        for (int i = 0; i < specs.size(); i++) {
            ShotSpec spec = specs.get(i);
            CamDef def = defs.get(spec.camera());
            double end = spec.end();
            if (def == null) {
                throw new IllegalStateException("Unknown camera in shot table: " + spec.camera());
            }
            CameraTrack track = project.requireCamera(def.name());
            addMoveKeys(track, def, spec.move(), start, end, centerX, cy, centerZ);
            project.addShot(new Shot(def.name(), start, end, 0.0));
            start = end;
        }
        // Give the unused main camera a valid key so older tooling sees content.
        addLookAtKey(project.mainCamera(), 0.0, centerX, cy + 2.0, centerZ - 5.4,
                centerX, cy + 1.2, centerZ, 58.0F, Easing.LINEAR, 0.0F);

        // ---- acting: sampled custom pose track ----
        double stepSeconds = BEAT / 4.0;
        int samples = (int) Math.ceil(DURATION / stepSeconds);
        for (int i = 0; i < samples; i++) {
            double time = i * stepSeconds;
            ShotSpec spec = shotAt(specs, time);
            double shotStart = shotStart(specs, time);
            double progress = spec == null ? 0.0 : Math.max(0.0, Math.min(1.0,
                    (time - shotStart) / Math.max(0.05, spec.end() - shotStart)));
            CamDef camDef = spec == null ? null : defs.get(spec.camera());
            boolean turnAround = camDef != null && camDef.set() >= 3 && camDef.set() <= 6;
            PoseFrame frame = poseAt(spec == null ? Act.IDLE : spec.act(), time / BEAT, progress, turnAround);
            double keyDuration = stepSeconds * 1.35;
            double fade = i == 0 ? 0.02 : stepSeconds * 0.45;
            project.addPoseKey(new PoseKeyframe(time, "custom", 1.0F, keyDuration, fade, fade,
                    frame.bones(), frame.translations()));
        }

        // ---- expressions ----
        project.addExpressionKey(new ExpressionKeyframe(0.0, surprised, 0.35F));
        double[] moodTimes = {16.3, 31.5, 46.4, 67.1, 78.4, 92.6, 107.9, 120.2, 137.8, 153.6, 199.4};
        String[] moods = {joy, fun, joy, sorrow, fun, joy, joy, angry, sorrow, joy, joy};
        float[] moodWeights = {0.45F, 0.65F, 0.85F, 0.6F, 0.55F, 0.8F, 0.9F, 0.45F, 0.4F, 0.95F, 0.5F};
        for (int i = 0; i < moodTimes.length; i++) {
            project.addExpressionKey(new ExpressionKeyframe(moodTimes[i], moods[i], moodWeights[i]));
        }
        // Timed accents: wonder, resolve, comic "Extra" beats.
        addTimedExpr(project, 14.85, surprised, 0.55F, 1.2, 0.15, 0.3);
        addTimedExpr(project, 43.35, surprised, 0.5F, 1.1, 0.15, 0.3);
        addTimedExpr(project, 85.2, surprised, 0.7F, 1.6, 0.15, 0.3);
        addTimedExpr(project, 118.5, surprised, 0.55F, 0.9, 0.1, 0.2);
        addTimedExpr(project, 122.2, angry, 0.55F, 1.3, 0.12, 0.25);
        addTimedExpr(project, 126.1, angry, 0.5F, 1.5, 0.12, 0.25);
        addTimedExpr(project, 129.8, angry, 0.5F, 1.4, 0.12, 0.25);
        addTimedExpr(project, 132.9, angry, 0.45F, 1.3, 0.12, 0.25);
        addTimedExpr(project, 61.4, extra, 0.55F, 0.9, 0.1, 0.2);
        addTimedExpr(project, 118.45, extra, 0.6F, 0.85, 0.08, 0.15);
        addTimedExpr(project, 122.4, extra, 0.5F, 0.8, 0.08, 0.15);
        addTimedExpr(project, 173.0, extra, 0.6F, 0.8, 0.08, 0.15);
        addTimedExpr(project, 194.6, extra, 0.6F, 0.8, 0.08, 0.15);
        // Blinks every ~2.1s.
        for (double t = 1.4; t < DURATION - 1.0; t += 2.1) {
            project.addExpressionKey(new ExpressionKeyframe(t, blink, 1.0F, 0.12, 0.03, 0.05));
        }
        // Closed eyes during wish / held-soft shots.
        start = 0.0;
        for (ShotSpec spec : specs) {
            if ((spec.act() == Act.WISH || spec.act() == Act.LOOK_UP) && spec.end() - start >= 1.0) {
                project.addExpressionKey(new ExpressionKeyframe(start + 0.12, blink, 1.0F,
                        Math.max(0.3, spec.end() - start - 0.24), 0.08, 0.1));
            }
            start = spec.end();
        }
        // Lip-sync vowels on 8th notes across the sung sections.
        double[][] sung = {{16.3, 67.1}, {78.4, 120.2}, {137.8, 199.4}};
        for (double[] range : sung) {
            int index = 0;
            for (double t = range[0]; t < range[1] - 0.2; t += BEAT * 0.5) {
                project.addExpressionKey(new ExpressionKeyframe(t, vowels[index++ % vowels.length],
                        0.3F, 0.21, 0.04, 0.05));
            }
        }

        // ---- focus pulls per shot ----
        start = 0.0;
        for (ShotSpec spec : specs) {
            CamDef def = defs.get(spec.camera());
            double mid = (start + spec.end()) * 0.5;
            CameraSample sample = project.sampleCamera(Math.min(mid, DURATION - 1e-4)).orElse(null);
            double distance = sample == null ? 4.0 : Math.sqrt(
                    Math.pow(sample.x() - centerX, 2) + Math.pow(sample.y() - (cy + 1.2), 2)
                            + Math.pow(sample.z() - centerZ, 2));
            float blur = switch (spec.move()) {
                case WALL, SKY, SKY_R -> 2.4F;
                case TOP_DOWN -> 1.4F;
                default -> def.name().endsWith("_close") ? 4.6F : (def.name().endsWith("_mid") ? 3.2F : 2.0F);
            };
            if (spec.move() == Move.WALL || spec.move() == Move.SKY || spec.move() == Move.SKY_R) {
                distance = 7.0;
            }
            project.addFocusKey(new FocusKeyframe(start, Math.max(1.4, distance), 5.0, blur, Easing.EASE_IN_OUT));
            start = spec.end();
        }

        addSubtitles(project);
        addMarkers(project);

        // ---- render preset ----
        RenderSettings render = project.renderSettings();
        render.setAspect(RenderSettings.OutputAspect.WIDE_16_9);
        render.setSize(outWidth, outHeight);
        render.setFit(RenderSettings.FitMode.CROP);
        render.setSupersample(1);
        render.setCrf(28);
        render.setPreset("medium");
        render.setGrade(0.02F, 1.07F, 1.16F, 1.0F, 0.30F, 2.2F);
        render.setFade(1.3, 2.6);
        render.setBurnSubtitles(true);
        render.setAntiAliasing(true);
        render.setAmbientOcclusion(0.4F);
        render.setRayTracing(0.3F);
        render.setFreezeWorld(true);
        return project;
    }

    private static void addTimedExpr(CinematicProject project, double time, String name, float weight,
            double duration, double fadeIn, double fadeOut) {
        project.addExpressionKey(new ExpressionKeyframe(time, name, weight, duration, fadeIn, fadeOut));
    }

    private static ShotSpec shotAt(List<ShotSpec> specs, double time) {
        double start = 0.0;
        for (ShotSpec spec : specs) {
            if (time < spec.end() - 1e-9) {
                return spec;
            }
            start = spec.end();
        }
        return specs.get(specs.size() - 1);
    }

    private static double shotStart(List<ShotSpec> specs, double time) {
        double start = 0.0;
        for (ShotSpec spec : specs) {
            if (time < spec.end() - 1e-9) {
                return start;
            }
            start = spec.end();
        }
        return start;
    }

    // ---- camera moves ----

    private static void addMoveKeys(CameraTrack track, CamDef def, Move move, double start, double end,
            double centerX, double cy, double centerZ) {
        if (def.name().equals("top_down")) {
            double z0 = centerZ - 1.3;
            double y0 = cy + 8.2;
            double y1 = cy + (move == Move.PUSH_IN ? 7.2 : 8.0);
            addLookAtKey(track, start, centerX, y0, z0, centerX, cy + 1.05, centerZ, 22.0F, Easing.EASE_IN_OUT,
                    move == Move.ORBIT_R ? -8.0F : 0.0F);
            addLookAtKey(track, end, centerX, y1, z0, centerX, cy + 1.05, centerZ, 21.0F, Easing.EASE_IN_OUT,
                    move == Move.ORBIT_R ? 8.0F : 0.0F);
            return;
        }
        double angle = SET_ANGLES[def.set()];
        for (int phase = 0; phase < 2; phase++) {
            double p = phase;
            double a = angle;
            double r = def.radius();
            double h = def.height();
            double ty = def.targetY();
            double lateral = 0.0;
            double targetLateral = 0.0;
            double targetDepth = 0.0;
            float fov = def.fov();
            float roll = 0.0F;
            boolean behindAvatar = false;
            double latAmp = Math.min(1.3, 0.2 * def.radius());
            switch (move) {
                case STATIC -> lateral = 0.15 * p;
                case PUSH_IN -> {
                    r *= 1.0 - 0.12 * p;
                    fov -= 0.8F * (float) p;
                }
                case PULL_OUT -> r *= 1.0 + 0.14 * p;
                case ORBIT_L -> a = angle - 9.0 + 18.0 * p;
                case ORBIT_R -> a = angle + 9.0 - 18.0 * p;
                case PAN_L -> lateral = -latAmp + 2.0 * latAmp * p;
                case PAN_R -> lateral = latAmp - 2.0 * latAmp * p;
                case CRANE_UP -> {
                    h = def.height() - 0.35 + 1.05 * p;
                    ty = def.targetY() + 0.12 * p;
                }
                case CRANE_DOWN -> {
                    h = def.height() + 0.6 - 0.9 * p;
                    ty = def.targetY() - 0.05 * p;
                }
                case SKY -> {
                    behindAvatar = true;
                    targetDepth = 16.4;
                    ty = 9.0;
                    h = 1.4;
                    targetLateral = -1.5 + 3.0 * p;
                    fov = 38.0F;
                }
                case SKY_R -> {
                    behindAvatar = true;
                    targetDepth = 16.4;
                    ty = 9.0;
                    h = 1.4;
                    targetLateral = 1.5 - 3.0 * p;
                    fov = 38.0F;
                }
                case WALL -> {
                    behindAvatar = true;
                    targetDepth = 16.4;
                    ty = 4.6;
                    h = def.height() * 0.8;
                    targetLateral = -1.6 + 3.2 * p;
                    fov = 34.0F;
                }
                default -> {
                }
            }
            double rad = Math.toRadians(a);
            double dx = Math.sin(rad);
            double dz = Math.cos(rad);
            double tx = Math.cos(rad);
            double tz = -Math.sin(rad);
            double px;
            double pz;
            if (behindAvatar) {
                px = centerX + dx * 9.5 + tx * lateral;
                pz = centerZ + dz * 9.5 + tz * lateral;
            } else {
                px = centerX - dx * r + tx * lateral;
                pz = centerZ - dz * r + tz * lateral;
            }
            double py = cy + h;
            double qx = centerX + dx * targetDepth + tx * targetLateral;
            double qz = centerZ + dz * targetDepth + tz * targetLateral;
            double qy = cy + ty;
            addLookAtKey(track, phase == 0 ? start : end, px, py, pz, qx, qy, qz, fov, Easing.EASE_IN_OUT, roll);
        }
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

    // ---- acting poses ----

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

    private static PoseFrame poseAt(Act act, double beatIndex, double progress, boolean turnAround) {
        LinkedHashMap<String, float[]> bones = new LinkedHashMap<>();
        LinkedHashMap<String, float[]> translations = new LinkedHashMap<>();
        double sway = Math.cos(Math.PI * beatIndex);
        double swayHalf = Math.sin(Math.PI * beatIndex);
        double slow = Math.sin(Math.PI * beatIndex * 0.25);
        double bounce = 0.5 + 0.5 * Math.sin(2.0 * Math.PI * beatIndex);
        double hipsY = 0.0;
        switch (act) {
            case IDLE -> {
                addDeg(bones, "rightUpperArm", -2.0F, 0.0F, (float) (-8.0 + 2.0 * slow));
                addDeg(bones, "leftUpperArm", -2.0F, 0.0F, (float) (8.0 - 2.0 * slow));
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, -6.0F);
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, 6.0F);
                addDeg(bones, "spine", (float) (2.0 + 1.5 * slow), (float) (3.0 * sway), (float) (2.0 * sway));
                addDeg(bones, "chest", 0.0F, (float) (2.0 * sway), (float) (1.5 * sway));
                addDeg(bones, "neck", 0.0F, (float) (2.0 * slow), 0.0F);
                addDeg(bones, "head", (float) (2.0 * slow), (float) (4.0 * sway), (float) (3.0 * sway));
                addDeg(bones, "leftUpperLeg", 0.0F, 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", 0.0F, 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", 2.0F, 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", 2.0F, 0.0F, 0.0F);
            }
            case WALK -> {
                double swing = Math.sin(Math.PI * beatIndex);
                double swing2 = Math.sin(Math.PI * beatIndex + Math.PI);
                addDeg(bones, "leftUpperLeg", (float) (26.0 * swing), 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", (float) (26.0 * swing2), 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", (float) (10.0 + 26.0 * Math.max(0.0, -swing)), 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", (float) (10.0 + 26.0 * Math.max(0.0, -swing2)), 0.0F, 0.0F);
                addDeg(bones, "leftUpperArm", (float) (-10.0 - 24.0 * swing), 0.0F, 4.0F);
                addDeg(bones, "rightUpperArm", (float) (-10.0 - 24.0 * swing2), 0.0F, -4.0F);
                addDeg(bones, "leftLowerArm", -14.0F, 0.0F, 6.0F);
                addDeg(bones, "rightLowerArm", -14.0F, 0.0F, -6.0F);
                addDeg(bones, "spine", 4.0F, (float) (6.0 * swing), (float) (3.0 * sway));
                addDeg(bones, "chest", 0.0F, (float) (-4.0 * swing), 0.0F);
                addDeg(bones, "neck", -2.0F, (float) (-2.0 * swing), 0.0F);
                addDeg(bones, "head", 2.0F, (float) (4.0 * sway), 0.0F);
                hipsY = -0.02 - 0.025 * Math.abs(swing);
            }
            case DANCE -> {
                addDeg(bones, "leftUpperArm", (float) (-56.0 + 22.0 * swayHalf), 0.0F, (float) (-30.0 - 8.0 * sway));
                addDeg(bones, "rightUpperArm", (float) (-56.0 - 22.0 * swayHalf), 0.0F, (float) (30.0 + 8.0 * sway));
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, (float) (-42.0 - 16.0 * sway));
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, (float) (42.0 + 16.0 * sway));
                addDeg(bones, "spine", (float) (4.0 + 2.0 * bounce), (float) (8.0 * sway), (float) (7.0 * sway));
                addDeg(bones, "chest", 0.0F, (float) (6.0 * sway), (float) (4.0 * sway));
                addDeg(bones, "neck", -3.0F, (float) (-3.0 * sway), 0.0F);
                addDeg(bones, "head", (float) (3.0 * bounce), (float) (7.0 * sway), (float) (6.0 * sway));
                addDeg(bones, "leftUpperLeg", (float) (13.0 * sway + 5.0 * bounce), 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", (float) (-13.0 * sway + 5.0 * bounce), 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", (float) (10.0 + 18.0 * bounce), 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", (float) (8.0 + 16.0 * bounce), 0.0F, 0.0F);
                hipsY = -0.015 - 0.03 * bounce;
            }
            case WIND -> {
                addDeg(bones, "rightUpperArm", (float) (-72.0 + 4.0 * slow), 0.0F, 14.0F);
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, (float) (72.0 + 8.0 * slow));
                addDeg(bones, "leftUpperArm", -12.0F, 0.0F, (float) (-16.0 - 4.0 * slow));
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -14.0F);
                addDeg(bones, "spine", -5.0F, (float) (4.0 * sway), (float) (3.0 * sway));
                addDeg(bones, "chest", -2.0F, (float) (3.0 * sway), 0.0F);
                addDeg(bones, "neck", -6.0F, (float) (3.0 * slow), 0.0F);
                addDeg(bones, "head", (float) (-10.0 + 2.0 * slow), (float) (5.0 * sway), (float) (4.0 * sway));
                addDeg(bones, "leftUpperLeg", 3.0F, 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", -3.0F, 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", 4.0F, 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", 4.0F, 0.0F, 0.0F);
                hipsY = -0.01 - 0.012 * bounce;
            }
            case SIT -> {
                addDeg(bones, "leftUpperLeg", 78.0F, 0.0F, -6.0F);
                addDeg(bones, "rightUpperLeg", 70.0F, 0.0F, 6.0F);
                addDeg(bones, "leftLowerLeg", 18.0F, 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", 46.0F, 0.0F, 0.0F);
                addDeg(bones, "rightUpperArm", -16.0F, 0.0F, 16.0F);
                addDeg(bones, "leftUpperArm", -16.0F, 0.0F, -16.0F);
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 22.0F);
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -22.0F);
                addDeg(bones, "spine", -6.0F, (float) (2.0 * slow), (float) (2.0 * sway));
                addDeg(bones, "chest", -2.0F, 0.0F, 0.0F);
                addDeg(bones, "head", (float) (4.0 * slow), (float) (4.0 * sway), 0.0F);
                hipsY = -0.56 - 0.01 * bounce;
            }
            case REACH -> {
                addDeg(bones, "rightUpperArm", (float) (-126.0 + 6.0 * slow), 0.0F, 18.0F);
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 8.0F);
                addDeg(bones, "leftUpperArm", -20.0F, 0.0F, (float) (-24.0 - 6.0 * slow));
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -12.0F);
                addDeg(bones, "spine", -6.0F, (float) (5.0 * sway), (float) (4.0 * sway));
                addDeg(bones, "chest", -3.0F, (float) (3.0 * sway), 0.0F);
                addDeg(bones, "neck", -6.0F, 0.0F, 0.0F);
                addDeg(bones, "head", (float) (-12.0 + 2.0 * slow), (float) (4.0 * sway), 0.0F);
                addDeg(bones, "leftUpperLeg", 6.0F, 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", -6.0F, 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", 6.0F, 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", 6.0F, 0.0F, 0.0F);
                hipsY = -0.015 - 0.012 * bounce;
            }
            case ARMS_WIDE -> {
                double lift = 6.0 * slow;
                addDeg(bones, "leftUpperArm", (float) (-96.0 - lift), 0.0F, (float) (-54.0 - 5.0 * slow));
                addDeg(bones, "rightUpperArm", (float) (-96.0 + lift), 0.0F, (float) (54.0 + 5.0 * slow));
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -10.0F);
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 10.0F);
                addDeg(bones, "spine", -8.0F, (float) (4.0 * sway), (float) (3.0 * sway));
                addDeg(bones, "chest", -4.0F, (float) (3.0 * sway), 0.0F);
                addDeg(bones, "neck", -6.0F, 0.0F, 0.0F);
                addDeg(bones, "head", -14.0F, (float) (4.0 * sway), 0.0F);
                addDeg(bones, "leftUpperLeg", 2.0F, 0.0F, -2.0F);
                addDeg(bones, "rightUpperLeg", -2.0F, 0.0F, 2.0F);
                addDeg(bones, "leftLowerLeg", 3.0F, 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", 3.0F, 0.0F, 0.0F);
                hipsY = 0.03 + 0.015 * bounce;
            }
            case WISH -> {
                addDeg(bones, "rightUpperArm", -30.0F, 0.0F, 18.0F);
                addDeg(bones, "leftUpperArm", -30.0F, 0.0F, -18.0F);
                addDeg(bones, "rightLowerArm", -96.0F, 0.0F, 30.0F);
                addDeg(bones, "leftLowerArm", -96.0F, 0.0F, -30.0F);
                addDeg(bones, "spine", 6.0F, (float) (2.0 * slow), (float) (2.0 * sway));
                addDeg(bones, "chest", 3.0F, 0.0F, 0.0F);
                addDeg(bones, "neck", 6.0F, 0.0F, 0.0F);
                addDeg(bones, "head", 12.0F, (float) (3.0 * sway), 0.0F);
                addDeg(bones, "leftUpperLeg", 1.0F, 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", -1.0F, 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", 3.0F, 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", 3.0F, 0.0F, 0.0F);
                hipsY = -0.015 - 0.01 * bounce;
            }
            case LEAP -> {
                double jump = Math.sin(Math.PI * Math.max(0.0, Math.min(1.0, progress * 1.1)));
                addDeg(bones, "leftUpperArm", (float) (-24.0 - 104.0 * jump), 0.0F, -26.0F);
                addDeg(bones, "rightUpperArm", (float) (-24.0 - 104.0 * jump), 0.0F, 26.0F);
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -8.0F);
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 8.0F);
                addDeg(bones, "spine", (float) (-5.0 * jump), 0.0F, 0.0F);
                addDeg(bones, "head", (float) (-10.0 * jump), 0.0F, 0.0F);
                addDeg(bones, "leftUpperLeg", (float) (46.0 * jump), 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", (float) (38.0 * jump), 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", (float) (66.0 * jump), 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", (float) (58.0 * jump), 0.0F, 0.0F);
                hipsY = 0.32 * jump;
            }
            case RESOLVE -> {
                addDeg(bones, "rightUpperArm", -28.0F, 0.0F, 14.0F);
                addDeg(bones, "rightLowerArm", -88.0F, 0.0F, 30.0F);
                addDeg(bones, "leftUpperArm", -6.0F, 0.0F, -12.0F);
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -12.0F);
                addDeg(bones, "spine", 3.0F, (float) (3.0 * sway), (float) (2.0 * sway));
                addDeg(bones, "chest", 0.0F, (float) (2.0 * sway), 0.0F);
                addDeg(bones, "head", -4.0F, (float) (4.0 * sway), 0.0F);
                addDeg(bones, "leftUpperLeg", 3.0F, 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", -3.0F, 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", 3.0F, 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", 3.0F, 0.0F, 0.0F);
                hipsY = -0.012 - 0.012 * bounce;
            }
            case LOOK_UP -> {
                addDeg(bones, "rightUpperArm", 6.0F, 0.0F, (float) (12.0 + 3.0 * slow));
                addDeg(bones, "leftUpperArm", 6.0F, 0.0F, (float) (-12.0 - 3.0 * slow));
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 12.0F);
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -12.0F);
                addDeg(bones, "spine", -6.0F, (float) (3.0 * sway), (float) (2.0 * sway));
                addDeg(bones, "chest", -3.0F, 0.0F, 0.0F);
                addDeg(bones, "neck", -10.0F, 0.0F, 0.0F);
                addDeg(bones, "head", -18.0F, (float) (4.0 * sway), 0.0F);
                addDeg(bones, "leftUpperLeg", -2.0F, 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", 2.0F, 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", 3.0F, 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", 3.0F, 0.0F, 0.0F);
                hipsY = -0.01 - 0.01 * bounce;
            }
            case WAVE -> {
                double wave = Math.sin(Math.PI * beatIndex * 2.0);
                addDeg(bones, "rightUpperArm", (float) (-74.0 + 4.0 * wave), 0.0F, 24.0F);
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, (float) (52.0 + 22.0 * wave));
                addDeg(bones, "leftUpperArm", -4.0F, 0.0F, -10.0F);
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -12.0F);
                addDeg(bones, "spine", 2.0F, (float) (4.0 * sway), (float) (3.0 * sway));
                addDeg(bones, "head", 2.0F, (float) (6.0 * sway), (float) (5.0 * wave));
                addDeg(bones, "leftUpperLeg", (float) (4.0 * sway), 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", (float) (-4.0 * sway), 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", (float) (4.0 + 8.0 * bounce), 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", (float) (4.0 + 8.0 * bounce), 0.0F, 0.0F);
                hipsY = -0.01 - 0.02 * bounce;
            }
            case CHEER -> {
                double wave = Math.sin(Math.PI * beatIndex * 2.0);
                addDeg(bones, "leftUpperArm", (float) (-108.0 + 5.0 * wave), 0.0F, -22.0F);
                addDeg(bones, "rightUpperArm", (float) (-108.0 - 5.0 * wave), 0.0F, 22.0F);
                addDeg(bones, "leftLowerArm", 0.0F, 0.0F, -10.0F);
                addDeg(bones, "rightLowerArm", 0.0F, 0.0F, 10.0F);
                addDeg(bones, "spine", (float) (-5.0 + 2.0 * bounce), (float) (5.0 * sway), (float) (4.0 * sway));
                addDeg(bones, "chest", 0.0F, (float) (4.0 * sway), 0.0F);
                addDeg(bones, "head", (float) (-6.0 + 2.0 * bounce), (float) (5.0 * sway), (float) (4.0 * sway));
                addDeg(bones, "leftUpperLeg", (float) (8.0 * sway + 5.0 * bounce), 0.0F, 0.0F);
                addDeg(bones, "rightUpperLeg", (float) (-8.0 * sway + 5.0 * bounce), 0.0F, 0.0F);
                addDeg(bones, "leftLowerLeg", (float) (8.0 + 18.0 * bounce), 0.0F, 0.0F);
                addDeg(bones, "rightLowerLeg", (float) (8.0 + 18.0 * bounce), 0.0F, 0.0F);
                hipsY = 0.01 + 0.03 * bounce;
            }
            default -> {
            }
        }
        if (turnAround) {
            moveDeg(bones, "hips", 0.0F, 180.0F, 0.0F);
        }
        translations.put("hips", new float[]{
                (float) (0.03 * sway), (float) hipsY, (float) (0.01 * slow)});
        return new PoseFrame(bones, translations);
    }

    // ---- captions (original lyric script timed to the reference's cut rhythm) ----

    private static SubtitleCue.SubtitleStyle script(float scale, int color, boolean italic, int fade) {
        return new SubtitleCue.SubtitleStyle("Lobster Two", scale, color, true, italic, fade);
    }

    private static void sub(CinematicProject project, double start, double end, String text,
            SubtitleCue.SubtitlePosition position, SubtitleCue.SubtitleStyle style) {
        project.addSubtitle(new SubtitleCue(start, end, text, position, style));
    }

    private static void addSubtitles(CinematicProject project) {
        SubtitleCue.SubtitleStyle lyric = script(1.25F, 0xFFF3DA, true, 140);
        SubtitleCue.SubtitleStyle big = script(2.05F, 0xFFF6E4, true, 120);
        SubtitleCue.SubtitleStyle huge = script(2.6F, 0xFFFFFF, true, 160);
        SubtitleCue.SubtitleStyle tag = new SubtitleCue.SubtitleStyle("Arial", 0.72F, 0xFFE9C4, false, false, 120);
        SubtitleCue.SubtitleStyle small = new SubtitleCue.SubtitleStyle("Arial", 0.62F, 0xFFFFFF, false, false, 120);
        var TOP = SubtitleCue.SubtitlePosition.TOP;
        var MID = SubtitleCue.SubtitlePosition.CENTER;
        var BOT = SubtitleCue.SubtitlePosition.BOTTOM;

        // Intro credits + title card.
        sub(project, 6.3, 9.0, "MUSIC · SYNTHESISED IN-GAME", TOP, small);
        sub(project, 9.2, 11.8, "STARRING · FURINA · VRM BY MADOKA-SENPAI", BOT, small);
        sub(project, 12.0, 14.6, "RENDERED WITH CELERANT BOOMBOX", TOP, small);
        sub(project, 14.9, 20.1, "AN IN-GAME MUSIC VIDEO", TOP, small);
        sub(project, 15.0, 20.1, "MAGIC", MID, huge);
        sub(project, 15.3, 20.1, "CELERANT BOOMBOX · FURINA", BOT, small);

        // Verse 1.
        sub(project, 16.5, 20.2, "I step into the morning light", BOT, lyric);
        sub(project, 20.4, 23.4, "WALK", MID, big);
        sub(project, 20.6, 23.3, "through the ember glow", BOT, lyric);
        sub(project, 23.6, 27.1, "through the embers, warm and gold", BOT, lyric);
        sub(project, 27.5, 30.4, "the water falls in my wake", MID, lyric);
        sub(project, 29.2, 30.4, "Water FALLS", TOP, big);
        sub(project, 30.6, 33.2, "as I dance", MID, big);
        sub(project, 31.9, 33.5, "let the wind", TOP, big);
        sub(project, 33.9, 36.4, "let the wind kiss my face", BOT, lyric);
        sub(project, 36.8, 39.4, "with every chance", MID, lyric);
        sub(project, 37.6, 39.5, "every Step", TOP, big);
        sub(project, 39.7, 41.8, "Everywhere", TOP, big);
        sub(project, 42.0, 43.2, "you don't need a plan", BOT, lyric);
        sub(project, 43.4, 46.9, "PLAN", TOP, huge);
        sub(project, 43.8, 46.9, "you don't need a plan", BOT, lyric);
        sub(project, 47.1, 50.6, "take what's left and make it shine", BOT, lyric);
        sub(project, 50.9, 52.2, "GOLD", MID, big);
        sub(project, 52.3, 54.6, "turn the dust to gold", BOT, lyric);

        // Hook 1.
        sub(project, 54.9, 57.5, "oh I know it's a long and winding road", BOT, lyric);
        sub(project, 54.85, 56.4, "HOME", MID, big);
        sub(project, 55.7, 58.5, "far from home, breathing in the smoke", BOT, lyric);
        sub(project, 56.6, 58.6, "don't let go", TOP, lyric);
        sub(project, 58.6, 61.0, "of the MAGIC in your hand", MID, big);
        sub(project, 59.5, 61.2, "WORLD", MID, huge);
        sub(project, 61.4, 63.0, "you will stand on top of the world", BOT, lyric);
        sub(project, 63.4, 66.8, "you will stand on top of the world", BOT, lyric);

        // Verse 2.
        sub(project, 78.6, 82.2, "I always dreamed of dancing with the stars", BOT, lyric);
        sub(project, 82.4, 85.0, "they seemed so far, so far away", BOT, lyric);
        sub(project, 85.2, 88.6, "I knew the road would test my heart", BOT, lyric);
        sub(project, 88.8, 92.3, "but I never once looked away", BOT, lyric);
        sub(project, 89.9, 91.4, "Everywhere", TOP, lyric);

        // Pre-hook 2.
        sub(project, 92.7, 96.3, "with every road a chance to grow", BOT, lyric);
        sub(project, 96.5, 100.2, "I see it everywhere I go", BOT, lyric);
        sub(project, 100.4, 104.0, "take the leap and you might succeed", BOT, lyric);
        sub(project, 104.2, 107.6, "turn the dust to gold", BOT, lyric);

        // Hook 2.
        sub(project, 107.95, 109.8, "on top of the", TOP, lyric);
        sub(project, 107.95, 109.8, "WORLD", MID, huge);
        sub(project, 107.95, 111.5, "oh I know it's a long and winding road", BOT, lyric);
        sub(project, 109.9, 113.0, "far from home, breathing in the smoke", BOT, lyric);
        sub(project, 113.2, 115.6, "don't let go of the magic in your hand", BOT, lyric);
        sub(project, 115.8, 118.2, "you will stand on top of the world", BOT, lyric);
        sub(project, 118.45, 119.3, "KNOW", MID, big);

        // Kinetic break.
        sub(project, 120.3, 122.0, "THAT IT'S A LONELY ROAD", TOP, tag);
        sub(project, 120.4, 122.1, "KNOW", MID, big);
        sub(project, 122.2, 125.9, "AND YOU DON'T KNOW", MID, big);
        sub(project, 122.4, 123.0, "WHERE?", TOP, lyric);
        sub(project, 122.9, 123.6, "WHERE?", BOT, lyric);
        sub(project, 123.4, 124.0, "WHERE?", TOP, lyric);
        sub(project, 123.9, 124.5, "WHERE?", BOT, lyric);
        sub(project, 124.4, 125.1, "WHERE?", TOP, lyric);
        sub(project, 126.1, 127.8, "IF YOU'LL MAKE IT", MID, big);
        sub(project, 128.0, 129.5, "FOR YOU", MID, big);
        sub(project, 129.7, 131.6, "ON TOP OF THE", TOP, lyric);
        sub(project, 131.8, 132.7, "OH!", MID, big);
        sub(project, 132.9, 134.1, "know that it's a lonely road", BOT, lyric);
        sub(project, 134.3, 136.3, "STAND", MID, huge);
        sub(project, 134.7, 136.4, "far from home", BOT, lyric);
        sub(project, 136.6, 139.5, "breathing in the smoke", BOT, lyric);

        // Final chorus A + B.
        sub(project, 139.8, 141.1, "FOR", MID, big);
        sub(project, 141.4, 144.9, "LONELY ROAD", TOP, big);
        sub(project, 141.5, 144.9, "oh I know it's a long and winding road", BOT, lyric);
        sub(project, 145.3, 146.0, "HOME", MID, huge);
        sub(project, 146.2, 149.5, "in the smoke, don't let go", BOT, lyric);
        sub(project, 149.7, 153.4, "of the magic in your hand", BOT, lyric);
        sub(project, 153.8, 155.4, "don't let go", TOP, lyric);
        sub(project, 155.7, 157.3, "FOR", MID, big);
        sub(project, 157.5, 158.8, "WORLD", MID, big);
        sub(project, 158.95, 160.2, "you will stand on top of the world", BOT, lyric);
        sub(project, 160.4, 162.0, "don't let go", TOP, lyric);
        sub(project, 162.2, 165.0, "oh I know it's a long and winding road", BOT, lyric);
        sub(project, 165.2, 170.3, "don't let go of the magic in your hand", BOT, lyric);
        sub(project, 170.6, 172.6, "LONELY ROAD", TOP, big);
        sub(project, 172.8, 173.5, "HOME", TOP, big);
        sub(project, 173.7, 176.1, "far from home, in the smoke", BOT, lyric);
        sub(project, 176.4, 180.6, "don't let go of the magic in your hand", BOT, lyric);
        sub(project, 180.9, 182.0, "FOR", MID, big);
        sub(project, 180.9, 186.8, "for you will stand on top of the world", BOT, lyric);
        sub(project, 182.1, 183.4, "ON TOP OF", TOP, lyric);
        sub(project, 183.5, 186.8, "WORLD", MID, huge);
        sub(project, 187.0, 188.8, "for you will stand on top of the world", BOT, lyric);
        sub(project, 189.0, 190.4, "don't let go", TOP, lyric);
        sub(project, 190.6, 192.5, "of the magic in your hand", BOT, lyric);
        sub(project, 192.7, 193.9, "you will stand on top of the world", BOT, lyric);
        sub(project, 194.3, 195.5, "don't let go", TOP, lyric);
        sub(project, 195.7, 199.2, "ON TOP OF THE WORLD", MID, big);
        sub(project, 195.75, 199.2, "you will stand on top of the world", BOT, lyric);

        // End card over the fade-out.
        sub(project, 199.5, 201.7, "CELERANT BOOMBOX", MID, big);
        sub(project, 199.7, 201.7, "Magic MV · rendered in-game", BOT, small);
    }

    private static void addMarkers(CinematicProject project) {
        project.addMarker(new io.github.singlerr.boombox.cinematic.Marker(14.7, "title", "Magic MV title card"));
        project.addMarker(new io.github.singlerr.boombox.cinematic.Marker(46.4, "hook1", "Hook 1"));
        project.addMarker(new io.github.singlerr.boombox.cinematic.Marker(107.9, "hook2", "Hook 2"));
        project.addMarker(new io.github.singlerr.boombox.cinematic.Marker(153.6, "final", "Final chorus"));
    }
}
