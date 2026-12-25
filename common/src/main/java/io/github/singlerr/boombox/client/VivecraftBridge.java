package io.github.singlerr.boombox.client;

import java.util.function.Supplier;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.client.data.RenderPass;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.client_vr.ClientDataHolderVR;

import io.github.singlerr.boombox.CelerantBoombox;
import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Optional link to Vivecraft. Its handheld camera is the film camera in VR: Boombox moves it to show a film on the
 * desktop while the headset stays with the performer, and the performer moves it to film by hand.
 *
 * <p>The handheld camera is no part of Vivecraft's API, so a version that changed it only costs these features.</p>
 */
public final class VivecraftBridge {
    private static boolean present;
    private static boolean warned;
    /** Gives the handheld camera back the way the player left it. Null while Boombox does not use it. */
    private static Runnable restore;
    private static boolean cameraInHand;

    private VivecraftBridge() {
    }

    static void setPresent(boolean value) {
        present = value;
    }

    /** True while the game is drawn for a headset. */
    public static boolean active() {
        return call(Vr::active, false);
    }

    /** True while a picture is drawn that the player sees in the headset, and not the one of the film camera. */
    static boolean drawsHeadset() {
        return call(Vr::drawsHeadset, false);
    }

    /** Shows the film camera on the desktop. */
    static void showFilm(CameraSample film) {
        call(() -> Vr.showFilm(film), null);
    }

    /** Where the player holds the camera. Without a camera out, the main hand gets one. */
    static CameraSample handheldCamera() {
        return call(Vr::handheldCamera, null);
    }

    static void releaseCamera() {
        Runnable action = restore;
        restore = null;
        if (action != null) {
            action.run();
        }
    }

    static void pulse() {
        call(() -> {
            VRClientAPI.instance().triggerHapticPulse(VRBodyPart.MAIN_HAND, 0.1F);
            return null;
        }, null);
    }

    private static <T> T call(Supplier<T> action, T fallback) {
        if (!present) {
            return fallback;
        }
        try {
            return action.get();
        } catch (LinkageError | RuntimeException failure) {
            if (!warned) {
                warned = true;
                CelerantBoombox.LOGGER.warn("[Boombox] This Vivecraft version does not work with the VR features", failure);
            }
            return fallback;
        }
    }

    /** Everything that needs Vivecraft's classes, so that the bridge itself loads without them. */
    private static final class Vr {
        static boolean active() {
            return VRClientAPI.instance().isVRActive();
        }

        static boolean drawsHeadset() {
            return active() && ClientDataHolderVR.getInstance().currentPass != RenderPass.CAMERA;
        }

        static Void showFilm(CameraSample film) {
            takeCamera();
            var vr = ClientDataHolderVR.getInstance();
            var camera = vr.cameraTracker;
            camera.setPosition(film.position());
            camera.setRotation(new Quaternionf().rotationYXZ(Mth.PI - film.yaw() * Mth.DEG_TO_RAD,
                    -film.pitch() * Mth.DEG_TO_RAD, film.roll() * Mth.DEG_TO_RAD));
            vr.vrSettings.handCameraFov = film.fov();
            // Vivecraft puts a camera away that is further off than this.
            Minecraft client = Minecraft.getInstance();
            double reach = client.options.getEffectiveRenderDistance() * 12 - 4;
            if (!camera.isVisible() && film.position().closerThan(client.player.position(), reach)) {
                camera.toggleVisibility();
            }
            return null;
        }

        static CameraSample handheldCamera() {
            takeCamera();
            var vr = ClientDataHolderVR.getInstance();
            var camera = vr.cameraTracker;
            var pose = VRClientAPI.instance().getWorldRenderPose();
            if (cameraInHand && pose != null) {
                camera.setPosition(pose.getMainHand().getPos());
                camera.setRotation(new Quaternionf(pose.getMainHand().getRotation()));
                if (!camera.isVisible()) {
                    camera.toggleVisibility();
                }
            }
            Vec3 position = camera.getPosition();
            Vector3f angles = camera.getRotation().getEulerAnglesYXZ(new Vector3f());
            return new CameraSample(position.x, position.y, position.z,
                    CinematicProject.wrapDegrees(180.0F - angles.y * Mth.RAD_TO_DEG), -angles.x * Mth.RAD_TO_DEG,
                    angles.z * Mth.RAD_TO_DEG, Mth.clamp(vr.vrSettings.handCameraFov, 1.0F, 179.0F));
        }

        private static void takeCamera() {
            if (restore != null) {
                return;
            }
            var vr = ClientDataHolderVR.getInstance();
            var camera = vr.cameraTracker;
            boolean visible = camera.isVisible();
            boolean onDesktop = vr.vrSettings.displayMirrorUseScreenshotCamera;
            float fov = vr.vrSettings.handCameraFov;
            Vec3 position = camera.getPosition();
            Quaternionf rotation = new Quaternionf(camera.getRotation());
            restore = () -> {
                camera.setPosition(position);
                camera.setRotation(rotation);
                if (camera.isVisible() != visible) {
                    camera.toggleVisibility();
                }
                vr.vrSettings.handCameraFov = fov;
                vr.vrSettings.displayMirrorUseScreenshotCamera = onDesktop;
            };
            cameraInHand = !visible;
            vr.vrSettings.displayMirrorUseScreenshotCamera = true;
        }
    }
}
