package io.github.singlerr.boombox.gametest;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import io.github.singlerr.boombox.cinematic.AudioTrack;
import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.ExpressionKeyframe;
import io.github.singlerr.boombox.cinematic.FocusKeyframe;
import io.github.singlerr.boombox.cinematic.HitKeyframe;
import io.github.singlerr.boombox.cinematic.PoseKeyframe;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import io.github.singlerr.boombox.cinematic.RenderSettings;
import io.github.singlerr.boombox.cinematic.SpeedKeyframe;
import io.github.singlerr.boombox.cinematic.SubtitleCue;
import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.CelerantBridge;
import io.github.singlerr.boombox.client.CinematicController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Reproducible production of "Night Shift", the phonk film of the README. It runs instead of the test suite when
 * {@code -Dcelerant_boombox.mvProject=night_shift} and {@code -Dcelerant_boombox.mvDir=<dir>} are given.
 *
 * <p>The film is one function of time: {@link #frameAt} says where the camera, the driver and the car are. The camera
 * and the poses are baked into a normal Boombox project; the frame listener moves the car and the player.
 */
final class NightShiftCapture {
    private static final String PROJECT = "night_shift";
    /** 128.571 BPM: exactly 14 pictures per beat at 30 fps. */
    static final double BEAT = 14.0 / 30.0;
    private static final double DURATION = 118.0 * BEAT;
    private static final double POSE_RATE = 60.0;
    private static final double CAMERA_RATE = 120.0;
    private static final double TAU = Math.PI * 2.0;
    /** Takes pictures of the timeline instead of rendering the film. */
    private static final boolean EDITOR = System.getenv("BOOMBOX_MV_EDITOR") != null;
    private static final String AVATAR = "avatarsample_d_darkness.vrm";

    /** How fast the world runs, by beat. */
    private static final double[][] SPEED = {
        {0, 0.8}, {15.9, 0.8}, {16, 1}, {34, 1}, {34.01, 1.7}, {35, 1.5}, {35.6, 0.35}, {36.8, 0.35}, {37.4, 1.6}, {38, 1.6},
        {38.01, 1}, {48, 1}, {49.5, 1.5}, {50, 0.3}, {50.9, 0.3}, {51.4, 1.6}, {52, 1.3}, {52.01, 1}, {64, 1}, {64.35, 0.03},
        {69.6, 0.03}, {70, 0.55}, {78, 0.55}, {79, 1}, {84, 1}, {88, 1}, {88.7, 1.4}, {89, 0.25}, {89.6, 0.25}, {90, 1.2},
        {90.01, 1}, {112, 1}, {113.2, 1}, {114, 0.35}, {118, 0.35}};

    /** One pose of a take: {@code b} are bone rotations, {@code h} is the way of the hips. */
    record Pose(Map<String, float[]> b, float[] h) {
    }

    /** Everything in the picture at one moment. */
    static final class Frame {
        double camX;
        double camY;
        double camZ;
        double lookX;
        double lookY;
        double lookZ;
        double fov = 50.0;
        double roll;
        double blur;
        double shake = 0.012;

        boolean car;
        double carX;
        double carZ;
        double carYaw;
        double carRoll;
        double carPitch;
        /** -1 is full left, 1 full right. */
        double steer;
        double spin;
        /** 0 has the lamps folded away, 1 has them up and lit. */
        double lamps = 1.0;
        boolean dark;
        int smoke;
        boolean flames;

        boolean actor;
        double x;
        double z;
        double yaw;
        String take;
        double clip;

        void look(double px, double py, double pz, double tx, double ty, double tz, double newFov, double newRoll) {
            camX = px;
            camY = py;
            camZ = pz;
            lookX = tx;
            lookY = ty;
            lookZ = tz;
            fov = newFov;
            roll = newRoll;
        }

        void park(double px, double pz, double yawDegrees) {
            car = true;
            carX = px;
            carZ = pz;
            carYaw = Math.toRadians(yawDegrees);
        }

        /** Drives along {@code yawDegrees}; {@code slip} turns the nose out of the way of travel. */
        void drive(double px, double pz, double yawDegrees, double slip, double metres) {
            park(px, pz, yawDegrees + slip);
            spin = metres / 0.33;
            steer = Mth.clamp(-slip / 38.0, -1.0, 1.0);
            carRoll = Math.toRadians(-Mth.clamp(slip / 9.0, -4.0, 4.0));
        }

        /** Slides around a centre; {@code way} 1 turns right, -1 left. */
        void circle(double cx, double cz, double radius, double metres, double startDegrees, int way, double slip) {
            double phi = Math.toRadians(startDegrees) + way * metres / radius;
            double heading = Math.toDegrees(Math.atan2(way * Math.sin(phi), way * Math.cos(phi)));
            drive(cx + radius * Math.cos(phi), cz + radius * Math.sin(phi), heading, way * slip, metres * 1.6);
        }

        /** Left, up and forward of the car, in metres, to a place in the world. */
        Vector3d local(double left, double up, double ahead) {
            return new Vector3d(carX + left * Math.cos(carYaw) - ahead * Math.sin(carYaw), up,
                carZ + left * Math.sin(carYaw) + ahead * Math.cos(carYaw));
        }

        /** A camera bolted to the car. */
        void mount(double px, double py, double pz, double tx, double ty, double tz, double newFov, double newRoll) {
            Vector3d eye = local(px, py, pz);
            Vector3d target = local(tx, ty, tz);
            look(eye.x, eye.y, eye.z, target.x, target.y, target.z, newFov, newRoll);
        }

        /** Seats the avatar behind the wheel. */
        void driver() {
            Vector3d seat = local(-0.42, 0.0, -0.28);
            actor = true;
            x = seat.x;
            z = seat.z;
            yaw = carYaw;
            take = "drive";
            clip = (steer + 1.0) * 10.0 / 30.0;
        }

        /** Plays a take whose first pose stands at the given place. */
        void act(String name, double from, double seconds, double px, double pz, double yawDegrees) {
            actor = true;
            take = name;
            clip = from + seconds;
            yaw = Math.toRadians(yawDegrees);
            float[] start = poseAt(name, from).h();
            float[] now = poseAt(name, clip).h();
            double ahead = start[2] - now[2];
            double left = start[0] - now[0];
            x = px + left * Math.cos(yaw) - ahead * Math.sin(yaw);
            z = pz + left * Math.sin(yaw) + ahead * Math.cos(yaw);
        }

        /** Where the face is, smoothed so that a camera can hold on to it. */
        Vector3d face() {
            Vector3d sum = new Vector3d();
            int count = 0;
            for (int step = -4; step <= 4; step++) {
                Vector3f head = headOf(poseAt(take, clip + (take.equals("drive") ? 0.0 : step * 0.06)));
                sum.add(head.x, head.y, head.z);
                count++;
            }
            sum.div(count);
            // The avatar looks along -z.
            return new Vector3d(x - sum.x * Math.cos(yaw) + sum.z * Math.sin(yaw), sum.y,
                z - sum.x * Math.sin(yaw) - sum.z * Math.cos(yaw));
        }

        /** Looks at the face from {@code angle} degrees beside its front. */
        void portrait(double angle, double distance, double rise, double newFov, double newRoll) {
            Vector3d face = face();
            double a = yaw + Math.toRadians(angle);
            look(face.x - Math.sin(a) * distance, face.y + rise, face.z + Math.cos(a) * distance,
                face.x, face.y, face.z, newFov, newRoll);
            blur = 2.0;
        }

        /** Circles a place in the world. */
        void orbit(double cx, double cy, double cz, double angle, double distance, double height, double newFov,
                double newRoll) {
            double a = Math.toRadians(angle);
            look(cx - Math.sin(a) * distance, height, cz + Math.cos(a) * distance, cx, cy, cz, newFov, newRoll);
        }
    }

    /** @param s seconds of world time since the shot began, {@code u} its progress from 0 to 1 */
    @FunctionalInterface
    private interface Action {
        void set(Frame f, double s, double u);
    }

    private record Shot(double start, double end, Action action) {
    }

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static Map<String, List<Pose>> moves = Map.of();
    private static Map<String, float[]> skeleton = Map.of();
    /** An upright picture needs a wider lens to keep the car in it. */
    private static double lens = 1.0;

    private NightShiftCapture() {
    }

    // ---- the film ----

    private static void shot(double beats, Action action) {
        double start = SHOTS.isEmpty() ? 0.0 : SHOTS.get(SHOTS.size() - 1).end();
        SHOTS.add(new Shot(start, start + beats, action));
    }

    private static double ease(double u) {
        double v = Mth.clamp(u, 0.0, 1.0);
        return v * v * (3.0 - 2.0 * v);
    }

    private static double mix(double a, double b, double u) {
        return a + (b - a) * u;
    }

    private static void black(Frame f) {
        f.look(0.5, NightShiftStage.BLACK_ROOM, 0.5, 0.5, NightShiftStage.BLACK_ROOM, 3.0, 50.0, 0.0);
        f.shake = 0.0;
    }

    /** Cameras for half-beat cuts on a sliding car. */
    private static void detail(Frame f, int index, double u) {
        switch (Math.floorMod(index, 8)) {
            case 0 -> f.mount(2.0, 0.32, -2.5, 0.8, 0.35, -1.3, 48.0, 6.0);
            case 1 -> f.portrait(28.0, 0.62, 0.02, 38.0, -6.0);
            case 2 -> f.mount(1.9, 0.38, 2.4, 0.86, 0.33, 1.38, 46.0, -5.0);
            case 3 -> f.mount(-0.05, 1.42, -0.62, -0.42, 0.93, 0.2, 58.0, 4.0);
            case 4 -> f.mount(-0.9, 0.72, -3.6, 0.0, 0.62, -2.1, 42.0, 0.0);
            case 5 -> f.portrait(-50.0, 0.7, -0.05, 36.0, 8.0);
            case 6 -> f.mount(0.9, 0.62, 3.6, 0.2, 0.62, 1.9, 44.0, 9.0);
            default -> f.mount(-2.6, 0.5, 0.6 + u * 0.4, 0.0, 0.8, 0.0, 60.0, -8.0);
        }
    }

    private static void script() {
        SHOTS.clear();
        // Bars 1-4: rain, boots, a silhouette, eyes.
        shot(4, (f, s, u) -> {
            f.park(2.6, 5.0, 205);
            f.dark = true;
            f.lamps = 0.0;
            f.look(-4.0 + 1.6 * u, 0.32, -33.0 + 5.0 * u, 0.5, 13.0, 40.0, 50.0, 0.0);
        });
        shot(4, (f, s, u) -> {
            f.act("strut", 0.3, s, -1.0, -13.0, 0);
            f.look(-1.0 + 0.95, 0.16, -13.0 + 1.0 * s + 1.35, -1.0, 0.3, -13.0 + 1.0 * s, 46.0, -3.0);
            f.blur = 1.5;
        });
        shot(4, (f, s, u) -> {
            f.park(1.7, 2.0, 200);
            f.dark = true;
            f.lamps = 0.0;
            f.act("strut", 1.9, s, -0.4, -7.5, 0);
            f.look(-1.5, 0.85, -11.4 + 0.75 * s, 0.4, 1.9, 6.0, 44.0, 0.0);
        });
        shot(4, (f, s, u) -> {
            f.act("lean", 0.6, s, 0.0, -2.0, 180);
            f.portrait(mix(24.0, 8.0, ease(u)), mix(0.95, 0.62, ease(u)), 0.0, 32.0, 0.0);
        });
        // Bars 5-8: the car wakes up.
        shot(2, (f, s, u) -> {
            f.park(0.0, 0.0, 180);
            f.lamps = ease((s - 0.28) / 0.3);
            f.dark = s < 0.3;
            f.mount(1.5 - 0.15 * u, 0.62, 3.9 - 0.4 * u, 0.25, 0.72, 1.8, 42.0, 4.0);
        });
        shot(2, (f, s, u) -> {
            f.park(0.0, 0.0, 180);
            f.dark = s < 0.22;
            f.mount(-1.5 + 0.3 * u, 0.85, -4.1 + 0.35 * u, 0.0, 0.66, -2.2, 42.0, -4.0);
        });
        shot(2, (f, s, u) -> {
            f.park(0.0, 0.0, 180);
            f.steer = 0.7 * Math.sin(s * 5.0);
            f.driver();
            f.mount(0.05, 1.45, -0.72, -0.42, 0.92, 0.3, 56.0, 3.0);
        });
        shot(2, (f, s, u) -> {
            f.park(0.02 * Math.sin(s * 60.0), 0.0, 180);
            f.spin = s * 90.0;
            f.smoke = 4;
            f.driver();
            f.mount(2.1, 0.3, -2.9, 0.7, 0.42, -1.3, 46.0, 5.0);
            f.shake = 0.03;
        });
        shot(1, (f, s, u) -> {
            f.park(0.0, 0.0, 180);
            f.driver();
            f.portrait(20.0, 0.56 - 0.05 * u, 0.0, 34.0, -5.0);
        });
        shot(1, (f, s, u) -> {
            f.park(0.0, 0.0, 180);
            f.mount(0.95, 0.9, 3.0 - 0.3 * u, 0.55, 0.84, 2.0, 34.0, 6.0);
        });
        shot(1, (f, s, u) -> {
            f.park(0.0, 0.0, 180);
            f.steer = -Math.min(1.0, s * 5.0);
            f.mount(1.95, 0.36, 2.5, 0.86, 0.34, 1.38, 44.0, -6.0);
        });
        shot(1, (f, s, u) -> f.look(-7.0, 1.0, 24.0 + 2.0 * u, 1.0, 26.0, 49.0, 62.0, 12.0));
        shot(3, (f, s, u) -> {
            double z = 34.0 - 14.0 * s * s;
            f.drive(0.6 * Math.sin(z * 0.2), z, 180, 0, 7.0 * s + 14.0 * s * s);
            f.smoke = s < 0.8 ? 5 : 2;
            f.driver();
            f.look(1.3, 0.34, -3.0, f.carX, 0.7, f.carZ, mix(30.0, 58.0, u * u), 0.0);
            f.shake = 0.012 + 0.03 * u;
        });
        shot(1, (f, s, u) -> black(f));
        // Bars 9-16: the first drop.
        shot(2, (f, s, u) -> {
            double z = 24.0 - 38.0 * s;
            f.drive(2.0 * Math.cos(z * 0.11), z, 180, 30, 38.0 * s);
            f.smoke = 6;
            f.driver();
            double lag = z + 1.2;
            f.look(-3.4, 0.5, 1.0, f.carX, 0.75, lag, 66.0, 6.0);
            f.shake = 0.03;
        });
        shot(4, (f, s, u) -> {
            f.circle(0.0, 0.0, 6.6, 13.5 * s, 30, 1, 34);
            f.smoke = 7;
            f.driver();
            f.look(0.01, mix(19.0, 13.5, ease(u)), 0.0, 0.0, 0.0, 0.0, 56.0, mix(-30.0, 75.0, u));
        });
        shot(2, (f, s, u) -> {
            double z = -34.0 + 27.0 * s;
            f.drive(3.0 * Math.sin(z * 0.19), z, 0, -24.0 * Math.cos(z * 0.19), 27.0 * s);
            f.smoke = 4;
            f.driver();
            f.look(f.carX * 0.5 + 0.4, 0.95, z - 5.6, f.carX, 1.25, z + 3.0, 78.0, -4.0 * Math.cos(z * 0.19));
            f.shake = 0.035;
        });
        shot(2, (f, s, u) -> {
            f.circle(0.0, 0.0, 9.0, 15.0 * s, 200, -1, 30);
            f.smoke = 4;
            f.driver();
            f.portrait(24.0, 0.78, 0.0, 44.0, 5.0);
            f.shake = 0.02;
        });
        shot(2, (f, s, u) -> {
            double z = 22.0 - 25.0 * s;
            f.drive(2.6 * Math.sin(z * 0.17), z, 180, 34, 25.0 * s);
            f.smoke = 5;
            f.driver();
            f.look(f.carX * 0.4 - 1.8, 0.36, z - 4.9, f.carX, 0.72, z, 64.0, 7.0);
            f.shake = 0.03;
        });
        shot(2, (f, s, u) -> {
            double z = 54.0 + 28.0 * s;
            f.drive(1.5, z, 0, 0, 28.0 * s);
            f.driver();
            f.look(-6.4, 1.0, z + 2.2 - 2.0 * u, f.carX, 0.85, z, 64.0, -3.0);
            f.shake = 0.03;
        });
        shot(2, (f, s, u) -> {
            double z = -26.0 + 30.0 * s;
            f.drive(-1.0 + 2.0 * Math.sin(z * 0.15), z, 0, -30, 30.0 * s);
            f.smoke = 6;
            f.driver();
            f.look(-8.5, 7.0, -13.0 + 4.0 * u, f.carX, 0.4, z, 60.0, 20.0);
        });
        shot(4, (f, s, u) -> {
            f.circle(0.0, 0.0, 5.4, 12.5 * s, 90, 1, 38);
            f.smoke = 7;
            f.driver();
            f.look(0.0, 0.95, 0.0, f.carX, 0.8, f.carZ, 72.0, -7.0);
            f.shake = 0.02;
        });
        for (int cut = 0; cut < 4; cut++) {
            int index = new int[] {0, 1, 4, 3}[cut];
            shot(1, (f, s, u) -> {
                f.circle(0.0, 0.0, 9.0, 15.0 * s, 70.0 + index * 80.0, index % 2 == 0 ? 1 : -1, 32);
                f.smoke = 5;
                f.driver();
                detail(f, index, u);
                f.shake = 0.02;
            });
        }
        shot(4, (f, s, u) -> {
            f.circle(0.0, 2.0, 11.0, 17.0 * s, 180, -1, 32);
            f.smoke = 7;
            f.driver();
            double angle = mix(150.0, -40.0, ease(u)) + Math.toDegrees(f.carYaw);
            f.orbit(f.carX, 0.7, f.carZ, angle, 5.6, mix(1.9, 0.5, u), 66.0, mix(6.0, -6.0, u));
            f.shake = 0.03;
        });
        for (int cut = 0; cut < 8; cut++) {
            int index = new int[] {6, 5, 2, 7, 0, 1, 4, 3}[cut];
            shot(0.5, (f, s, u) -> {
                f.circle(0.0, 0.0, 8.0, 15.0 * s, index * 47.0, index % 2 == 0 ? -1 : 1, 34);
                f.smoke = 6;
                f.driver();
                detail(f, index, u);
                f.shake = 0.035;
            });
        }
        // Bars 17-20: the rain stops in the air.
        shot(6, (f, s, u) -> {
            f.park(-3.4, 3.0, 125);
            f.act("kick", KICK_AT - 0.3, s, 0.0, 0.0, 180);
            f.orbit(f.x, 1.0, f.z, 160.0 + 250.0 * ease(u), mix(3.4, 2.3, ease(u)), mix(0.35, 1.5, ease(u)), 52.0,
                mix(-6.0, 6.0, u));
            f.shake = 0.004;
        });
        shot(4, (f, s, u) -> {
            f.park(0.0, 0.0, 145);
            Vector3d stand = f.local(-1.35, 0.0, 0.9);
            f.act("lean", 0.4, s, stand.x, stand.z, 170);
            f.orbit(stand.x + 0.4, 1.05, stand.z + 0.3, mix(196.0, 168.0, u), 3.4, mix(0.4, 0.9, u), 46.0, 0.0);
            f.smoke = 1;
        });
        shot(4, (f, s, u) -> {
            // The take starts with the back to the camera and turns around.
            f.act("glance", GLANCE_AT, s, 0.0, -4.0, 0);
            f.portrait(mix(206.0, 184.0, ease(u)), mix(1.1, 0.5, ease(u)), 0.0, 30.0, mix(-3.0, 0.0, u));
        });
        shot(1, (f, s, u) -> {
            f.act("point", POINT_AT, s, 0.0, -4.0, 180);
            f.portrait(-8.0, 1.35 - 0.25 * u, -0.12, 46.0, 0.0);
        });
        shot(1, (f, s, u) -> black(f));
        // Bars 21-28: the second drop.
        shot(4, (f, s, u) -> {
            f.park(0.0, 2.2, 180);
            f.smoke = 2;
            f.act("dance_a", 1.0, s, 0.0, -3.4, 180);
            f.look(-0.5 + u, 0.3, mix(-8.4, -7.2, u), 0.0, 1.05, -3.4, 50.0, 0.0);
        });
        shot(2, (f, s, u) -> {
            f.park(0.0, 2.2, 180);
            f.act("dance_a", 1.0 + 4 * BEAT, s, 0.0, -3.4, 180);
            f.orbit(0.0, 1.05, -3.4, mix(130.0, 210.0, u), 2.6, 1.0, 54.0, 7.0);
        });
        shot(2, (f, s, u) -> {
            f.circle(0.0, 0.0, 5.2, 13.0 * s, 0, 1, 36);
            f.smoke = 7;
            f.act("dance_a", 1.0 + 6 * BEAT, s, 0.0, 0.0, 180);
            f.look(0.01, 12.5 - 1.5 * u, 0.0, 0.0, 0.0, 0.0, 58.0, 40.0 * u);
        });
        shot(2, (f, s, u) -> {
            f.park(2.6, 3.4, 200);
            f.act("kick", KICK_AT - 0.45, s, 0.0, 0.0, 180);
            f.look(0.5, 0.32, -3.1, f.x, 1.15, f.z, 60.0, -9.0);
        });
        shot(2, (f, s, u) -> {
            f.park(-2.6, 3.4, 160);
            f.act("point", POINT_AT, s, 0.0, 0.0, 180);
            f.look(0.2, 1.25, mix(-3.0, -2.1, u), f.x, 1.2, f.z, 42.0, 5.0);
        });
        shot(4, (f, s, u) -> {
            f.circle(0.0, 0.0, 7.4, 15.0 * s, 100, -1, 34);
            f.smoke = 6;
            f.act("dance_c", 1.0, s, 0.0, 0.0, 180);
            f.orbit(0.0, 1.0, 0.0, 150.0 + 150.0 * u, 2.9, mix(0.4, 1.1, u), 62.0, mix(-10.0, 8.0, u));
        });
        shot(2, (f, s, u) -> {
            double z = 56.0 + 28.0 * s;
            f.drive(0.8 * Math.sin(z * 0.2), z, 0, 0, 28.0 * s);
            f.driver();
            f.look(f.carX * 0.5, 0.6, z + 4.6 + u, f.carX, 0.9, z, 66.0, 0.0);
            f.shake = 0.035;
        });
        shot(2, (f, s, u) -> {
            double z = 40.0 - 30.0 * s;
            f.drive(2.4 * Math.sin(z * 0.16), z, 180, 26.0 * Math.cos(z * 0.16), 30.0 * s);
            f.smoke = 5;
            f.driver();
            f.look(f.carX * 0.4, 1.5, z + 6.2, f.carX, 1.0, z - 3.0, 76.0, 6.0);
            f.shake = 0.035;
        });
        shot(1, (f, s, u) -> {
            f.circle(0.0, 0.0, 9.0, 15.0 * s, 20, 1, 32);
            f.driver();
            detail(f, 5, u);
        });
        shot(1, (f, s, u) -> {
            f.act("dance_c", 1.0 + 6 * BEAT, s, 0.0, 0.0, 180);
            f.portrait(-25.0, 1.0, -0.25, 48.0, -10.0);
        });
        shot(1, (f, s, u) -> {
            f.circle(0.0, 0.0, 9.0, 15.0 * s, 200, 1, 32);
            f.smoke = 6;
            f.driver();
            detail(f, 0, u);
        });
        shot(1, (f, s, u) -> {
            f.act("dance_b", 1.4, s, 0.0, 0.0, 180);
            f.look(0.7, 0.18, -1.7, f.x, 0.35, f.z, 58.0, 8.0);
        });
        shot(4, (f, s, u) -> {
            f.circle(0.0, 0.0, 6.4, 14.0 * s, 270, 1, 36);
            f.smoke = 7;
            f.act("dance_d", 1.0, s, 0.0, 0.0, 180);
            f.orbit(0.0, 0.9, 0.0, 205.0 - 60.0 * u, mix(11.0, 8.6, u), 0.5, 48.0, 0.0);
        });
        for (int cut = 0; cut < 8; cut++) {
            int index = cut;
            shot(0.5, (f, s, u) -> {
                if (index % 2 == 0) {
                    String name = new String[] {"dance_a", "dance_d", "dance_c", "bang"}[index / 2];
                    f.act(name, 1.5 + index * 0.3, s, 0.0, 0.0, 180);
                    f.portrait(new double[] {-30, 40, 10, -12}[index / 2], new double[] {1.6, 1.1, 2.2, 0.7}[index / 2],
                        new double[] {-0.5, -0.1, -0.8, 0.0}[index / 2], 50.0, index % 4 == 0 ? 9.0 : -9.0);
                } else {
                    f.circle(0.0, 0.0, 8.0, 15.0 * s, index * 60.0, index % 4 == 1 ? -1 : 1, 34);
                    f.smoke = 6;
                    f.driver();
                    detail(f, new int[] {7, 2, 6, 1}[index / 2], u);
                }
                f.shake = 0.03;
            });
        }
        // Bar 29: it stops sideways in front of the camera.
        shot(6, (f, s, u) -> {
            double left = Math.max(0.0, 1.0 - s / 0.95);
            f.drive(0.0 + 17.0 * left * left, 1.0, 90, -65.0 * (1.0 - left), 17.0 * (1.0 - left * left));
            f.carRoll *= left;
            f.steer *= left;
            f.smoke = s < 1.0 ? 8 : 1;
            f.driver();
            f.look(-0.4, 0.36, mix(-7.6, -6.4, ease(u)), 0.0, 2.3, 1.0, 46.0, 0.0);
        });
    }

    /** The best moments of the takes, in seconds. */
    private static final double KICK_AT = 2.6;
    private static final double GLANCE_AT = 2.0;
    private static final double POINT_AT = 0.4;

    static Frame frameAt(double time) {
        double beat = time / BEAT + 1e-7;
        Shot current = SHOTS.get(SHOTS.size() - 1);
        for (Shot shot : SHOTS) {
            if (beat < shot.end()) {
                current = shot;
                break;
            }
        }
        return frameOf(current, time);
    }

    private static Frame frameOf(Shot shot, double time) {
        Frame frame = new Frame();
        double u = Mth.clamp((time / BEAT - shot.start()) / (shot.end() - shot.start()), 0.0, 1.0);
        shot.action().set(frame, Math.max(0.0, worldTime(time) - worldTime(shot.start() * BEAT)), u);
        // A hand on the camera; the car shakes it harder.
        double wobble = frame.shake;
        frame.camX += wobble * (Math.sin(time * 7.3) + 0.6 * Math.sin(time * 17.1 + 1.0));
        frame.camY += wobble * (Math.sin(time * 8.9 + 2.0) + 0.6 * Math.sin(time * 21.7)) * 0.8;
        frame.roll += wobble * 18.0 * Math.sin(time * 6.1 + 0.5);
        return frame;
    }

    /** Seconds the world has lived through when the film has run for {@code time} seconds. */
    static double worldTime(double time) {
        double beat = time / BEAT;
        double passed = 0.0;
        for (int i = 0; i < SPEED.length; i++) {
            double from = SPEED[i][0];
            if (beat <= from) {
                break;
            }
            if (i == SPEED.length - 1) {
                passed += (beat - from) * SPEED[i][1];
                break;
            }
            double to = Math.min(beat, SPEED[i + 1][0]);
            double end = mix(SPEED[i][1], SPEED[i + 1][1], (to - from) / (SPEED[i + 1][0] - from));
            passed += (to - from) * (SPEED[i][1] + end) * 0.5;
        }
        return passed * BEAT;
    }

    // ---- takes ----

    static Pose poseAt(String name, double seconds) {
        List<Pose> take = moves.get(name);
        if (take == null) {
            throw new IllegalStateException("The film needs the take " + name);
        }
        double at = Mth.clamp(seconds * 30.0, 0.0, take.size() - 1.0);
        int first = (int) at;
        Pose a = take.get(first);
        Pose b = take.get(Math.min(first + 1, take.size() - 1));
        float part = (float) (at - first);
        Map<String, float[]> bones = new LinkedHashMap<>();
        a.b().forEach((bone, from) -> bones.put(bone, blend(from, b.b().get(bone), part)));
        return new Pose(bones, blend(a.h(), b.h(), part));
    }

    private static float[] blend(float[] a, float[] b, float part) {
        return new float[] {Mth.lerp(part, a[0], b[0]), Mth.lerp(part, a[1], b[1]), Mth.lerp(part, a[2], b[2])};
    }

    /** The middle of the face in the space of the avatar, without the way of the hips along the ground. */
    private static Vector3f headOf(Pose pose) {
        Matrix3f turn = new Matrix3f();
        Vector3f at = new Vector3f(0.0F, joint("hips")[1] + pose.h()[1], 0.0F);
        String parent = null;
        for (String bone : new String[] {"hips", "spine", "chest", "upperChest", "neck", "head"}) {
            if (!skeleton.containsKey(bone)) {
                continue;
            }
            if (parent != null) {
                float[] a = joint(parent);
                float[] b = joint(bone);
                at.add(turn.transform(new Vector3f(b[0] - a[0], b[1] - a[1], b[2] - a[2])));
            }
            float[] angles = pose.b().getOrDefault(bone, new float[3]);
            turn.rotateX(angles[0]).rotateY(angles[1]).rotateZ(angles[2]);
            parent = bone;
        }
        return at.add(turn.transform(new Vector3f(0.0F, 0.07F, -0.05F)));
    }

    private static float[] joint(String bone) {
        float[] at = skeleton.get(bone);
        if (at == null) {
            throw new IllegalStateException("The avatar has no " + bone);
        }
        return at;
    }

    // ---- project ----

    private static CinematicProject buildProject(double bx, double by, double bz, int width, int height) {
        lens = height > width ? 1.5 : 1.0;
        CinematicProject project = new CinematicProject(PROJECT);
        project.setFps(60.0);
        project.setAudioTrack(new AudioTrack(PROJECT + ".wav", 0.0, 1.0F, DURATION));
        for (double[] key : SPEED) {
            project.addSpeedKey(new SpeedKeyframe(key[0] * BEAT, key[1]));
        }
        for (Shot shot : SHOTS) {
            double start = shot.start() * BEAT;
            double end = Math.min(shot.end() * BEAT, DURATION);
            int first = (int) Math.ceil(start * CAMERA_RATE - 1e-6);
            // The timeline shows one key at each end of a shot; the film has one for every picture.
            for (int i = first; i / CAMERA_RATE < end - 1e-5 && (i == first || !EDITOR); i++) {
                addCamera(project, frameOf(shot, i / CAMERA_RATE), i / CAMERA_RATE, bx, by, bz);
            }
            // The last camera of a shot holds until the cut.
            addCamera(project, frameOf(shot, end - 1e-5), end - 1e-5, bx, by, bz);
            if (EDITOR) {
                project.addShot(new io.github.singlerr.boombox.cinematic.Shot("main", start, end, 0.0, Easing.LINEAR));
            }
            addPoses(project, shot, start, end);
            addFocus(project, shot, start, end);
        }
        addFaces(project);
        if (System.getenv("BOOMBOX_MV_PLAIN") == null) {
            addHits(project);
        }
        project.addSubtitle(new SubtitleCue(113.5 * BEAT, 117.8 * BEAT, "NIGHT SHIFT", SubtitleCue.SubtitlePosition.CENTER,
            new SubtitleCue.SubtitleStyle("Impact", height > width ? 2.9F : 3.6F, 0xFFFFFF, false, true, 60)));
        RenderSettings render = project.renderSettings();
        render.setAspect(width >= height ? RenderSettings.OutputAspect.WIDE_16_9 : RenderSettings.OutputAspect.VERTICAL_9_16);
        render.setSize(width, height);
        render.setFit(RenderSettings.FitMode.CROP);
        render.setSupersample(Integer.getInteger("celerant_boombox.mvSupersample", 1));
        render.setCrf(18);
        render.setPreset("slow");
        render.setGrade(0.0F, 1.08F, 1.2F, 1.2F, 0.1F, 3.0F);
        render.setFade(0.8, 1.2);
        render.setBurnSubtitles(true);
        render.setAntiAliasing(true);
        render.setKeepFrames(false);
        return project;
    }

    private static void addCamera(CinematicProject project, Frame f, double time, double bx, double by, double bz) {
        double dx = f.lookX - f.camX;
        double dy = f.lookY - f.camY;
        double dz = f.lookZ - f.camZ;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(Math.hypot(dx, dz), 1e-4)));
        float fov = (float) Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(f.fov) * 0.5) * lens));
        project.addCameraKey(new CameraKeyframe(time, bx + f.camX, by + f.camY, bz + f.camZ, yaw, pitch, (float) f.roll,
            fov, Easing.LINEAR));
    }

    /** One key per picture; each fades into the next one, and none reaches across a cut. */
    private static void addPoses(CinematicProject project, Shot shot, double start, double end) {
        if (!frameOf(shot, start).actor) {
            return;
        }
        double step = 1.0 / POSE_RATE;
        int count = (int) Math.round((end - start) / step);
        for (int i = 0; i < count; i++) {
            Frame f = frameOf(shot, start + i * step);
            Pose pose = poseAt(f.take, f.clip);
            boolean first = i == 0;
            boolean last = i == count - 1;
            double from = first ? start : start + (i - 1) * step;
            double until = last ? end - 1e-5 : start + (i + 1) * step;
            project.addPoseKey(new PoseKeyframe(from, "custom", 1.0F, until - from, first ? 0.0 : step, last ? 0.0 : step,
                pose.b(), Map.of("hips", new float[] {0.0F, pose.h()[1], 0.0F})));
        }
    }

    private static void addFocus(CinematicProject project, Shot shot, double start, double end) {
        for (double time : new double[] {start, end - 1e-3}) {
            Frame f = frameOf(shot, time);
            double distance = new Vector3d(f.lookX - f.camX, f.lookY - f.camY, f.lookZ - f.camZ).length();
            project.addFocusKey(new FocusKeyframe(time, Math.max(0.3, distance), f.blur > 0.0 ? 1.6 : 40.0, (float) f.blur,
                Easing.LINEAR));
        }
    }

    private static void face(CinematicProject project, double fromBeat, double toBeat, String name, double weight,
            double fadeIn, double fadeOut) {
        project.addExpressionKey(new ExpressionKeyframe(fromBeat * BEAT, name, (float) weight, (toBeat - fromBeat) * BEAT,
            fadeIn, fadeOut));
    }

    private static void addFaces(CinematicProject project) {
        face(project, 12, 14.15, "blink", 1.0, 0.0, 0.12);
        face(project, 14, 64, "angry", 0.35, 0.2, 0.0);
        face(project, 24.6, 24.9, "blink", 1.0, 0.04, 0.06);
        face(project, 41, 41.35, "blink", 1.0, 0.04, 0.06);
        face(project, 64, 74, "angry", 0.5, 0.0, 0.3);
        face(project, 74.6, 75.1, "blink", 1.0, 0.08, 0.1);
        face(project, 75.5, 79, "joy", 0.3, 0.5, 0.0);
        face(project, 80, 90, "joy", 0.35, 0.0, 0.2);
        face(project, 90, 118, "angry", 0.3, 0.2, 0.0);
        face(project, 86.4, 86.7, "blink", 1.0, 0.04, 0.06);
        face(project, 94.4, 94.7, "blink", 1.0, 0.04, 0.06);
        face(project, 115, 115.3, "blink", 1.0, 0.05, 0.08);
    }

    private static void hit(CinematicProject project, double beat, HitKeyframe.Kind kind, double strength, double decay) {
        project.addHit(new HitKeyframe(beat * BEAT, kind, (float) strength, decay));
    }

    private static void addHits(CinematicProject project) {
        for (int beat = 4; beat < 16; beat += 4) {
            hit(project, beat, HitKeyframe.Kind.ZOOM, 0.03, 0.35);
        }
        for (int beat = 16; beat < 31; beat++) {
            hit(project, beat, HitKeyframe.Kind.ZOOM, 0.035, 0.2);
        }
        for (int drop : new int[] {32, 80}) {
            for (int beat = drop; beat < drop + 32; beat++) {
                hit(project, beat, HitKeyframe.Kind.ZOOM, beat % 4 == 0 ? 0.12 : 0.08, 0.24);
                if (beat % 2 == 1) {
                    hit(project, beat, HitKeyframe.Kind.SPLIT, 1.0, 0.24);
                }
                if (beat % 4 == 0) {
                    hit(project, beat, HitKeyframe.Kind.SHAKE, 1.3, 0.28);
                }
            }
            hit(project, drop, HitKeyframe.Kind.FLASH, 0.95, 0.16);
            hit(project, drop + 16, HitKeyframe.Kind.FLASH, 0.6, 0.12);
        }
        hit(project, 64, HitKeyframe.Kind.FLASH, 0.8, 0.2);
        hit(project, 64, HitKeyframe.Kind.SPLIT, 1.2, 0.6);
        for (double beat : new double[] {47.75, 63.75, 96.5, 97.5, 103.75, 111.75}) {
            hit(project, beat, HitKeyframe.Kind.INVERT, 1.0, 1.0 / 30.0);
        }
        hit(project, 112, HitKeyframe.Kind.FLASH, 0.7, 0.2);
        hit(project, 113.5, HitKeyframe.Kind.SPLIT, 1.5, 0.5);
    }

    // ---- filming ----

    private static final class Live {
        long tick = Long.MIN_VALUE;
        NightShiftCar car;
        boolean drops;
    }

    /** Beat at which the rain stops in the air. */
    private static final double FREEZE = 64.0;

    /** Drops of rain around the dancer. They hang there because the world stands still, and fall when it runs again. */
    private static void hangDrops(Minecraft client, double bx, double by, double bz) {
        var random = client.level.getRandom();
        List<Vector3d> camera = new ArrayList<>();
        for (double beat = FREEZE; beat < FREEZE + 6.0; beat += 0.125) {
            Frame f = frameAt(beat * BEAT);
            camera.add(new Vector3d(f.camX, f.camY, f.camZ));
        }
        for (int i = 0; i < 1600; i++) {
            Vector3d at = new Vector3d(random.nextDouble() * 10.0 - 5.0, 0.2 + random.nextDouble() * 4.0,
                random.nextDouble() * 10.0 - 5.0);
            // A drop right in front of the lens is a big square.
            if (camera.stream().anyMatch(c -> c.distance(at) < 1.6)) {
                continue;
            }
            Particle drop = client.particleEngine.createParticle(ParticleTypes.FALLING_WATER, bx + at.x, by + at.y,
                bz + at.z, 0.0, 0.0, 0.0);
            if (drop instanceof SingleQuadParticle quad) {
                quad.setColor(0.85F, 0.93F, 1.0F);
                quad.scale(0.25F + random.nextFloat() * 0.35F);
                quad.setLifetime(80);
            }
        }
    }

    /** Puts the car and the player where the film wants them and lets the tyres smoke once per tick of the world. */
    private static void sync(Minecraft client, Live live, double time, double bx, double by, double bz) {
        Frame f = frameAt(time);
        client.level.setRainLevel(1.0F);
        live.car.place(f, bx, by, bz);
        double yaw = Math.toDegrees(f.yaw);
        if (f.actor) {
            client.player.setPos(bx + f.x, by, bz + f.z);
        } else {
            // Out of sight, but close enough to keep the street loaded.
            client.player.setPos(bx, by - 40.0, bz + (f.camZ > 40.0 ? 40.0 : 0.0));
        }
        client.player.setYRot((float) yaw);
        client.player.setXRot(0.0F);
        client.player.yBodyRot = (float) yaw;
        client.player.yHeadRot = (float) yaw;
        client.player.yBodyRotO = (float) yaw;
        client.player.yHeadRotO = (float) yaw;
        client.player.setDeltaMovement(0.0, 0.0, 0.0);
        client.player.setOldPosAndRot();
        long tick = (long) Math.floor(worldTime(time) * 20.0);
        if (tick == live.tick) {
            return;
        }
        live.tick = tick;
        boolean frozen = time >= FREEZE * BEAT - 1e-6 && time < (FREEZE + 6.0) * BEAT;
        if (frozen && !live.drops) {
            hangDrops(client, bx, by, bz);
        }
        live.drops = frozen;
        var random = client.level.getRandom();
        for (int i = 0; f.car && i < f.smoke; i++) {
            Vector3d tyre = f.local(i % 2 == 0 ? 0.85 : -0.85, 0.12, -1.5);
            Particle puff = client.particleEngine.createParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                bx + tyre.x + random.nextGaussian() * 0.15, by + tyre.y, bz + tyre.z + random.nextGaussian() * 0.15,
                random.nextGaussian() * 0.03, 0.01 + random.nextDouble() * 0.02, random.nextGaussian() * 0.03);
            if (puff != null) {
                // It fades from its first tick when it has fewer than 60 of them.
                puff.setLifetime(50);
            }
        }
    }

    static boolean captureIfRequested(GameTestDriver driver) throws Exception {
        String directory = System.getProperty("celerant_boombox.mvDir", "");
        if (directory.isBlank() || !PROJECT.equals(System.getProperty("celerant_boombox.mvProject"))) {
            return false;
        }
        capture(driver, Path.of(directory).toAbsolutePath().normalize());
        return true;
    }

    private static void capture(GameTestDriver driver, Path out) throws Exception {
        Files.createDirectories(out);
        Path assets = Path.of(System.getProperty("celerant_boombox.mvAssetDir", "assets/mv")).toAbsolutePath().normalize();
        Path gameDir = driver.gameDirectory();
        copy(assets.resolve(AVATAR), gameDir.resolve("celerant").resolve("models").resolve(AVATAR));
        copy(assets.resolve(PROJECT + ".wav"), gameDir.resolve("boombox").resolve("audio").resolve(PROJECT + ".wav"));
        try (Reader reader = Files.newBufferedReader(assets.resolve(PROJECT + "_moves.json"))) {
            moves = new Gson().fromJson(reader, new TypeToken<Map<String, List<Pose>>>() {
            }.getType());
        }
        int width = Integer.getInteger("celerant_boombox.mvWidth", 1920);
        int height = Integer.getInteger("celerant_boombox.mvHeight", 1080);
        int outWidth = Integer.getInteger("celerant_boombox.mvOutWidth", 1920);
        int outHeight = Integer.getInteger("celerant_boombox.mvOutHeight", 1080);
        double fps = Double.parseDouble(System.getProperty("celerant_boombox.mvFps", "60"));

        double[] base = new double[3];
        driver.runOnClient(client -> {
            if (client.gui.screen() != null) {
                client.gui.setScreen(null);
            }
            // Films are recorded without the sound of the game; the music is added to the finished picture.
            client.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
            client.options.renderDistance().set(12);
            client.options.particles().set(net.minecraft.server.level.ParticleStatus.ALL);
            // The server only sends what the player asked for, and the option alone does not ask.
            client.options.broadcastOptions();
            client.getWindow().setWindowed(width, height);
            base[0] = client.player.blockPosition().getX() + 0.5;
            base[1] = client.player.blockPosition().getY();
            base[2] = client.player.blockPosition().getZ() + 0.5;
        });
        String pack = System.getenv("BOOMBOX_MV_SHADERPACK");
        if (pack != null && !pack.isBlank()) {
            driver.runOnClient(client -> enableShaderPack(gameDir, Path.of(pack)));
        }
        var server = driver.computeOnClient(Minecraft::getSingleplayerServer);
        var built = server.submit(() -> NightShiftStage.build(server, (int) Math.floor(base[0]), (int) base[1],
            (int) Math.floor(base[2])));
        driver.waitForClient("street built", client -> built.isDone(), 180_000L);
        built.get();
        driver.waitTicks(60);
        // The light of so many lamps settles after the blocks; whole chunks leave no block behind.
        var sent = server.submit(() -> NightShiftStage.resend(server));
        driver.waitForClient("street sent", client -> sent.isDone(), 60_000L);
        sent.get();
        driver.waitTicks(100);
        driver.runOnClient(client -> {
            if (!CelerantBridge.loadAvatar(AVATAR, client.player.getX(), client.player.getY(), client.player.getZ())) {
                throw new IllegalStateException("Celerant could not start loading " + AVATAR);
            }
        });
        driver.waitForClient(AVATAR + " loaded", client -> CelerantBridge.readAvatar()
            .map(info -> info.path() != null && info.path().endsWith(AVATAR)).orElse(false), 60_000L);
        driver.runOnClient(client -> {
            CelerantBridge.setAvatarEnabled(true);
            Class<?> style = Class.forName("io.github.westernbear.celerant.client.toon.ToonStyle");
            Class.forName("io.github.westernbear.celerant.client.toon.ToonShader").getMethod("setStyle", style)
                .invoke(null, style.getField("ZENLESS_ZONE_ZERO").get(null));
        });
        driver.waitTicks(60);

        Live live = new Live();
        driver.runOnClient(client -> {
            skeleton = CelerantBridge.skeletonProfile().orElseThrow();
            script();
            CinematicProject project = buildProject(base[0], base[1], base[2], outWidth, outHeight);
            String range = System.getProperty("celerant_boombox.mvRange", "");
            if (range.contains(",")) {
                // Beats, because every cut of this film sits on one.
                String[] parts = range.split(",", 2);
                project.renderSettings().setRange(Double.parseDouble(parts[0].trim()) * BEAT,
                    Double.parseDouble(parts[1].trim()) * BEAT);
            }
            ProjectStore.save(gameDir, project);
            CinematicController controller = BoomboxClient.controller();
            controller.replaceProject(project);
            live.car = new NightShiftCar(client);
            controller.setFrameListener(time -> sync(client, live, time, base[0], base[1], base[2]));
            sync(client, live, project.renderSettings().rangeStart(), base[0], base[1], base[2]);
        });
        // Every place is looked at once, so that no building appears after a cut.
        driver.runOnClient(client -> BoomboxClient.controller().beginEditorPreview());
        double from = BoomboxClient.controller().project().renderSettings().rangeStart() / BEAT;
        double to = BoomboxClient.controller().project().renderSettings().resolvedRangeEnd(DURATION) / BEAT;
        for (Shot shot : SHOTS) {
            if (shot.end() <= from || shot.start() >= to) {
                continue;
            }
            for (double u : new double[] {0.0, 0.5, 0.99}) {
                driver.runOnClient(client -> BoomboxClient.controller().editorScrub(mix(shot.start(), shot.end(), u) * BEAT));
                driver.waitTicks(3);
            }
        }
        driver.runOnClient(client -> BoomboxClient.controller().endEditorPreview(client));
        driver.waitTicks(5);
        if (EDITOR) {
            editor(driver, out, from, to);
            return;
        }
        driver.runOnClient(client -> System.out.println("[Boombox MV] " + BoomboxClient.controller().startExport(fps)));
        driver.waitForClient("film captured", client -> !BoomboxClient.controller().isExporting()
            && !BoomboxClient.controller().isPlaying(), 7_200_000L);
        driver.runOnClient(client -> BoomboxClient.controller().setFrameListener(null));
        Path movie = newestExport(gameDir).resolve("cinematic.mp4");
        // The export deletes its pictures as soon as the film is complete.
        driver.waitForClient("film encoded", client -> {
            String[] left = movie.resolveSibling("frames").toFile().list();
            return left != null && left.length == 0;
        }, 3_600_000L);
        Files.copy(movie, out.resolve(PROJECT + ".mp4"), StandardCopyOption.REPLACE_EXISTING);
        System.out.println("[Boombox MV] finished: " + movie);
    }

    /** Pictures of the timeline while the playhead crosses the film, two for every beat. */
    private static void editor(GameTestDriver driver, Path out, double from, double to) throws Exception {
        driver.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.resizeGui();
        });
        GalleryCapture.reopenEditor(driver);
        driver.runOnClient(client -> GalleryCapture.editor(client).zoom(5.0));
        for (int i = 0; from + i * 0.5 < to; i++) {
            double beat = from + i * 0.5;
            driver.runOnClient(client -> GalleryCapture.editor(client).seek(beat * BEAT + 0.02));
            driver.waitTicks(8);
            GalleryCapture.captureScreenshot(driver, out, String.format("editor-%03d.png", i));
        }
    }

    private static void copy(Path from, Path to) throws IOException {
        Files.createDirectories(to.getParent());
        Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private static Path newestExport(Path gameDir) throws IOException {
        try (Stream<Path> stream = Files.list(gameDir.resolve("boombox").resolve("exports"))) {
            return stream.filter(path -> path.getFileName().toString().startsWith(PROJECT + "-"))
                .max(java.util.Comparator.comparing(path -> path.getFileName().toString())).orElseThrow();
        }
    }

    /** Iris is only on the runtime class path of the Fabric tests. {@code <pack>.txt} beside the pack has its options. */
    private static void enableShaderPack(Path gameDir, Path pack) throws Exception {
        String name = pack.getFileName().toString();
        Path folder = gameDir.resolve("shaderpacks");
        copy(pack, folder.resolve(name));
        Path options = pack.resolveSibling(name + ".txt");
        if (Files.isRegularFile(options)) {
            copy(options, folder.resolve(name + ".txt"));
        }
        Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
        Object config = iris.getMethod("getIrisConfig").invoke(null);
        config.getClass().getMethod("setShaderPackName", String.class).invoke(config, name);
        config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, true);
        config.getClass().getMethod("save").invoke(config);
        iris.getMethod("reload").invoke(null);
        System.out.println("[Boombox MV] ShaderPack: " + iris.getMethod("getCurrentPackName").invoke(null));
    }
}
