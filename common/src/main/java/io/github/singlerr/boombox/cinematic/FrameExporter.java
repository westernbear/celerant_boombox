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
import java.util.concurrent.locks.LockSupport;

import io.github.singlerr.boombox.CelerantBoombox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;

/**
 * Captures one PNG per captured frame while the cinematic controller steps the timeline at a fixed
 * rate, then hands the sequence to ffmpeg when it is installed. Render settings can add temporal
 * supersampling, aspect fit/crop, colour grading, fades, subtitles and an audio bed.
 */
public final class FrameExporter {
    public static final int MAX_FRAMES = 1_000_000;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private static final int WRITERS = Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, 8);
    private static final int MAX_WAITING = 4 * WRITERS;

    private final Path exportRoot;
    private final Path framesDir;
    private final double outputFps;
    private final double captureFps;
    private final int supersample;
    private final double rangeStart;
    private final double rangeEnd;
    private final int outputFrames;
    private final int totalFrames;
    private final List<String> encodeCommand;
    private final boolean keepFrames;
    private final AtomicInteger completed = new AtomicInteger();
    private final AtomicInteger waiting = new AtomicInteger();
    private final AtomicBoolean encoded = new AtomicBoolean();
    private final ExecutorService writer;
    private volatile boolean finishRequested;
    private volatile boolean cancelled;

    private FrameExporter(Path exportRoot, Path framesDir, double outputFps, int supersample,
            double rangeStart, double rangeEnd, int outputFrames, int totalFrames, List<String> encodeCommand,
            boolean keepFrames) {
        this.exportRoot = exportRoot;
        this.framesDir = framesDir;
        this.outputFps = outputFps;
        this.supersample = supersample;
        this.captureFps = outputFps * supersample;
        this.rangeStart = rangeStart;
        this.rangeEnd = rangeEnd;
        this.outputFrames = outputFrames;
        this.totalFrames = totalFrames;
        this.encodeCommand = encodeCommand;
        this.keepFrames = keepFrames;
        this.writer = Executors.newFixedThreadPool(WRITERS, task -> {
            Thread thread = new Thread(task, "Boombox frame writer");
            thread.setDaemon(true);
            return thread;
        });
    }

    public static FrameExporter create(Path gameDirectory, CinematicProject project, double fps)
            throws IOException {
        return create(gameDirectory, project, fps, 1920, 1080);
    }

    public static FrameExporter create(Path gameDirectory, CinematicProject project, double fps,
            int sourceWidth, int sourceHeight) throws IOException {
        if (!Double.isFinite(fps) || fps < CinematicProject.MIN_FPS || fps > CinematicProject.MAX_FPS) {
            throw new IOException("Export fps must be within 1..240");
        }
        int cameraKeys = 0;
        for (CameraTrack track : project.cameras()) {
            cameraKeys += track.keys().size();
        }
        if (cameraKeys < 2 || project.duration() <= 0.0 || !project.hasCameraContent()) {
            throw new IOException("Project needs at least two camera keys before export");
        }
        RenderSettings render = project.renderSettings();
        double duration = project.duration();
        double rangeStart = render.rangeStart();
        double rangeEnd = render.resolvedRangeEnd(duration);
        if (rangeStart >= duration - 1e-9) {
            throw new IOException("Export range starts after the project ends (" + rangeStart + "s >= "
                    + String.format(Locale.ROOT, "%.2fs", duration) + ")");
        }
        if (rangeEnd - rangeStart <= 1e-6) {
            throw new IOException("Export range is empty");
        }
        int supersample = render.supersample();
        double timeScale = project.timeScale();
        int frames = frameCount((rangeEnd - rangeStart) / timeScale, fps);
        if ((long) frames * supersample > MAX_FRAMES) {
            throw new IOException("Export would need " + ((long) frames * supersample)
                    + " captured frames (max " + MAX_FRAMES + ")");
        }
        int capturedFrames = frames * supersample;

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

        Path output = root.resolve("cinematic.mp4");
        Path audioFile = null;
        if (project.audioTrack() != null) {
            try {
                Path candidate = ProjectStore.resolveAudioPath(gameDirectory, project.audioTrack().file());
                if (Files.isRegularFile(candidate)) {
                    audioFile = candidate;
                } else {
                    CelerantBoombox.LOGGER.warn("[Boombox] Audio file not found, exporting without audio: {}",
                            candidate);
                }
            } catch (IOException exception) {
                CelerantBoombox.LOGGER.warn("[Boombox] Invalid audio path, exporting without audio: {}",
                        exception.getMessage());
            }
        }
        boolean hasSubtitles = !project.subtitles().isEmpty();
        if (hasSubtitles) {
            int playResX = render.effectiveWidth() > 0 ? render.effectiveWidth() : sourceWidth;
            int playResY = render.effectiveHeight() > 0 ? render.effectiveHeight() : sourceHeight;
            SubtitleWriter.write(project, root.resolve("captions.ass"), playResX, playResY);
        }
        List<String> command = FfmpegCommandBuilder.build(project, fps, framesDir, output, audioFile, hasSubtitles);
        return new FrameExporter(root, framesDir, fps, supersample, rangeStart, rangeEnd,
                frames, capturedFrames, command, render.keepFrames());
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

    public static int frameCount(double duration, double fps, int supersample) throws IOException {
        if (supersample < 1 || supersample > 8) {
            throw new IOException("Supersample must be within 1..8");
        }
        int frames = frameCount(duration, fps);
        if ((long) frames * supersample > MAX_FRAMES) {
            throw new IOException("Export would need " + ((long) frames * supersample)
                    + " captured frames (max " + MAX_FRAMES + ")");
        }
        return frames * supersample;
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

    /** Total captured PNG frames (output frames multiplied by the supersample factor). */
    public int totalFrames() {
        return totalFrames;
    }

    public int outputFrames() {
        return outputFrames;
    }

    public int supersample() {
        return supersample;
    }

    public double outputFps() {
        return outputFps;
    }

    public double captureFps() {
        return captureFps;
    }

    public double rangeStart() {
        return rangeStart;
    }

    public double rangeEnd() {
        return rangeEnd;
    }

    public List<String> encodeCommand() {
        return encodeCommand;
    }

    /** Legacy 1.0 ffmpeg command kept for API compatibility and simple frame-sequence encodes. */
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

    /** Requests a screenshot of the current frame; the index is the zero-based captured frame number. */
    public void capture(Minecraft client, int index) {
        if (cancelled) {
            return;
        }
        try {
            Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
                // Pictures come faster than they compress; without a limit a long film fills the memory.
                while (waiting.get() >= MAX_WAITING && !cancelled) {
                    LockSupport.parkNanos(500_000L);
                }
                waiting.incrementAndGet();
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
                            waiting.decrementAndGet();
                            frameFinished(client);
                        }
                    });
                } catch (RejectedExecutionException rejected) {
                    waiting.decrementAndGet();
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

    /** Deletes the PNG files this export wrote, and nothing else. */
    private void deleteFrames() throws IOException {
        for (int index = 0; index < totalFrames; index++) {
            Files.deleteIfExists(framesDir.resolve(frameFileName(index)));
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
            Process process = new ProcessBuilder(encodeCommand)
                    .directory(exportRoot.toFile())
                    .redirectErrorStream(true)
                    .start();
            process.getInputStream().readAllBytes();
            int code = process.waitFor();
            if (code == 0 && Files.isRegularFile(output)) {
                result = "Export finished: " + output;
                if (!keepFrames) {
                    deleteFrames();
                }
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
