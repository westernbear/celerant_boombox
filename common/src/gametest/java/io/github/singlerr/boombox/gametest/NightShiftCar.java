package io.github.singlerr.boombox.gametest;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import com.mojang.math.Transformation;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.storage.TagValueInput;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The roadster of "Night Shift": block displays that only this client knows. Metres; x is the left of the car, y is up
 * and z is ahead.
 */
final class NightShiftCar {
    private static final float WHEEL = 0.33F;
    private static final Vector3f[] HUBS = {new Vector3f(0.8F, WHEEL, 1.38F), new Vector3f(-0.8F, WHEEL, 1.38F),
        new Vector3f(0.8F, WHEEL, -1.35F), new Vector3f(-0.8F, WHEEL, -1.35F)};
    private static final Vector3f COLUMN = new Vector3f(-0.42F, 0.96F, 0.06F);
    private static final Vector3f LAMP_HINGE = new Vector3f(0.0F, 0.76F, 1.76F);

    private enum Group {
        BODY, LAMPS, WHEEL_0, WHEEL_1, WHEEL_2, WHEEL_3, STEERING
    }

    /** {@code centre} is relative to the pivot of the group. {@code lit} parts go out with the lamps. */
    private record Part(Display entity, Group group, Vector3f centre, Vector3f size, Quaternionf turn, boolean lit) {
    }

    private final List<Part> parts = new ArrayList<>();
    private final Minecraft client;
    private final Method setTransformation;
    private int nextId = -70_000;

    NightShiftCar(Minecraft client) throws Exception {
        this.client = client;
        setTransformation = Display.class.getDeclaredMethod("setTransformation", Transformation.class);
        setTransformation.setAccessible(true);
        build();
    }

    private void part(Group group, String block, boolean lit, double x, double y, double z, double w, double h, double d,
            double pitch, double yaw, double roll) throws Exception {
        String light = lit ? ",brightness:{sky:15,block:15}" : "";
        CompoundTag tag = TagParser.parseCompoundFully("{block_state:\"minecraft:" + block + "\",view_range:8f" + light + "}");
        Display.BlockDisplay entity = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, client.level);
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, client.level.registryAccess(), tag));
        entity.setId(nextId--);
        client.level.addEntity(entity);
        parts.add(new Part(entity, group, new Vector3f((float) x, (float) y, (float) z),
            new Vector3f((float) w, (float) h, (float) d), new Quaternionf().rotateY((float) Math.toRadians(yaw))
                .rotateX((float) Math.toRadians(pitch)).rotateZ((float) Math.toRadians(roll)), lit));
    }

    private void body(String block, double x, double y, double z, double w, double h, double d, double pitch)
            throws Exception {
        part(Group.BODY, block, false, x, y, z, w, h, d, pitch, 0.0, 0.0);
    }

    /** The same part on both sides. */
    private void pair(String block, double x, double y, double z, double w, double h, double d, double pitch)
            throws Exception {
        body(block, x, y, z, w, h, d, pitch);
        body(block, -x, y, z, w, h, d, pitch);
    }

    private void light(String block, double x, double y, double z, double w, double h, double d) throws Exception {
        part(Group.BODY, block, true, x, y, z, w, h, d, 0.0, 0.0, 0.0);
    }

    private void build() throws Exception {
        String paint = "white_concrete";
        String trim = "black_concrete";
        body(trim, 0, 0.25, 0, 1.66, 0.12, 4.0, 0);
        // Sides.
        pair(paint, 0.86, 0.34, 0.0, 0.12, 0.24, 1.86, 0);
        pair(paint, 0.85, 0.62, -0.02, 0.1, 0.42, 1.82, 0);
        pair(trim, 0.85, 0.845, -0.02, 0.1, 0.03, 1.82, 0);
        pair(trim, 0.905, 0.5, 0.0, 0.012, 0.03, 1.7, 0);
        // Nose.
        body(paint, 0, 0.75, 1.3, 1.5, 0.09, 1.42, 4.5);
        body(trim, 0, 0.79, 1.05, 0.7, 0.05, 0.6, 4.5);
        body(paint, 0, 0.55, 2.02, 1.72, 0.26, 0.24, 0);
        body(paint, 0, 0.66, 1.96, 1.6, 0.12, 0.3, 14);
        body(trim, 0, 0.36, 2.02, 1.5, 0.18, 0.2, 0);
        body(paint, 0, 0.25, 2.12, 1.84, 0.05, 0.3, 0);
        pair(paint, 0.82, 0.78, 1.4, 0.24, 0.1, 0.92, 3);
        pair(paint, 0.82, 0.6, 1.98, 0.22, 0.34, 0.34, 0);
        pair(paint, 0.82, 0.56, 0.86, 0.22, 0.46, 0.22, 0);
        light("sea_lantern", 0, 0.535, 2.143, 1.5, 0.03, 0.01);
        // Tail.
        body(paint, 0, 0.86, -1.62, 1.5, 0.08, 1.0, -3);
        pair(paint, 0.82, 0.85, -1.36, 0.26, 0.13, 1.02, -2);
        pair(paint, 0.82, 0.6, -1.94, 0.24, 0.4, 0.4, 0);
        pair(paint, 0.82, 0.58, -0.84, 0.24, 0.48, 0.2, 0);
        body(paint, 0, 0.6, -2.06, 1.7, 0.4, 0.2, 0);
        body(trim, 0, 0.66, -2.165, 1.6, 0.14, 0.03, 0);
        body(trim, 0, 0.32, -2.06, 1.4, 0.18, 0.2, 0);
        pair("iron_block", 0.42, 0.3, -2.17, 0.12, 0.1, 0.12, 0);
        light("redstone_block", 0, 0.675, -2.186, 1.52, 0.045, 0.012);
        pair(trim, 0.5, 1.0, -1.98, 0.05, 0.26, 0.1, -12);
        body(trim, 0, 1.13, -2.05, 1.72, 0.035, 0.32, 6);
        pair(trim, 0.86, 1.13, -2.05, 0.03, 0.16, 0.36, 0);
        // Cabin.
        body(trim, 0, 0.4, -0.2, 1.6, 0.2, 1.9, 0);
        body(trim, 0, 0.74, 0.52, 1.62, 0.2, 0.36, 0);
        body(trim, 0, 0.52, -0.2, 0.22, 0.22, 1.4, 0);
        light("light_blue_concrete", -0.42, 0.852, 0.42, 0.34, 0.01, 0.06);
        pair("red_concrete", 0.42, 0.55, -0.3, 0.5, 0.12, 0.56, -4);
        pair("red_concrete", 0.42, 0.86, -0.66, 0.5, 0.66, 0.11, -13);
        pair("red_concrete", 0.42, 1.24, -0.76, 0.26, 0.14, 0.09, -13);
        body(trim, 0, 0.72, -0.92, 1.6, 0.32, 0.12, 0);
        pair("iron_block", 0.42, 1.08, -0.92, 0.42, 0.035, 0.035, 0);
        pair("iron_block", 0.62, 0.96, -0.92, 0.035, 0.26, 0.035, 0);
        pair("iron_block", 0.22, 0.96, -0.92, 0.035, 0.26, 0.035, 0);
        // Windscreen.
        body(trim, 0, 1.2, 0.5, 1.5, 0.035, 0.04, -28);
        pair(trim, 0.74, 1.0, 0.6, 0.035, 0.46, 0.04, -28);
        body("light_blue_stained_glass", 0, 1.0, 0.61, 1.44, 0.4, 0.012, -28);
        pair(paint, 0.98, 0.93, 0.5, 0.16, 0.1, 0.07, 0);
        // The glow under the sills.
        light("magenta_concrete", 0.83, 0.2, 0.0, 0.03, 0.02, 1.8);
        light("magenta_concrete", -0.83, 0.2, 0.0, 0.03, 0.02, 1.8);
        // Lamps that fold out of the nose.
        for (int side = -1; side <= 1; side += 2) {
            part(Group.LAMPS, paint, false, side * 0.56, 0.0, 0.13, 0.36, 0.17, 0.24, 0, 0, 0);
            part(Group.LAMPS, "sea_lantern", true, side * 0.56, 0.0, 0.256, 0.3, 0.12, 0.012, 0, 0, 0);
        }
        // Tyres are six slabs that make a twelve-sided wheel; the spokes show that they turn.
        for (int wheel = 0; wheel < 4; wheel++) {
            Group group = Group.values()[Group.WHEEL_0.ordinal() + wheel];
            double side = wheel % 2 == 0 ? 1.0 : -1.0;
            for (int slab = 0; slab < 6; slab++) {
                part(group, "black_concrete", false, 0, 0, 0, 0.2, 0.638, 0.171, slab * 30.0, 0, 0);
            }
            for (int spoke = 0; spoke < 3; spoke++) {
                part(group, "iron_block", false, side * 0.095, 0, 0, 0.03, 0.47, 0.055, spoke * 60.0, 0, 0);
            }
            part(group, "red_concrete", false, side * 0.105, 0, 0, 0.03, 0.09, 0.09, 45, 0, 0);
        }
        // Steering wheel: eight chords and a spoke.
        for (int chord = 0; chord < 8; chord++) {
            double angle = Math.toRadians(chord * 45.0);
            part(Group.STEERING, trim, false, Math.cos(angle) * 0.155, Math.sin(angle) * 0.155, 0, 0.024, 0.13, 0.024,
                0, 0, chord * 45.0);
        }
        part(Group.STEERING, trim, false, 0, 0, 0, 0.3, 0.04, 0.02, 0, 0, 0);
        part(Group.STEERING, "red_concrete", false, 0, 0, -0.012, 0.07, 0.07, 0.02, 0, 0, 45);
    }

    void place(NightShiftCapture.Frame f, double bx, double by, double bz) {
        double x = bx + f.carX;
        double y = f.car ? by : by - 200.0;
        double z = bz + f.carZ;
        Quaternionf car = new Quaternionf().rotateY((float) -f.carYaw).rotateX((float) f.carPitch).rotateZ((float) f.carRoll);
        Quaternionf[] turns = new Quaternionf[Group.values().length];
        Vector3f[] pivots = new Vector3f[turns.length];
        turns[Group.BODY.ordinal()] = new Quaternionf();
        pivots[Group.BODY.ordinal()] = new Vector3f();
        // Folded, the lamps lie on their backs inside the nose.
        turns[Group.LAMPS.ordinal()] = new Quaternionf().rotateX((float) Math.toRadians(-78.0 * (1.0 - f.lamps)));
        pivots[Group.LAMPS.ordinal()] = new Vector3f(LAMP_HINGE).add(0.0F, (float) (0.1 * f.lamps - 0.12 * (1.0 - f.lamps)), 0.0F);
        for (int wheel = 0; wheel < 4; wheel++) {
            int group = Group.WHEEL_0.ordinal() + wheel;
            turns[group] = new Quaternionf().rotateY(wheel < 2 ? (float) (-f.steer * 0.6) : 0.0F)
                .rotateX((float) (f.spin % (Math.PI * 2.0)));
            pivots[group] = HUBS[wheel];
        }
        turns[Group.STEERING.ordinal()] = new Quaternionf().rotateX(-0.45F).rotateZ((float) (f.steer * 0.95));
        pivots[Group.STEERING.ordinal()] = COLUMN;
        for (Part part : parts) {
            Quaternionf group = turns[part.group().ordinal()];
            Vector3f centre = group.transform(new Vector3f(part.centre())).add(pivots[part.group().ordinal()]);
            car.transform(centre);
            Quaternionf turn = new Quaternionf(car).mul(group).mul(part.turn());
            boolean hidden = part.lit() && f.dark;
            Vector3f size = hidden ? new Vector3f(0.001F) : part.size();
            centre.sub(turn.transform(new Vector3f(size).mul(0.5F)));
            Display entity = part.entity();
            entity.setPos(x, y, z);
            entity.setOldPosAndRot();
            try {
                setTransformation.invoke(entity, new Transformation(centre, turn, size, new Quaternionf()));
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException(exception);
            }
            // A display only takes a new transformation when it ticks, and the film has more pictures than ticks.
            entity.tick();
        }
    }
}
