package io.github.singlerr.boombox.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CameraPath;
import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.Take;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Collects the live VR body, or the camera in the player's hand, while the timeline runs. */
final class TakeRecorder {
    private static final double STEP = 1.0 / 60.0;

    /** The take to write, or the camera that gets the keys. */
    final String name;
    final boolean camera;
    final double start;
    /** When the count-in ends and the film passes {@link #start}. */
    final long startNanos;
    private final double smoothing;
    private final List<Double> times = new ArrayList<>();
    private final List<Take.Frame> body = new ArrayList<>();
    private final List<CameraSample> shot = new ArrayList<>();
    private double due;
    private int shownCount = -1;

    TakeRecorder(String name, boolean camera, double start, double countIn, double smoothing) {
        this.name = name;
        this.camera = camera;
        this.start = start;
        this.startNanos = System.nanoTime() + (long) (countIn * 1e9);
        this.smoothing = smoothing;
    }

    int size() {
        return times.size();
    }

    boolean full() {
        return size() >= Take.MAX_FRAMES;
    }

    /** Runs once per picture with the film time. {@code held} is the handheld camera of a camera take. */
    void sample(Minecraft client, double filmTime, CameraSample held) {
        long left = startNanos - System.nanoTime();
        countIn(client, left <= 0L ? 0 : (int) Math.ceil(left / 1e9));
        double time = Math.max(0.0, filmTime - start);
        if (left > 0L || time + 1e-4 < due || full()) {
            return;
        }
        if (camera) {
            if (held == null) {
                return;
            }
            shot.add(held);
        } else {
            Map<String, float[]> pose = CelerantBridge.trackingPose();
            if (pose == null) {
                return;
            }
            // The same place and turn that Celerant VR solves the pose against.
            LocalPlayer player = client.player;
            float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            Vec3 at = player.getPosition(partial);
            body.add(new Take.Frame(at.x, at.y, at.z, Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot),
                    CelerantBridge.trackingHips(), pose));
        }
        times.add(time);
        due = Math.max(due, time - STEP) + STEP;
    }

    Take take() {
        return Take.of(times(0.0), body);
    }

    List<CameraKeyframe> cameraKeys(int maxKeys) {
        return CameraPath.keys(times(start), shot, smoothing, maxKeys);
    }

    private double[] times(double offset) {
        return times.stream().mapToDouble(time -> time + offset).toArray();
    }

    private void countIn(Minecraft client, int seconds) {
        if (seconds == shownCount) {
            return;
        }
        shownCount = seconds;
        client.gui.hud.setOverlayMessage(Component.literal(seconds > 0 ? "● " + seconds : "● REC"), false);
        VivecraftBridge.pulse();
        if (seconds > 0) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, 1.0F));
        }
    }
}
