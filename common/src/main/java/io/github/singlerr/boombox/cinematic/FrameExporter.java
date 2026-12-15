package io.github.singlerr.boombox.cinematic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.singlerr.boombox.CelerantBoombox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;

/**
 * Captures one PNG per game frame while the cinematic controller steps the timeline at a fixed
 * rate, then hands the sequence to ffmpeg when it is installed.
 */
public final class FrameExporter {
    public static final int MAX_FRAMES = 1_000_000;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Path exportRoot;
    private final Path framesDir;
    private final double fps;
    private final int totalFrames;
    private final AtomicInteger completed = new AtomicInteger();
    private final AtomicBoolean encoded = new AtomicBoolean();
    private final ExecutorService writer;
    private volatile boolean finishRequested;
    private volatile boolean cancelled;

    private FrameExporter(Path exportRoot, Path framesDir, double fps, int totalFrames) {
        this.exportRoot = exportRoot;
        this.framesDir = framesDir;
        this.fps = fps;
        this.totalFrames = totalFrames;
        this.writer = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "Boombox frame writer");
            thread.setDaemon(true);
            return thread;
        });
    }

    public static FrameExporter create(Path gameDirectory, CinematicProject project, double fps)
            throws IOException {
        if (!Double.isFinite(fps) || fps < CinematicProject.MIN_FPS || fps > CinematicProject.MAX_FPS) {
            throw new IOException("Export fps must be within 1..240");
        }
        if (project.cameraKeys().size() < 2 || project.duration() <= 0.0) {
            throw new IOException("Project needs at least two camera keys before export");
        }
        int frames = frameCount(project.duration(), fps);
        Path base = gameDirectory.resolve("boombox").resolve("exports");
        String stem = (ProjectStore.isValidName(project.name()) ? project.name() : "shot")
                + "-" + STAMP.format(LocalDateTime.now());
        Path root = base.resolve(stem);
        int suffix = 2;
        while (Files.exists(root)) {
            root = base.resolve(stem + "-" + suffix++);
        }
        Path framesDir = root.resolve("frames");
        Files.createDirectories(framesDir);
        return new FrameExporter(root, framesDir, fps, frames);
    }

    public static int frameCount(double duration, double fps) throws IOException {
        if (!Double.isFinite(duration) || duration <= 0.0) {
            throw new IOException("Project duration must be positive");
        }
        double total = Math.max(1.0, Math.round(duration * fps));
        if (total > MAX_FRAMES) {
            throw new IOException("Export would need " + (long) total + " frames (max " + MAX_FRAMES + ")");
        }
        return (int) total;
    }

    public static String frameFileName(int index) {
        return String.format(Locale.ROOT, "frame_%06d.png", index);
    }

    public Path exportRoot() {
        return exportRoot;
    }

    public Path framesDir() {
        return framesDir;
    }

    public int totalFrames() {
        return totalFrames;
    }

    public static List<String> ffmpegCommand(double fps, Path framesDir, Path output) {
        String rate = fps == Math.rint(fps)
                ? Long.toString((long) fps)
                : String.format(Locale.ROOT, "%.3f", fps);
        return List.of(
                "ffmpeg", "-y",
                "-framerate", rate,
                "-i", framesDir.resolve("frame_%06d.png").toString(),
                "-c:v", "libx264",
                "-pix_fmt", "yuv420p",
                "-crf", "18",
                output.toString());
    }

    /** Requests a screenshot of the current frame; the index is the zero-based frame number. */
    public void capture(Minecraft client, int index) {
        if (cancelled) {
            return;
        }
        try {
            Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
                try {
                    writer.execute(() -> {
                        try {
                            if (!cancelled) {
                                image.writeToFile(framesDir.resolve(frameFileName(index)));
                            }
                        } catch (IOException exception) {
                            CelerantBoombox.LOGGER.error("[Boombox] Failed to write frame {}", index,
                                    exception);
                        } finally {
                            image.close();
                            frameFinished(client);
                        }
                    });
                } catch (RejectedExecutionException rejected) {
                    image.close();
                }
            });
        } catch (RuntimeException exception) {
            CelerantBoombox.LOGGER.error("[Boombox] Failed to capture frame {}", index, exception);
            try {
                writer.execute(() -> frameFinished(client));
            } catch (RejectedExecutionException ignored) {
                // export was cancelled
            }
        }
    }

    private void frameFinished(Minecraft client) {
        int done = completed.incrementAndGet();
        if (done == totalFrames && finishRequested) {
            maybeEncode(client);
        }
    }

    /** Marks the last capture as submitted and starts encoding once every PNG is on disk. */
    public void complete(Minecraft client) {
        finishRequested = true;
        try {
            writer.execute(() -> {
                if (completed.get() == totalFrames) {
                    maybeEncode(client);
                }
            });
        } catch (RejectedExecutionException ignored) {
            // cancelled
        }
    }

    public void cancel() {
        cancelled = true;
        try {
            writer.shutdown();
        } catch (RuntimeException ignored) {
            // already shut down
        }
    }

    private void maybeEncode(Minecraft client) {
        if (cancelled || !encoded.compareAndSet(false, true)) {
            return;
        }
        writer.shutdown();
        Path output = exportRoot.resolve("cinematic.mp4");
        String result;
        try {
            Process process = new ProcessBuilder(ffmpegCommand(fps, framesDir, output))
                    .redirectErrorStream(true)
                    .start();
            process.getInputStream().readAllBytes();
            int code = process.waitFor();
            if (code == 0 && Files.isRegularFile(output)) {
                result = "Export finished: " + output;
            } else {
                result = "ffmpeg exited with code " + code + "; PNG frames are in " + framesDir;
            }
        } catch (IOException exception) {
            result = "PNG frames saved to " + framesDir + " (ffmpeg not found: " + exception.getMessage() + ")";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            result = "Encoding interrupted; PNG frames are in " + framesDir;
        }
        String message = "[Boombox] " + result;
        if (client != null) {
            client.execute(() -> {
                if (client.player != null) {
                    client.player.sendSystemMessage(Component.literal(message));
                }
            });
        }
    }
}
