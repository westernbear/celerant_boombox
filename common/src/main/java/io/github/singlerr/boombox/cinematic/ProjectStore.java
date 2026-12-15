package io.github.singlerr.boombox.cinematic;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Reads and writes cinematic projects under {@code <gameDir>/boombox/projects}. */
public final class ProjectStore {
    public static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final long MAX_FILE_BYTES = 4L * 1024L * 1024L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ProjectStore() {
    }

    public static boolean isValidName(String name) {
        return name != null && VALID_NAME.matcher(name).matches();
    }

    public static Path projectsDir(Path gameDirectory) {
        return gameDirectory.resolve("boombox").resolve("projects");
    }

    public static Path audioDir(Path gameDirectory) {
        return gameDirectory.resolve("boombox").resolve("audio");
    }

    /**
     * Resolves a project audio file name relative to {@code <gameDir>/boombox/audio}. Absolute
     * paths and traversal outside the audio directory are rejected.
     */
    public static Path resolveAudioPath(Path gameDirectory, String file) throws IOException {
        if (file == null || file.isBlank()) {
            throw new IOException("Audio file is required");
        }
        String normalizedName = file.replace('\\', '/');
        if (normalizedName.startsWith("/") || normalizedName.matches("^[A-Za-z]:/.*")) {
            throw new IOException("Audio path must be relative to boombox/audio: " + file);
        }
        Path base = audioDir(gameDirectory).toAbsolutePath().normalize();
        Path path;
        try {
            path = base.resolve(normalizedName).normalize();
        } catch (RuntimeException exception) {
            throw new IOException("Invalid audio path: " + file, exception);
        }
        if (!path.startsWith(base)) {
            throw new IOException("Audio path escapes boombox/audio: " + file);
        }
        return path;
    }

    /** Converts a path chosen by the user into a normalized boombox/audio-relative name. */
    public static String relativizeAudioFile(Path gameDirectory, Path chosen) throws IOException {
        Path base = audioDir(gameDirectory).toAbsolutePath().normalize();
        Path absolute = chosen.toAbsolutePath().normalize();
        if (!absolute.startsWith(base)) {
            throw new IOException("Audio files must live under " + base);
        }
        return base.relativize(absolute).toString().replace('\\', '/');
    }

    public static Path pathFor(Path gameDirectory, String name) throws IOException {
        if (!isValidName(name)) {
            throw new IOException("Invalid project name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        Path directory = projectsDir(gameDirectory).toAbsolutePath().normalize();
        Path path = directory.resolve(name + ".json").normalize();
        if (!path.startsWith(directory)) {
            throw new IOException("Project path escapes the projects directory");
        }
        return path;
    }

    public static void save(Path gameDirectory, CinematicProject project) throws IOException {
        if (!isValidName(project.name())) {
            throw new IOException("Invalid project name (use 1-64 letters, digits, '_' or '-'): " + project.name());
        }
        Path path = pathFor(gameDirectory, project.name());
        Files.createDirectories(path.getParent());
        Files.writeString(path, GSON.toJson(project.toJson()), StandardCharsets.UTF_8);
    }

    public static CinematicProject load(Path gameDirectory, String name) throws IOException {
        Path path = pathFor(gameDirectory, name);
        if (!Files.isRegularFile(path)) {
            throw new IOException("Project not found: " + name);
        }
        long size = Files.size(path);
        if (size > MAX_FILE_BYTES) {
            throw new IOException("Project file is too large (" + size + " bytes)");
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            CinematicProject project = CinematicProject.fromJson(root);
            if (!name.equals(project.name())) {
                project.setName(name);
            }
            return project;
        } catch (RuntimeException exception) {
            throw new IOException("Invalid project file for '" + name + "': " + exception.getMessage(), exception);
        }
    }

    public static List<String> list(Path gameDirectory) {
        Path directory = projectsDir(gameDirectory);
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        try (Stream<Path> stream = Files.list(directory)) {
            stream.forEach(path -> {
                String file = path.getFileName().toString();
                if (file.endsWith(".json")) {
                    String name = file.substring(0, file.length() - ".json".length());
                    if (isValidName(name)) {
                        names.add(name);
                    }
                }
            });
        } catch (IOException ignored) {
            return Collections.emptyList();
        }
        Collections.sort(names);
        return names;
    }
}
