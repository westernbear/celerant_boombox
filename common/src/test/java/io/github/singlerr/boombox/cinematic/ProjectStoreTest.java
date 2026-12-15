package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProjectStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void saveLoadAndListRoundTrip() throws IOException {
        CinematicProject project = new CinematicProject("my_shot-1");
        project.addCameraKey(new CameraKeyframe(0, 0, 64, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(new CameraKeyframe(2, 4, 65, 0, 45, 10, 0, 80, Easing.EASE_OUT));
        project.addExpressionKey(new ExpressionKeyframe(1, "happy", 1.0F));
        ProjectStore.save(tempDir, project);

        CinematicProject loaded = ProjectStore.load(tempDir, "my_shot-1");
        assertEquals("my_shot-1", loaded.name());
        assertEquals(2, loaded.cameraKeys().size());
        assertEquals(Easing.EASE_OUT, loaded.cameraKeys().get(1).easing());
        assertEquals("happy", loaded.expressionKeys().get(0).name());
        assertEquals(List.of("my_shot-1"), ProjectStore.list(tempDir));
        assertTrue(Files.isRegularFile(ProjectStore.pathFor(tempDir, "my_shot-1")));
    }

    @Test
    void rejectsInvalidNamesAndTraversal() {
        assertFalse(ProjectStore.isValidName(""));
        assertFalse(ProjectStore.isValidName("../evil"));
        assertFalse(ProjectStore.isValidName("a/b"));
        assertFalse(ProjectStore.isValidName("has space"));
        assertTrue(ProjectStore.isValidName("shot_01-ok"));
        assertThrows(IOException.class, () -> ProjectStore.pathFor(tempDir, "../evil"));
        assertThrows(IOException.class, () -> ProjectStore.pathFor(tempDir, ""));
        assertThrows(IOException.class, () -> ProjectStore.save(tempDir, new CinematicProject("bad name")));
    }

    @Test
    void missingAndMalformedFilesThrowUserFacingErrors() throws IOException {
        assertThrows(IOException.class, () -> ProjectStore.load(tempDir, "missing"));
        Path path = ProjectStore.pathFor(tempDir, "broken");
        Files.createDirectories(path.getParent());
        Files.writeString(path, "{not json");
        IOException parseError = assertThrows(IOException.class, () -> ProjectStore.load(tempDir, "broken"));
        assertTrue(parseError.getMessage().contains("broken"));
        Files.writeString(path, "{\"cameraKeys\":[],\"expressionKeys\":[]}");
        assertEquals("broken", ProjectStore.load(tempDir, "broken").name());
        assertEquals(List.of("broken"), ProjectStore.list(tempDir));
        assertTrue(ProjectStore.list(tempDir.resolve("nowhere")).isEmpty());
    }
}
