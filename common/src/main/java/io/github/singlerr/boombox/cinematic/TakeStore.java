package io.github.singlerr.boombox.cinematic;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.Gson;

/** Reads and writes body takes under {@code <gameDir>/boombox/takes}. A take is never overwritten. */
public final class TakeStore {
    private static final long MAX_FILE_BYTES = 64L * 1024L * 1024L;
    private static final Gson GSON = new Gson();

    private TakeStore() {
    }

    /** Saves under {@code name}, or {@code name_2}, {@code name_3}... when that is taken, and returns the name used. */
    public static String save(Path gameDirectory, String name, Take take) throws IOException {
        Path file = file(gameDirectory, name);
        Files.createDirectories(file.getParent());
        String used = name;
        for (int number = 2; Files.exists(file); number++) {
            used = name.substring(0, Math.min(name.length(), 56)) + "_" + number;
            file = file(gameDirectory, used);
        }
        try (Writer writer = Files.newBufferedWriter(file, StandardOpenOption.CREATE_NEW)) {
            GSON.toJson(take, writer);
        }
        return used;
    }

    public static Take load(Path gameDirectory, String name) throws IOException {
        Path file = file(gameDirectory, name);
        if (!Files.isRegularFile(file)) {
            throw new IOException("Take not found: " + name);
        }
        if (Files.size(file) > MAX_FILE_BYTES) {
            throw new IOException("Take file is too large: " + name);
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            Take take = GSON.fromJson(reader, Take.class);
            if (take == null) {
                throw new IOException("Take file is empty: " + name);
            }
            return take;
        } catch (RuntimeException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            throw new IOException("Invalid take '" + name + "': " + cause.getMessage(), exception);
        }
    }

    public static List<String> list(Path gameDirectory) {
        try (Stream<Path> files = Files.list(gameDirectory.resolve("boombox").resolve("takes"))) {
            return files.map(file -> file.getFileName().toString())
                    .filter(file -> file.endsWith(".json"))
                    .map(file -> file.substring(0, file.length() - ".json".length()))
                    .filter(ProjectStore::isValidName).sorted().toList();
        } catch (IOException exception) {
            return List.of();
        }
    }

    private static Path file(Path gameDirectory, String name) throws IOException {
        // A valid name has no dots or separators, so it cannot leave the directory.
        if (!ProjectStore.isValidName(name)) {
            throw new IOException("Invalid take name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        return gameDirectory.resolve("boombox").resolve("takes").resolve(name + ".json");
    }
}
