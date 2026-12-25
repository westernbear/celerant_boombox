package io.github.singlerr.boombox.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.RenderTarget;

import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.HitKeyframe;
import io.github.singlerr.boombox.cinematic.PoseKeyframe;
import io.github.singlerr.boombox.cinematic.Take;
import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.CelerantBridge;
import io.github.singlerr.boombox.client.CinematicController;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;

/** Checks against real Vivecraft and Celerant Vivecraft jars, on Vivecraft's headset-less null driver. */
final class VivecraftChecks {
    private static final Vector3f HAND_RAISED = new Vector3f(0.45F, 1.85F, -0.15F);

    private VivecraftChecks() {
    }

    static boolean runIfRequested(GameTestDriver driver) throws Exception {
        if (!Boolean.getBoolean("celerant_boombox.vr")) {
            return false;
        }
        loadAvatar(driver);
        startVr(driver);
        filmRunsInVr(driver);
        Take take = recordBody(driver);
        playTakeInVr(driver, take);
        filmByHand(driver);
        driver.runOnClient(client -> setVr(false));
        driver.waitForClient("VR off", client -> !vrActive(), 10000);
        driver.waitTicks(20);
        playAndExportWithoutVr(driver, take);
        System.out.println("[Boombox GameTest] Vivecraft checks passed");
        return true;
    }

    /** The timeline runs, pose keys beat the live body only while they last, and the desktop shows the film camera. */
    private static void filmRunsInVr(GameTestDriver driver) throws Exception {
        AtomicInteger synced = new AtomicInteger();
        AtomicReference<float[]> live = new AtomicReference<>();
        CinematicController controller = BoomboxClient.controller();
        driver.runOnClient(client -> {
            controller.newProject("gt_vr");
            Vec3 base = client.player.position();
            addCamera(controller, 0.0, base.add(0.0, 1.4, -3.0), 0.0F, 41.0F);
            addCamera(controller, 60.0, base.add(0.0, 1.4, -3.0), 0.0F, 41.0F);
            controller.project().addPoseKey(PoseKeyframe.ofPreset(1.5, "wave", 1.0F, 1.5, 0.0, 0.0));
            controller.project().addHit(new HitKeyframe(0.0, HitKeyframe.Kind.INVERT, 1.0F, 10.0));
            live.set(bone("rightUpperArm"));
            controller.setFrameListener(time -> synced.incrementAndGet());
            controller.startPlayback();
            require(message(() -> controller.startExport(10)).contains("Turn VR off"), "VR must block the export");
        });
        driver.waitForClient("film time", client -> controller.activeTime() > 0.8, 10000);
        driver.runOnClient(client -> {
            require(synced.get() > 10, "the timeline must run in VR, synced " + synced.get());
            require(same(live.get(), bone("rightUpperArm")), "without a pose key the live body must stay");
            Object camera = field(vivecraft(), "cameraTracker");
            Vec3 at = (Vec3) call(camera, "getPosition");
            require((Boolean) call(camera, "isVisible"), "the film camera must be out");
            require(at.closerThan(controller.cameraSample().position(), 0.01), "the film camera must be in place: " + at);
            require(setting("handCameraFov").equals(41.0F), "the film camera must zoom");
            require(setting("displayMirrorUseScreenshotCamera").equals(true), "the desktop must show the film");
            require(client.options.getCameraType() == CameraType.FIRST_PERSON, "performers must keep their own view");
        });
        int[] film = sky(driver, "film", true);
        int[] eye = sky(driver, "eye", false);
        require(eye[2] > eye[0], "a hit must not reach the headset: " + Arrays.toString(eye));
        require(film[0] + film[1] + film[2] < 60, "a hit must turn the film sky black: " + Arrays.toString(film));
        driver.waitForClient("pose key", client -> controller.activeTime() > 2.0, 10000);
        driver.runOnClient(client -> {
            require(CelerantBridge.hasPose() && CelerantBridge.trackingPose() == null, "the pose key must be on");
            require(!same(live.get(), bone("rightUpperArm")), "the pose key must beat the live body");
        });
        driver.waitForClient("after the pose key", client -> controller.activeTime() > 3.4, 10000);
        driver.runOnClient(client -> {
            require(same(live.get(), bone("rightUpperArm")), "the live body must come back after the pose key");
            controller.setFrameListener(null);
            controller.stopAnything(client);
            require(!(Boolean) call(field(vivecraft(), "cameraTracker"), "isVisible"), "the camera must be put away");
            require(setting("handCameraFov").equals(70.0F), "the zoom must be restored");
            require(setting("displayMirrorUseScreenshotCamera").equals(false), "the desktop view must be restored");
        });
    }

    private static Take recordBody(GameTestDriver driver) throws Exception {
        CinematicController controller = BoomboxClient.controller();
        AtomicReference<Vec3> from = new AtomicReference<>();
        driver.waitForClient("live body", client -> CelerantBridge.trackingPose() != null, 10000);
        driver.runOnClient(client -> {
            controller.newProject("gt_take");
            from.set(client.player.position());
            controller.recordTake("gt_body", 0.5, 1.0);
            require(message(controller::startPlayback).contains("Already playing"), "a recording must block playback");
        });
        driver.waitForClient("recording", client -> controller.activeTime() > 0.7, 10000);
        for (int step = 0; step < 10; step++) {
            driver.runOnClient(client -> client.player.setPos(client.player.position().add(0.2, 0.0, 0.0)));
            driver.waitTicks(1);
        }
        driver.runOnClient(client -> moveHand(HAND_RAISED));
        driver.waitTicks(30);
        AtomicReference<Take> recorded = new AtomicReference<>();
        driver.runOnClient(client -> {
            System.out.println("[Boombox GameTest] " + controller.stopTake());
            var cue = controller.project().takes().get(0);
            require(cue.start() == 0.5 && cue.duration() > 1.5, "the take must start where it was asked to: " + cue);
            Take take = io.github.singlerr.boombox.cinematic.TakeStore.load(client.gameDirectory.toPath(), cue.name());
            recorded.set(take);
            Take.Frame last = take.sample(take.duration());
            require(Math.abs(take.sample(0.0).x() - from.get().x) < 0.3, "the take must begin where the player stood");
            require(Math.abs(last.x() - client.player.getX()) < 0.05, "the take must follow the player");
            double rate = take.frames().length / take.duration();
            System.out.printf("[Boombox GameTest] take: %d frames, %.1f per second, %d bones, %d bytes%n",
                    take.frames().length, rate, take.bones().size(), Files.size(client.gameDirectory.toPath()
                            .resolve("boombox/takes/" + cue.name() + ".json")));
            require(rate < 61.0, "a take must not take more than 60 frames per second");
            require(CelerantBridge.trackingPose() == null || controller.shownTake() == null, "nothing may stay on");
        });
        return recorded.get();
    }

    /** The take plays where it was recorded, while the player stands somewhere else with the hand down. */
    private static void playTakeInVr(GameTestDriver driver, Take take) throws Exception {
        CinematicController controller = BoomboxClient.controller();
        AtomicReference<float[]> raised = new AtomicReference<>();
        driver.runOnClient(client -> raised.set(bone("rightUpperArm")));
        driver.runOnClient(client -> {
            moveHand(new Vector3f(0.3F, 1.25F, -0.5F));
            client.player.setPos(client.player.position().add(3.0, 0.0, 3.0));
        });
        driver.waitTicks(15);
        driver.runOnClient(client -> {
            require(!same(raised.get(), bone("rightUpperArm")), "the hand must be down again");
            Take.Frame last = take.sample(take.duration());
            Vec3 at = new Vec3(last.x(), last.y() + 1.2, last.z() - 3.0);
            addCamera(controller, 0.0, at, 0.0F, 60.0F);
            addCamera(controller, 20.0, at, 0.0F, 60.0F);
            controller.startPlayback();
        });
        double nearEnd = 0.5 + take.duration() - 0.4;
        driver.waitForClient("end of the take", client -> controller.activeTime() > nearEnd, 20000);
        driver.runOnClient(client -> {
            standsInTake(client, controller);
            require(same(raised.get(), bone("rightUpperArm")), "the avatar must raise the hand like the take: "
                    + Arrays.toString(raised.get()) + " " + Arrays.toString(bone("rightUpperArm")));
        });
        sky(driver, "take-film", true);
        sky(driver, "take-eye", false);
        driver.waitForClient("after the take", client -> controller.activeTime() > 0.5 + take.duration() + 0.3, 10000);
        driver.runOnClient(client -> {
            require(controller.shownTake() == null, "the take must end");
            require(CelerantBridge.trackingPose() != null, "the live body must come back after the take");
            require(!same(raised.get(), bone("rightUpperArm")), "the hand must be down after the take");
            controller.stopAnything(client);
        });
    }

    private static void filmByHand(GameTestDriver driver) throws Exception {
        CinematicController controller = BoomboxClient.controller();
        driver.runOnClient(client -> controller.recordCamera(1.0, 0.5, 0.2));
        driver.waitForClient("filming", client -> controller.activeTime() > 1.5, 10000);
        for (int step = 0; step < 20; step++) {
            float height = 1.25F + step * 0.03F;
            driver.runOnClient(client -> moveHand(new Vector3f(0.3F, height, -0.5F)));
            driver.waitTicks(1);
        }
        driver.waitTicks(10);
        driver.runOnClient(client -> {
            require((Boolean) call(field(vivecraft(), "cameraTracker"), "isVisible"), "the hand must hold a camera");
            Vec3 hand = (Vec3) call(field(vivecraft(), "cameraTracker"), "getPosition");
            System.out.println("[Boombox GameTest] " + controller.stopTake());
            List<CameraKeyframe> keys = controller.project().requireCamera("main").keys();
            CameraKeyframe first = keys.get(1);
            CameraKeyframe last = keys.get(keys.size() - 2);
            require(keys.size() > 25 && keys.get(0).time() == 0.0 && keys.get(keys.size() - 1).time() == 20.0,
                    "the shot must go between the other keys: " + keys.size());
            require(last.position().closerThan(hand, 0.05), "the shot must end in the hand: " + last + " " + hand);
            require(last.y() - first.y() > 0.4, "the shot must rise with the hand: " + first.y() + " " + last.y());
            require(Math.abs(last.roll()) < 1.0F && Math.abs(last.pitch()) < 1.0F, "the camera must be level: " + last);
            float yaw = (Float) call(field(field(vivecraft(), "vrPlayer"), "vrdata_world_render"), "getBodyYaw");
            require(Math.abs(net.minecraft.util.Mth.wrapDegrees(last.yaw() - yaw)) < 1.0F,
                    "the camera must look where the hand points: " + last.yaw() + " " + yaw);
            require(!(Boolean) call(field(vivecraft(), "cameraTracker"), "isVisible"), "the camera must be put away");
        });
    }

    private static void playAndExportWithoutVr(GameTestDriver driver, Take take) throws Exception {
        CinematicController controller = BoomboxClient.controller();
        driver.runOnClient(client -> {
            require(CelerantBridge.trackingPose() == null, "no live body without VR");
            require(message(() -> controller.recordTake("x", 0.0, 0.0)).contains("VR"), "a body take needs VR");
            require(message(() -> controller.recordCamera(0.0, 0.0, 0.3)).contains("VR"), "a camera take needs VR");
            controller.project().requireCamera("main").clear();
            Take.Frame last = take.sample(take.duration());
            Vec3 at = new Vec3(last.x(), last.y() + 1.2, last.z() - 3.0);
            addCamera(controller, 0.0, at, 0.0F, 60.0F);
            addCamera(controller, 0.5 + take.duration() + 0.5, at, 0.0F, 60.0F);
            controller.startPlayback();
        });
        driver.waitForClient("take", client -> controller.activeTime() > 0.5 + take.duration() - 0.4, 20000);
        driver.runOnClient(client -> standsInTake(client, controller));
        driver.waitForClient("after the take", client -> controller.activeTime() == null
                || controller.activeTime() > 0.5 + take.duration() + 0.1, 10000);
        driver.runOnClient(client -> require(CelerantBridge.trackingPose() == null && controller.shownTake() == null,
                "the take must come off the avatar"));
        driver.waitForClient("end of the film", client -> !controller.isPlaying(), 10000);
        driver.runOnClient(client -> {
            controller.setRenderRange(0.5 + take.duration() - 0.3, 0.5 + take.duration());
            controller.setRenderKeepFrames(true);
            System.out.println("[Boombox GameTest] " + controller.startExport(10));
        });
        driver.waitForClient("export", client -> !controller.isExporting(), 30000);
        driver.runOnClient(client -> {
            require(CelerantBridge.trackingPose() == null && controller.shownTake() == null, "the export must clean up");
            controller.project().addTake(new io.github.singlerr.boombox.cinematic.TakeCue("gt_missing", 0.0, 1.0));
            require(message(controller::startPlayback).contains("Take not found"), "a missing take must be named");
            require(!controller.isPlaying(), "a missing take must not start the film");
        });
        driver.waitTicks(20);
    }

    /** The drawn player stands in the take, not where the real one is. */
    private static void standsInTake(Minecraft client, CinematicController controller) {
        Take.Frame shown = controller.shownTake();
        require(shown != null, "the take must be on");
        EntityRenderState drawn = client.getEntityRenderDispatcher().extractEntity(client.player, 1.0F);
        require(Math.abs(drawn.x - shown.x()) < 0.01 && Math.abs(drawn.z - shown.z()) < 0.01,
                "the avatar must stand in the take: " + drawn.x + " " + drawn.z);
        require(Math.abs(drawn.x - client.player.getX()) > 1.0, "the player must stand somewhere else");
    }

    private static void addCamera(CinematicController controller, double time, Vec3 at, float yaw, float fov) {
        controller.project().addCameraKey(new CameraKeyframe(time, at.x, at.y, at.z, yaw, 0.0F, 0.0F, fov, Easing.LINEAR));
    }

    /** Mean colour near the top of the film camera's picture or of the left eye. Keeps the picture if asked to. */
    private static int[] sky(GameTestDriver driver, String name, boolean camera) throws Exception {
        AtomicReference<int[]> mean = new AtomicReference<>();
        String directory = System.getProperty("celerant_boombox.galleryDir");
        driver.runOnClient(client -> {
            Object renderer = field(vivecraft(), "vrRenderer");
            Object target = camera ? field(renderer, "cameraFramebuffer") : Array.get(field(renderer, "framebufferEye"), 0);
            Screenshot.takeScreenshot((RenderTarget) target, image -> {
                try (image) {
                    int[] sum = new int[3];
                    for (int i = 0; i < 100; i++) {
                        int argb = image.getPixel(image.getWidth() * (i % 10 + 1) / 12, image.getHeight() * (i / 10 + 2) / 60);
                        sum[0] += argb >> 16 & 255;
                        sum[1] += argb >> 8 & 255;
                        sum[2] += argb & 255;
                    }
                    if (directory != null) {
                        Files.createDirectories(Path.of(directory));
                        image.writeToFile(Path.of(directory, name + ".png"));
                    }
                    mean.set(new int[]{sum[0] / 100, sum[1] / 100, sum[2] / 100});
                } catch (IOException exception) {
                    throw new UncheckedIOException(exception);
                }
            });
        });
        driver.waitForClient("picture " + name, client -> mean.get() != null, 10000);
        return mean.get();
    }

    private static void moveHand(Vector3f offset) throws ReflectiveOperationException {
        Object device = field(vivecraft(), "vr");
        int right = Class.forName("org.vivecraft.client_vr.provider.MCVR").getField("RIGHT_CONTROLLER").getInt(null);
        ((Vector3f[]) field(device, "deviceOffsets"))[right].set(offset);
    }

    private static Object setting(String name) {
        return field(field(vivecraft(), "vrSettings"), name);
    }

    private static Object call(Object owner, String method) throws ReflectiveOperationException {
        return owner.getClass().getMethod(method).invoke(owner);
    }

    /** The same rotation, whatever its sign. */
    private static boolean same(float[] a, float[] b) {
        float dot = 0.0F;
        for (int i = 0; i < 4; i++) {
            dot += a[i] * b[i];
        }
        return Math.abs(dot) > 0.9995F;
    }

    private static String message(Runnable refused) {
        try {
            refused.run();
        } catch (RuntimeException exception) {
            return String.valueOf(exception.getMessage());
        }
        return "";
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    // ---- fixtures ----

    private static void loadAvatar(GameTestDriver driver) throws Exception {
        Path target = driver.gameDirectory().resolve("celerant/models/minimal.vrm");
        Files.createDirectories(target.getParent());
        Files.copy(Path.of(System.getProperty("celerant_boombox.celerantFixture")), target,
                StandardCopyOption.REPLACE_EXISTING);
        driver.runOnClient(client -> CelerantBridge.loadAvatar("minimal.vrm", client.player.getX(),
                client.player.getY(), client.player.getZ()));
        driver.waitForClient("avatar loaded", client -> CelerantBridge.readAvatar()
                .map(info -> info.path() != null && info.path().endsWith("minimal.vrm")).orElse(false), 30000);
        driver.runOnClient(client -> CelerantBridge.setAvatarEnabled(true));
    }

    private static void startVr(GameTestDriver driver) throws Exception {
        driver.runOnClient(client -> {
            client.options.pauseOnLostFocus = false;
            Object settings = field(vivecraft(), "vrSettings");
            Field provider = settings.getClass().getField("stereoProviderPluginID");
            for (Object value : provider.getType().getEnumConstants()) {
                if (value.toString().equals("NULLVR")) {
                    provider.set(settings, value);
                }
            }
            settings.getClass().getField("disableGarbageCollectorMessage").setBoolean(settings, true);
            setVr(true);
        });
        driver.waitForClient("Vivecraft null driver running", client -> vrActive(), 30000);
        driver.runOnClient(client -> client.gui.setScreen(null));
        driver.waitForClient("live VR pose on the avatar",
                client -> field(runtime(), "trackingPose") != null, 10000);
        driver.waitTicks(10);
    }

    private static void setVr(boolean on) throws ReflectiveOperationException {
        Class.forName("org.vivecraft.client_vr.VRState").getField("VR_ENABLED").setBoolean(null, on);
        Object settings = field(vivecraft(), "vrSettings");
        settings.getClass().getField("vrEnabled").setBoolean(settings, on);
    }

    private static boolean vrActive() {
        try {
            return Class.forName("org.vivecraft.client_vr.VRState").getField("VR_RUNNING").getBoolean(null);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static Object vivecraft() {
        try {
            return Class.forName("org.vivecraft.client_vr.ClientDataHolderVR").getMethod("getInstance").invoke(null);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static Object runtime() {
        try {
            return Class.forName("io.github.westernbear.celerant.client.VrmRuntime").getMethod("getInstance").invoke(null);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    /** The rotation the avatar was last drawn with. */
    private static float[] bone(String name) throws ReflectiveOperationException {
        Method method = runtime().getClass().getDeclaredMethod("debugBoneRotation", String.class);
        method.setAccessible(true);
        return (float[]) method.invoke(runtime(), name);
    }

    private static Object field(Object owner, String name) {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(owner);
            } catch (NoSuchFieldException exception) {
                // Look in the superclass.
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            }
        }
        throw new AssertionError(owner.getClass() + " has no field " + name);
    }
}
