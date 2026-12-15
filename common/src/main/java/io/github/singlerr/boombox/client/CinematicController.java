package io.github.singlerr.boombox.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.ExpressionKeyframe;
import io.github.singlerr.boombox.cinematic.FrameExporter;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Client-side cinematic state: recording, preview playback, and fixed-frame export. */
public final class CinematicController {
    private CinematicProject project = new CinematicProject("untitled");

    private boolean recording;
    private long recordStartNanos;

    private boolean playing;
    private boolean exporting;
    private long playStartNanos;
    private double exportFps = CinematicProject.DEFAULT_FPS;
    private int exportFrameIndex;
    private int exportTotalFrames;
    private FrameExporter exporter;

    private boolean cinematicModePrepared;
    private CameraType previousCameraType;
    private boolean hudHiddenByUs;
    private CelerantBridge.AvatarInfo savedAvatar;
    private String appliedExpressionKey;

    // Timeline editor preview: scrubs and plays the timeline without touching camera perspective or HUD.
    private boolean editorPreviewActive;
    private boolean editorPlaying;
    private long editorPlayStartNanos;
    private double editorPlayStartTime;
    private double editorPausedTime;
    private CelerantBridge.AvatarInfo editorSavedAvatar;

    public CinematicProject project() {
        return project;
    }

    public boolean isRecording() {
        return recording;
    }

    public boolean isPlaying() {
        return playing || exporting;
    }

    public boolean isExporting() {
        return exporting;
    }

    public double recordingElapsed() {
        return recording ? Math.max(0.0, (System.nanoTime() - recordStartNanos) / 1_000_000_000.0) : 0.0;
    }

    private Path gameDir(Minecraft client) {
        return client.gameDirectory.toPath();
    }

    // ---- project / recording commands ----

    public String newProject(String name) {
        if (!ProjectStore.isValidName(name)) {
            throw new IllegalArgumentException("Invalid project name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        Minecraft client = Minecraft.getInstance();
        if (playing || exporting) {
            stopPlayback(client, true);
        }
        recording = false;
        project = new CinematicProject(name);
        appliedExpressionKey = null;
        return "New project '" + name + "'";
    }

    public String saveProject() {
        if (!ProjectStore.isValidName(project.name())) {
            throw new IllegalStateException("Rename the project first: /boombox project save <name>");
        }
        try {
            ProjectStore.save(gameDir(Minecraft.getInstance()), project);
            return "Saved project '" + project.name() + "'";
        } catch (IOException exception) {
            throw new IllegalStateException(exception.getMessage());
        }
    }

    public String saveProjectAs(String name) {
        if (!ProjectStore.isValidName(name)) {
            throw new IllegalArgumentException("Invalid project name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        project.setName(name);
        return saveProject();
    }

    public String loadProject(String name) {
        Minecraft client = Minecraft.getInstance();
        if (recording) {
            throw new IllegalStateException("Stop recording first: /boombox record stop");
        }
        if (playing || exporting) {
            stopPlayback(client, true);
        }
        try {
            project = ProjectStore.load(gameDir(client), name);
            appliedExpressionKey = null;
            return "Loaded project '" + name + "' (" + project.cameraKeys().size() + " camera keys, "
                    + project.expressionKeys().size() + " expression keys)";
        } catch (IOException exception) {
            throw new IllegalStateException(exception.getMessage());
        }
    }

    public String listProjects() {
        List<String> names = ProjectStore.list(gameDir(Minecraft.getInstance()));
        return names.isEmpty() ? "No saved projects" : "Projects: " + String.join(", ", names);
    }

    public String startRecording(String name) {
        if (!ProjectStore.isValidName(name)) {
            throw new IllegalArgumentException("Invalid project name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            throw new IllegalStateException("Join a world first");
        }
        if (playing || exporting) {
            stopPlayback(client, true);
        }
        project = new CinematicProject(name);
        recordAvatarMetadata();
        recording = true;
        recordStartNanos = System.nanoTime();
        return "Recording '" + name + "'. Move the camera and use /boombox key; /boombox record stop saves.";
    }

    public String addCameraKey(Easing easing, float roll) {
        if (!recording) {
            throw new IllegalStateException("Not recording: /boombox record start <name>");
        }
        Minecraft client = Minecraft.getInstance();
        Camera camera = client.gameRenderer.mainCamera();
        double time = nextRecordingTime(project.cameraKeys().isEmpty() ? 0.0
                : project.cameraKeys().get(project.cameraKeys().size() - 1).time());
        float fov = Math.max(1.0F, Math.min(179.0F, camera.getFov()));
        CameraKeyframe key = new CameraKeyframe(time,
                camera.position().x, camera.position().y, camera.position().z,
                camera.yRot(), camera.xRot(), roll, fov, easing == null ? Easing.LINEAR : easing);
        project.addCameraKey(key);
        return String.format(Locale.ROOT, "Camera key #%d at %.2fs (fov %.1f, %s)",
                project.cameraKeys().size(), time, fov, key.easing());
    }

    public String addExpressionKey(String name, float weight) {
        if (!recording) {
            throw new IllegalStateException("Not recording: /boombox record start <name>");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Expression name is required");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Expression weight must be within 0..1");
        }
        double time = nextRecordingTime(project.expressionKeys().isEmpty() ? 0.0
                : project.expressionKeys().get(project.expressionKeys().size() - 1).time());
        ExpressionKeyframe key = new ExpressionKeyframe(time, name, weight);
        project.addExpressionKey(key);
        boolean applied;
        if (key.clears()) {
            applied = CelerantBridge.clearExpression();
        } else {
            applied = CelerantBridge.applyExpression(key.name(), key.weight());
        }
        String suffix = applied ? "" : " (Celerant could not apply it now)";
        return String.format(Locale.ROOT, "Expression key #%d at %.2fs: %s %.2f%s",
                project.expressionKeys().size(), time, key.name(), key.weight(), suffix);
    }

    public String addClearExpressionKey() {
        if (!recording) {
            throw new IllegalStateException("Not recording: /boombox record start <name>");
        }
        double time = nextRecordingTime(project.expressionKeys().isEmpty() ? 0.0
                : project.expressionKeys().get(project.expressionKeys().size() - 1).time());
        project.addExpressionKey(new ExpressionKeyframe(time, "", 0.0F));
        CelerantBridge.clearExpression();
        return String.format(Locale.ROOT, "Expression clear key #%d at %.2fs",
                project.expressionKeys().size(), time);
    }

    private double nextRecordingTime(double lastTime) {
        double time = recordingElapsed();
        if (time <= lastTime) {
            time = lastTime + 0.001;
        }
        return time;
    }

    private void recordAvatarMetadata() {
        CelerantBridge.readAvatar().ifPresent(info ->
                project.setAvatarMetadata(info.path(), info.scale()));
    }

    public String stopRecording() {
        if (!recording) {
            throw new IllegalStateException("Not recording");
        }
        recording = false;
        recordAvatarMetadata();
        if (project.cameraKeys().isEmpty() && project.expressionKeys().isEmpty()) {
            return "Recording stopped; project was empty and not saved";
        }
        try {
            ProjectStore.save(gameDir(Minecraft.getInstance()), project);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save project: " + exception.getMessage());
        }
        return String.format(Locale.ROOT, "Saved '%s': %d camera keys, %d expression keys, %.2fs",
                project.name(), project.cameraKeys().size(), project.expressionKeys().size(),
                project.duration());
    }

    // ---- timeline editor preview ----

    public boolean isEditorPreviewActive() {
        return editorPreviewActive;
    }

    public boolean isEditorPlaying() {
        return editorPreviewActive && editorPlaying;
    }

    /** Current editor playhead time in seconds (paused scrub position or running preview). */
    public double editorTime() {
        if (!editorPreviewActive) {
            return 0.0;
        }
        if (!editorPlaying) {
            return editorPausedTime;
        }
        double elapsed = Math.max(0.0, (System.nanoTime() - editorPlayStartNanos) / 1_000_000_000.0);
        return editorPlayStartTime + elapsed;
    }

    public void beginEditorPreview() {
        if (editorPreviewActive) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (playing || exporting) {
            stopPlayback(client, true);
        }
        editorPreviewActive = true;
        editorPlaying = false;
        editorPausedTime = 0.0;
        editorSavedAvatar = CelerantBridge.readAvatar().orElse(null);
        if (editorSavedAvatar != null && !editorSavedAvatar.enabled()) {
            CelerantBridge.setAvatarEnabled(true);
        }
        appliedExpressionKey = null;
    }

    /** Pauses editor playback and positions the timeline at {@code time} (seconds). */
    public void editorScrub(double time) {
        if (!editorPreviewActive) {
            return;
        }
        editorPlaying = false;
        editorPausedTime = Math.max(0.0, time);
    }

    public void editorPlayFrom(double time) {
        if (!editorPreviewActive) {
            return;
        }
        editorPlaying = true;
        editorPlayStartTime = Math.max(0.0, time);
        editorPlayStartNanos = System.nanoTime();
    }

    public void editorPause() {
        if (!editorPreviewActive || !editorPlaying) {
            return;
        }
        editorPausedTime = editorTime();
        editorPlaying = false;
    }

    public void endEditorPreview(Minecraft client) {
        if (!editorPreviewActive) {
            return;
        }
        editorPreviewActive = false;
        editorPlaying = false;
        editorPausedTime = 0.0;
        if (editorSavedAvatar != null) {
            if (editorSavedAvatar.expression() != null && editorSavedAvatar.expressionWeight() > 0.0F) {
                CelerantBridge.applyExpression(editorSavedAvatar.expression(), editorSavedAvatar.expressionWeight());
            } else {
                CelerantBridge.clearExpression();
            }
            if (!editorSavedAvatar.enabled()) {
                CelerantBridge.setAvatarEnabled(false);
            }
        } else {
            CelerantBridge.clearExpression();
        }
        editorSavedAvatar = null;
        appliedExpressionKey = null;
    }

    /** Captures the player's real camera view, ignoring any editor preview camera override. */
    public CameraSample liveCameraSample(Minecraft client) {
        if (client == null || client.player == null) {
            return null;
        }
        LocalPlayer player = client.player;
        Vec3 eye = player.getEyePosition();
        float fov = 70.0F;
        try {
            Integer value = client.options.fov().get();
            if (value != null) {
                fov = value.floatValue();
            }
        } catch (RuntimeException ignored) {
            // keep fallback fov
        }
        fov = Math.max(1.0F, Math.min(179.0F, fov));
        return new CameraSample(eye.x, eye.y, eye.z, player.getYRot(), player.getXRot(), 0.0F, fov);
    }

    // ---- playback / export ----

    public String startPlayback() {
        if (recording) {
            throw new IllegalStateException("Stop recording before playing");
        }
        if (playing || exporting) {
            throw new IllegalStateException("Already playing; use /boombox stop");
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            throw new IllegalStateException("Join a world first");
        }
        if (project.sampleCamera(0.0).isEmpty()) {
            throw new IllegalStateException("Project has no camera keys");
        }
        if (editorPreviewActive) {
            endEditorPreview(client);
        }
        prepareCinematicMode(client);
        playing = true;
        exporting = false;
        playStartNanos = System.nanoTime();
        if (project.duration() <= 0.0) {
            return "Playing still shot '" + project.name() + "'; use /boombox stop when done";
        }
        return String.format(Locale.ROOT, "Playing '%s' (%.2fs); /boombox stop ends preview",
                project.name(), project.duration());
    }

    public String startExport(double fps) {
        if (recording) {
            throw new IllegalStateException("Stop recording before exporting");
        }
        if (playing || exporting) {
            throw new IllegalStateException("Already playing; use /boombox stop");
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            throw new IllegalStateException("Join a world first");
        }
        double useFps = fps > 0.0 ? fps : project.fps();
        if (!Double.isFinite(useFps) || useFps < CinematicProject.MIN_FPS || useFps > CinematicProject.MAX_FPS) {
            throw new IllegalArgumentException("Export fps must be within 1..240");
        }
        FrameExporter created;
        try {
            created = FrameExporter.create(gameDir(client), project, useFps);
        } catch (IOException exception) {
            throw new IllegalStateException(exception.getMessage());
        }
        if (editorPreviewActive) {
            endEditorPreview(client);
        }
        prepareCinematicMode(client);
        exporter = created;
        exportFps = useFps;
        exportTotalFrames = created.totalFrames();
        exportFrameIndex = 0;
        playing = true;
        exporting = true;
        return String.format(Locale.ROOT, "Exporting '%s': %d frames at %.0f fps -> %s",
                project.name(), exportTotalFrames, useFps, created.exportRoot());
    }

    public String stopAnything(Minecraft client) {
        if (recording) {
            return stopRecording();
        }
        if (playing || exporting) {
            boolean wasExporting = exporting;
            stopPlayback(client, true);
            return wasExporting ? "Export cancelled" : "Playback stopped";
        }
        return "Nothing is playing or recording";
    }

    private void prepareCinematicMode(Minecraft client) {
        if (cinematicModePrepared) {
            return;
        }
        cinematicModePrepared = true;
        previousCameraType = client.options.getCameraType();
        if (previousCameraType.isFirstPerson()) {
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (!client.gui.hud.isHidden()) {
            client.gui.hud.toggle();
            hudHiddenByUs = true;
        }
        savedAvatar = CelerantBridge.readAvatar().orElse(null);
        if (savedAvatar != null && !savedAvatar.enabled()) {
            CelerantBridge.setAvatarEnabled(true);
        }
        appliedExpressionKey = null;
    }

    private void restoreCinematicMode(Minecraft client) {
        if (!cinematicModePrepared) {
            return;
        }
        cinematicModePrepared = false;
        if (previousCameraType != null) {
            client.options.setCameraType(previousCameraType);
        }
        if (hudHiddenByUs && client.gui.hud.isHidden()) {
            client.gui.hud.toggle();
        }
        hudHiddenByUs = false;
        if (savedAvatar != null) {
            if (savedAvatar.expression() != null && savedAvatar.expressionWeight() > 0.0F) {
                CelerantBridge.applyExpression(savedAvatar.expression(), savedAvatar.expressionWeight());
            } else {
                CelerantBridge.clearExpression();
            }
            if (!savedAvatar.enabled()) {
                CelerantBridge.setAvatarEnabled(false);
            }
        } else {
            CelerantBridge.clearExpression();
        }
        savedAvatar = null;
        appliedExpressionKey = null;
    }

    private void stopPlayback(Minecraft client, boolean cancelExporter) {
        playing = false;
        exporting = false;
        exportFrameIndex = 0;
        exportTotalFrames = 0;
        FrameExporter current = exporter;
        exporter = null;
        if (current != null && cancelExporter) {
            current.cancel();
        }
        restoreCinematicMode(client);
    }

    public void tick(Minecraft client) {
        if (!playing && !exporting) {
            return;
        }
        if (client.player == null || client.level == null) {
            stopPlayback(client, true);
            return;
        }
        if (playing && !exporting && currentTime() >= project.duration()) {
            stopPlayback(client, false);
            message(client, "Preview finished");
        }
    }

    private double currentTime() {
        if (exporting) {
            return exportFps <= 0.0 ? 0.0 : exportFrameIndex / exportFps;
        }
        return Math.max(0.0, (System.nanoTime() - playStartNanos) / 1_000_000_000.0);
    }

    /** Time of the camera/expression timeline currently being displayed, or null when idle. */
    private Double activeSampleTime() {
        if (playing || exporting) {
            return currentTime();
        }
        if (editorPreviewActive) {
            return editorTime();
        }
        return null;
    }

    /** Pure read used by the FOV injection. */
    public CameraSample cameraSample() {
        Double time = activeSampleTime();
        if (time == null) {
            return null;
        }
        return project.sampleCamera(time).orElse(null);
    }

    /** Called once per frame before the camera transform is applied; also syncs expressions. */
    public CameraSample cameraSampleAndSync() {
        Double time = activeSampleTime();
        if (time == null) {
            return null;
        }
        syncExpression(time);
        return project.sampleCamera(time).orElse(null);
    }

    private void syncExpression(double time) {
        ExpressionKeyframe key = project.expressionAt(time).orElse(null);
        String id = key == null ? "<none>" : key.name() + "|" + key.weight();
        if (id.equals(appliedExpressionKey)) {
            return;
        }
        appliedExpressionKey = id;
        if (key == null || key.clears()) {
            CelerantBridge.clearExpression();
        } else {
            CelerantBridge.applyExpression(key.name(), key.weight());
        }
    }

    /** Called by the Minecraft mixin after each rendered frame. */
    public void afterFrame(Minecraft client) {
        if (!exporting || !playing) {
            return;
        }
        if (exportFrameIndex < exportTotalFrames) {
            FrameExporter current = exporter;
            if (current != null) {
                current.capture(client, exportFrameIndex);
            }
            exportFrameIndex++;
        }
        if (exportFrameIndex >= exportTotalFrames) {
            FrameExporter finished = exporter;
            exporter = null;
            playing = false;
            exporting = false;
            int frames = exportTotalFrames;
            exportFrameIndex = 0;
            exportTotalFrames = 0;
            restoreCinematicMode(client);
            if (finished != null) {
                finished.complete(client);
            }
            message(client, "Captured " + frames + " frames; encoding started");
        }
    }

    public String status() {
        StringBuilder builder = new StringBuilder();
        builder.append("Project '").append(project.name()).append("': ")
                .append(project.cameraKeys().size()).append(" camera keys, ")
                .append(project.expressionKeys().size()).append(" expression keys, ")
                .append(String.format(Locale.ROOT, "duration %.2fs, fps %.0f", project.duration(), project.fps()));
        if (recording) {
            builder.append(String.format(Locale.ROOT, ", RECORDING %.2fs", recordingElapsed()));
        } else if (exporting) {
            builder.append(", EXPORTING ").append(exportFrameIndex).append("/").append(exportTotalFrames);
        } else if (playing) {
            builder.append(String.format(Locale.ROOT, ", PLAYING %.2fs", currentTime()));
        } else {
            builder.append(", idle");
        }
        builder.append(CelerantBridge.available() ? "; Celerant detected" : "; Celerant not detected");
        CelerantBridge.readAvatar().ifPresent(info -> {
            builder.append("; avatar ");
            builder.append(info.path() == null ? "(none)" : fileName(info.path()));
            builder.append(info.enabled() ? " (enabled)" : " (disabled)");
            builder.append(String.format(Locale.ROOT, " scale %.2f", info.scale()));
            if (info.expression() != null) {
                builder.append(" expression ").append(info.expression())
                        .append(String.format(Locale.ROOT, " %.2f", info.expressionWeight()));
            }
        });
        return builder.toString();
    }

    private static String fileName(String path) {
        try {
            Path fileName = Path.of(path).getFileName();
            return fileName == null ? path : fileName.toString();
        } catch (RuntimeException exception) {
            return path;
        }
    }

    private static void message(Minecraft client, String text) {
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("[Boombox] " + text));
        }
    }
}
