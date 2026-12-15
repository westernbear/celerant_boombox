package io.github.singlerr.boombox.cinematic;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Reads and writes recorded world clips under {@code <gameDir>/boombox/world}. */
public final class WorldClipStore {
    private static final long MAX_FILE_BYTES = 16L * 1024L * 1024L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private WorldClipStore() {
    }

    public static Path worldDir(Path gameDirectory) {
        return gameDirectory.resolve("boombox").resolve("world");
    }

    public static Path pathFor(Path gameDirectory, String name) throws IOException {
        if (!ProjectStore.isValidName(name)) {
            throw new IOException("Invalid world clip name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        Path directory = worldDir(gameDirectory).toAbsolutePath().normalize();
        Path path = directory.resolve(name + ".json").normalize();
        if (!path.startsWith(directory)) {
            throw new IOException("World clip path escapes boombox/world");
        }
        return path;
    }

    public static void save(Path gameDirectory, WorldClip clip) throws IOException {
        if (clip == null || !ProjectStore.isValidName(clip.name())) {
            throw new IOException("Invalid world clip name");
        }
        Path path = pathFor(gameDirectory, clip.name());
        Files.createDirectories(path.getParent());
        Files.writeString(path, GSON.toJson(clip.toJson()), StandardCharsets.UTF_8);
    }

    public static WorldClip load(Path gameDirectory, String name) throws IOException {
        Path path = pathFor(gameDirectory, name);
        if (!Files.isRegularFile(path)) {
            throw new IOException("World clip not found: " + name);
        }
        if (Files.size(path) > MAX_FILE_BYTES) {
            throw new IOException("World clip file is too large");
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            WorldClip clip = WorldClip.fromJson(root);
            return name.equals(clip.name()) ? clip : clip.withName(name);
        } catch (RuntimeException exception) {
            throw new IOException("Invalid world clip '" + name + "': " + exception.getMessage(), exception);
        }
    }

    public static List<String> list(Path gameDirectory) {
        Path directory = worldDir(gameDirectory);
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        try (Stream<Path> stream = Files.list(directory)) {
            stream.forEach(path -> {
                String file = path.getFileName().toString();
                if (file.endsWith(".json")) {
                    String name = file.substring(0, file.length() - ".json".length());
                    if (ProjectStore.isValidName(name)) {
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
