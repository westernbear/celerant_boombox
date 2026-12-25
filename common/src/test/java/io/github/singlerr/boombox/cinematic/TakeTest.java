package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TakeTest {
    private static final float[] REST = {0.0F, 0.0F, 0.0F, 1.0F};

    private static Take.Frame frame(double x, float yaw, Map<String, float[]> rotations) {
        return new Take.Frame(x, 64.0, -2.0, yaw, new float[]{0.0F, (float) x, 0.0F}, rotations);
    }

    private static Take walk() {
        // The same rotation written with the opposite sign must not make the head swing through zero.
        return Take.of(new double[]{0.0, 0.5, 1.0}, List.of(
                frame(0.0, 170.0F, Map.of("head", REST)),
                frame(1.0, -170.0F, Map.of("head", new float[]{0.0F, 0.0F, 0.0F, -1.0F}, "leftHand",
                        new float[]{1.0F, 0.0F, 0.0F, 0.0F})),
                frame(3.0, -170.0F, Map.of("head", REST))));
    }

    @Test
    void samplesBetweenFramesAndHoldsTheEnds() {
        Take take = walk();
        Take.Frame middle = take.sample(0.25);
        assertEquals(0.5, middle.x(), 1e-6);
        assertEquals(0.5F, middle.hips()[1], 1e-6F);
        assertEquals(180.0F, Math.abs(middle.yaw()), 1e-3F, "the yaw takes the short way");
        assertEquals(1.0F, Math.abs(middle.rotations().get("head")[3]), 1e-5F);
        assertEquals(1.0F, take.sample(0.0).rotations().get("leftHand")[3], 1e-6F, "a missing bone rests");
        assertEquals(1.0F, take.sample(0.5).rotations().get("leftHand")[0], 1e-6F);
        assertEquals(3.0, take.sample(9.0).x(), 1e-9);
        assertEquals(0.0, take.sample(-1.0).x(), 1e-9);
    }

    @Test
    void storeKeepsEveryTakeAndRejectsBrokenFiles(@TempDir Path game) throws IOException {
        assertEquals(List.of(), TakeStore.list(game));
        Take take = walk();
        assertEquals("dance", TakeStore.save(game, "dance", take));
        assertEquals("dance_2", TakeStore.save(game, "dance", take));
        assertEquals(List.of("dance", "dance_2"), TakeStore.list(game));
        Take loaded = TakeStore.load(game, "dance");
        assertEquals(take.bones(), loaded.bones());
        assertArrayEquals(take.frames(), loaded.frames());

        Path file = game.resolve("boombox/takes/broken.json");
        for (String text : List.of("", "{}", "[1]", "{\"bones\":[\"head\"],\"frames\":[[0,0,0,0,0,0,0,0]]}",
                "{\"bones\":[],\"frames\":[[1,0,0,0,0,0,0,0],[1,0,0,0,0,0,0,0]]}",
                "{\"bones\":[],\"frames\":[[0,0,NaN,0,0,0,0,0]]}")) {
            Files.writeString(file, text);
            assertThrows(IOException.class, () -> TakeStore.load(game, "broken"), text);
        }
        assertThrows(IOException.class, () -> TakeStore.load(game, "../dance"));
        assertThrows(IOException.class, () -> TakeStore.save(game, "../dance", take));
    }

    @Test
    void projectPlaysTheLatestTakeAndKeepsItInItsFile() {
        CinematicProject project = new CinematicProject("film");
        project.addTake(new TakeCue("chorus", 4.0, 2.0));
        project.addTake(new TakeCue("verse", -1.0, 6.0));
        assertEquals(6.0, project.duration(), 1e-9);
        assertEquals(new CinematicProject.TakeMoment("verse", 1.0), project.takeAt(0.0), "the head is skipped");
        assertEquals(new CinematicProject.TakeMoment("chorus", 0.5), project.takeAt(4.5));
        assertNull(project.takeAt(6.5));

        CinematicProject copy = CinematicProject.fromJson(project.toJson());
        assertEquals(project.takes(), copy.takes());

        CinematicProject parent = new CinematicProject("parent");
        parent.addTake(new TakeCue("intro", 0.0, 20.0));
        parent.addSubsequence(new Subsequence("part", 10.0, 2.0, true, copy));
        assertEquals(new CinematicProject.TakeMoment("chorus", 1.0), parent.takeAt(12.5));
        assertEquals("intro", parent.takeAt(14.0).take());
        assertEquals(Set.of("intro", "verse", "chorus"), parent.takeNames());
        assertThrows(IllegalArgumentException.class, () -> new TakeCue("late", -5.0, 2.0));
        assertThrows(IllegalArgumentException.class, () -> new TakeCue("../x", 0.0, 2.0));
    }

    @Test
    void cameraPathRemovesTheTrembleButNotTheMove() {
        int count = 181;
        double[] times = new double[count];
        List<CameraSample> samples = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            times[i] = 5.0 + i / 60.0;
            double tremble = (i % 2 == 0 ? 1 : -1) * 0.05;
            // The camera turns through 180 degrees while it moves at one block per second.
            samples.add(new CameraSample(i / 60.0 + tremble, 70.0, 0.0,
                    CinematicProject.wrapDegrees(170.0F + i / 6.0F), 0.0F, 0.0F, 70.0F));
        }
        List<CameraKeyframe> keys = CameraPath.keys(times, samples, 0.3, CinematicProject.MAX_KEYS);
        assertEquals(5.0, keys.get(0).time(), 1e-9);
        assertEquals(8.0, keys.get(keys.size() - 1).time(), 1e-9);
        for (CameraKeyframe key : keys) {
            if (key.time() < 5.3 || key.time() > 7.7) {
                continue;
            }
            assertEquals(key.time() - 5.0, key.x(), 0.002, "smooth and not late");
            float yaw = CinematicProject.wrapDegrees(170.0F + (float) (key.time() - 5.0) * 10.0F);
            assertEquals(0.0F, CinematicProject.wrapDegrees(key.yaw() - yaw), 0.05F);
        }
        assertTrue(CameraPath.keys(times, samples, 0.3, 10).size() <= 10);

        // A picture rate below the key rate, without smoothing.
        List<CameraKeyframe> sparse = CameraPath.keys(new double[]{0.0, 0.2}, List.of(
                new CameraSample(0, 0, 0, 0, 0, 0, 70), new CameraSample(2, 0, 0, 0, 0, 0, 70)), 0.0, 100);
        assertEquals(1.0, sparse.get(sparse.size() / 2).x(), 1e-6);
    }

    @Test
    void recordedShotReplacesOnlyItsOwnRange() {
        CameraTrack track = new CameraTrack("main");
        for (int second = 0; second <= 4; second++) {
            track.addKey(new CameraKeyframe(second, second, 0, 0, 0, 0, 0, 70, Easing.LINEAR), 100);
        }
        track.replaceRange(1.0, 3.0, List.of(new CameraKeyframe(1.5, 50, 0, 0, 0, 0, 0, 70, Easing.LINEAR)));
        assertEquals(List.of(0.0, 1.5, 4.0), track.keys().stream().map(CameraKeyframe::time).toList());
    }
}
