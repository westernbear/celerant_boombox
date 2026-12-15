package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FrameExporterTest {
    @TempDir
    Path tempDir;

    @Test
    void frameCountAndNamesAreDeterministic() throws IOException {
        assertEquals(300, FrameExporter.frameCount(10.0, 30.0));
        assertEquals(1, FrameExporter.frameCount(0.001, 60.0));
        assertEquals("frame_000000.png", FrameExporter.frameFileName(0));
        assertEquals("frame_000042.png", FrameExporter.frameFileName(42));
        assertThrows(IOException.class, () -> FrameExporter.frameCount(0.0, 60.0));
        assertThrows(IOException.class, () -> FrameExporter.frameCount(1_000_000.0, 60.0));
    }

    @Test
    void ffmpegCommandUsesFramePatternAndOutput() {
        List<String> command = FrameExporter.ffmpegCommand(30.0, tempDir.resolve("frames"), tempDir.resolve("out.mp4"));
        assertEquals("ffmpeg", command.get(0));
        assertTrue(command.containsAll(List.of("-framerate", "30", "-c:v", "libx264", "-pix_fmt", "yuv420p")));
        assertTrue(command.contains(tempDir.resolve("frames").resolve("frame_%06d.png").toString()));
        assertEquals(tempDir.resolve("out.mp4").toString(), command.get(command.size() - 1));
        assertEquals("59.940", FrameExporter.ffmpegCommand(59.94, tempDir, tempDir.resolve("o.mp4")).get(3));
    }

    @Test
    void createRejectsProjectsWithoutCameraMotion() {
        CinematicProject project = new CinematicProject("shot");
        assertThrows(IOException.class, () -> FrameExporter.create(tempDir, project, 30.0));
        project.addCameraKey(new CameraKeyframe(0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        assertThrows(IOException.class, () -> FrameExporter.create(tempDir, project, 30.0));
        project.addCameraKey(new CameraKeyframe(1, 1, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        assertThrows(IOException.class, () -> FrameExporter.create(tempDir, project, 0.0));
        assertThrows(IOException.class, () -> FrameExporter.create(tempDir, project, 1000.0));
    }

    @Test
    void createMakesUniqueFrameDirectories() throws IOException {
        CinematicProject project = new CinematicProject("shot");
        project.addCameraKey(new CameraKeyframe(0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(new CameraKeyframe(1, 1, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        FrameExporter first = FrameExporter.create(tempDir, project, 24.0);
        java.nio.file.Files.delete(first.framesDir());
        java.nio.file.Files.delete(first.exportRoot());
        FrameExporter second = FrameExporter.create(tempDir, project, 24.0);
        assertEquals(24, second.totalFrames());
        assertTrue(java.nio.file.Files.isDirectory(second.framesDir()));
        assertTrue(second.exportRoot().startsWith(tempDir.resolve("boombox").resolve("exports")));
        second.cancel();
    }
}
