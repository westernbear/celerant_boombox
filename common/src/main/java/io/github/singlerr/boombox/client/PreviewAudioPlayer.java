package io.github.singlerr.boombox.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;

import io.github.singlerr.boombox.CelerantBoombox;
import io.github.singlerr.boombox.cinematic.AudioTrack;
import io.github.singlerr.boombox.cinematic.ProjectStore;

/**
 * Best-effort live audio bed preview using Java Sound. WAV plays directly; other formats are
 * decoded to a cached WAV with ffmpeg when it is installed, so MP3/OGG/FLAC preview works too.
 */
final class PreviewAudioPlayer {
    private Clip clip;

    void play(Path gameDirectory, AudioTrack track, double timelineTime) {
        stop();
        if (track == null || gameDirectory == null) {
            return;
        }
        Path file;
        try {
            file = ProjectStore.resolveAudioPath(gameDirectory, track.file());
        } catch (RuntimeException | IOException exception) {
            return;
        }
        if (!Files.isRegularFile(file)) {
            return;
        }
        Path playable = file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav")
                ? file
                : decodedWav(gameDirectory, file);
        if (playable == null || !Files.isRegularFile(playable)) {
            return;
        }
        double audioTime = Math.max(0.0, timelineTime - track.startOffset());
        if (audioTime >= track.duration() && track.duration() > 0.0) {
            return;
        }
        try (AudioInputStream stream = AudioSystem.getAudioInputStream(playable.toFile())) {
            Clip created = AudioSystem.getClip();
            created.open(stream);
            if (audioTime > 0.0) {
                created.setMicrosecondPosition(Math.round(audioTime * 1_000_000.0));
            }
            applyVolume(created, track.volume());
            created.start();
            clip = created;
        } catch (Throwable throwable) {
            CelerantBoombox.LOGGER.debug("[Boombox] Live WAV preview unavailable: {}", throwable.toString());
        }
    }

    /**
     * Decodes a non-WAV bed to a cached 44.1 kHz stereo PCM WAV via ffmpeg. Returns null when
     * ffmpeg is unavailable or decoding fails; export still muxes the original file.
     */
    private static Path decodedWav(Path gameDirectory, Path source) {
        Path cacheDir = gameDirectory.resolve("boombox").resolve("cache").resolve("audio");
        try {
            Files.createDirectories(cacheDir);
            long modified = Files.getLastModifiedTime(source).toMillis();
            long size = Files.size(source);
            String key = Integer.toHexString((source.toString() + "|" + size + "|" + modified).hashCode());
            Path target = cacheDir.resolve("preview-" + key + ".wav");
            if (Files.isRegularFile(target) && Files.size(target) > 44L) {
                return target;
            }
            Path temp = cacheDir.resolve("preview-" + key + ".tmp.wav");
            Process process = new ProcessBuilder(
                    "ffmpeg", "-y", "-loglevel", "error", "-i", source.toString(),
                    "-vn", "-ac", "2", "-ar", "44100", "-f", "wav", temp.toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            if (process.exitValue() != 0 || !Files.isRegularFile(temp)) {
                Files.deleteIfExists(temp);
                return null;
            }
            try {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveFailure) {
                // Another thread may have produced the same cache entry; reuse it if present.
                Files.deleteIfExists(temp);
                if (!Files.isRegularFile(target)) {
                    return null;
                }
            }
            return target;
        } catch (IOException exception) {
            CelerantBoombox.LOGGER.debug("[Boombox] Live preview decode failed: {}", exception.toString());
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return null;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static void applyVolume(Clip clip, float linear) {
        try {
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                double safe = Math.max(0.0001, Math.min(2.0, linear));
                float db = (float) (20.0 * Math.log10(safe));
                gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
            }
        } catch (RuntimeException ignored) {
            // volume control is optional
        }
    }

    /** True when the song played to its end. */
    boolean finished() {
        return clip != null && clip.getMicrosecondPosition() >= clip.getMicrosecondLength();
    }

    void stop() {
        Clip current = clip;
        clip = null;
        if (current != null) {
            try {
                current.stop();
                current.close();
            } catch (RuntimeException ignored) {
                // already closed
            }
        }
    }
}
