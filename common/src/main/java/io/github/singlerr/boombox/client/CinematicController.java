package io.github.singlerr.boombox.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleConsumer;

import io.github.singlerr.boombox.cinematic.AudioTrack;
import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CameraRigState;
import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.CameraTrack;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.ExpressionKeyframe;
import io.github.singlerr.boombox.cinematic.ExpressionState;
import io.github.singlerr.boombox.cinematic.FilmClock;
import io.github.singlerr.boombox.cinematic.FocusKeyframe;
import io.github.singlerr.boombox.cinematic.FrameExporter;
import io.github.singlerr.boombox.cinematic.HitKeyframe;
import io.github.singlerr.boombox.cinematic.IkTarget;
import io.github.singlerr.boombox.cinematic.LipSyncGenerator;
import io.github.singlerr.boombox.cinematic.Marker;
import io.github.singlerr.boombox.cinematic.PlayerAnchor;
import io.github.singlerr.boombox.cinematic.PoseKeyframe;
import io.github.singlerr.boombox.cinematic.PoseLibrary;
import io.github.singlerr.boombox.cinematic.PoseState;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import io.github.singlerr.boombox.cinematic.RagdollKeyframe;
import io.github.singlerr.boombox.cinematic.RenderSettings;
import io.github.singlerr.boombox.cinematic.ShakeSettings;
import io.github.singlerr.boombox.cinematic.Shot;
import io.github.singlerr.boombox.cinematic.SpeedKeyframe;
import io.github.singlerr.boombox.cinematic.Subsequence;
import io.github.singlerr.boombox.cinematic.SubtitleCue;
import io.github.singlerr.boombox.cinematic.Take;
import io.github.singlerr.boombox.cinematic.TakeCue;
import io.github.singlerr.boombox.cinematic.TakeStore;
import io.github.singlerr.boombox.cinematic.TitleLayout;
import io.github.singlerr.boombox.cinematic.TargetProvider;
import io.github.singlerr.boombox.cinematic.TwoBoneIk;
import io.github.singlerr.boombox.cinematic.VmdImporter;
import io.github.singlerr.boombox.cinematic.WavAudio;
import io.github.singlerr.boombox.cinematic.WorldClip;
import io.github.singlerr.boombox.cinematic.WorldClipStore;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Client-side cinematic state: recording, preview playback, and fixed-frame export. */
public final class CinematicController {
    static final double COUNT_IN = 3.0;
    /** Seconds of hand movement on each side that make one key of a hand-held shot. */
    static final double SMOOTHING = 0.3;

    private CinematicProject project = new CinematicProject("untitled");

    private boolean recording;
    private long recordStartNanos;
    private String recordingCamera = CinematicProject.MAIN_CAMERA;

    private boolean playing;
    private static final int SETTLE_PICTURES = 12;
    private boolean exporting;
    private long playStartNanos;
    private double exportFps = CinematicProject.DEFAULT_FPS;
    private int exportFrameIndex;
    /** Pictures that are drawn again after a cut but not kept, while the film stands still. */
    private int settlePictures;
    private boolean settling;
    private int exportTotalFrames;
    private int exportSupersample = 1;
    private double exportRangeStart = 0.0;
    private double exportTimeScale = 1.0;
    private FrameExporter exporter;
    private final Set<Integer> firedMarkers = new HashSet<>();
    private final PreviewAudioPlayer audioPlayer = new PreviewAudioPlayer();
    private boolean audioPreviewStarted;
    private final Deque<String> renderQueue = new ArrayDeque<>();
    private boolean queueRunning;
    private double queueFps = 0.0;
    private CinematicProject queueReturnProject;

    private boolean cinematicModePrepared;
    private CameraType previousCameraType;
    private boolean hudHiddenByUs;
    private CelerantBridge.AvatarInfo savedAvatar;
    private String appliedExpressionKey;
    private String appliedPoseKey;
    private Boolean savedSpringBonesEnabled;
    private final CameraRigState cameraRigState = new CameraRigState();
    private final FilmClock filmClock = new FilmClock();
    private DoubleConsumer frameListener;

    /** Set while the live VR body or the handheld camera is recorded; the timeline plays along. */
    private TakeRecorder takeRecorder;
    /** The takes of the project by name, read before anything plays them. */
    private final Map<String, Take> loadedTakes = new HashMap<>();
    /** What the avatar shows instead of the player, or null. */
    private Take.Frame shownTake;
    /** The pose object Celerant holds for {@link #shownTake}. Any other one comes from live VR. */
    private Object takePose;

    // Timeline editor preview: scrubs and plays the timeline without touching camera perspective or HUD.
    private boolean editorPreviewActive;
    private boolean editorPlaying;
    private long editorPlayStartNanos;
    private double editorPlayStartTime;
    private double editorPausedTime;
    private CelerantBridge.AvatarInfo editorSavedAvatar;
    private Boolean editorSavedSpringBonesEnabled;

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

    public String recordingCamera() {
        return recordingCamera;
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
        cancelRenderQueue(client);
        recording = false;
        recordingCamera = CinematicProject.MAIN_CAMERA;
        audioPlayer.stop();
        audioPreviewStarted = false;
        project = new CinematicProject(name);
        appliedExpressionKey = null;
        appliedPoseKey = null;
        cameraRigState.reset();
        firedMarkers.clear();
        return "New project '" + name + "'";
    }

    /** Replaces the live project (used by editor undo/redo). Only valid while idle. */
    public void replaceProject(CinematicProject replacement) {
        if (replacement == null) {
            throw new IllegalArgumentException("Project must not be null");
        }
        Minecraft client = Minecraft.getInstance();
        if (recording) {
            throw new IllegalStateException("Stop recording first: /boombox record stop");
        }
        cancelRenderQueue(client);
        if (playing || exporting) {
            stopPlayback(client, true);
        }
        audioPlayer.stop();
        audioPreviewStarted = false;
        project = replacement;
        if (project.camera(recordingCamera) == null) {
            recordingCamera = CinematicProject.MAIN_CAMERA;
        }
        appliedExpressionKey = null;
        appliedPoseKey = null;
        cameraRigState.reset();
        firedMarkers.clear();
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
        cancelRenderQueue(client);
        if (playing || exporting) {
            stopPlayback(client, true);
        }
        try {
            project = ProjectStore.load(gameDir(client), name);
            recordingCamera = CinematicProject.MAIN_CAMERA;
            audioPlayer.stop();
            audioPreviewStarted = false;
            appliedExpressionKey = null;
            appliedPoseKey = null;
            cameraRigState.reset();
            firedMarkers.clear();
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
        cancelRenderQueue(client);
        if (playing || exporting) {
            stopPlayback(client, true);
        }
        project = new CinematicProject(name);
        recordingCamera = CinematicProject.MAIN_CAMERA;
        firedMarkers.clear();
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
        CameraTrack target = project.requireCamera(recordingCamera);
        double lastTime = target.keys().isEmpty() ? 0.0 : target.keys().get(target.keys().size() - 1).time();
        double time = nextRecordingTime(lastTime);
        float fov = Math.max(1.0F, Math.min(179.0F, camera.getFov()));
        CameraKeyframe key = new CameraKeyframe(time,
                camera.position().x, camera.position().y, camera.position().z,
                camera.yRot(), camera.xRot(), roll, fov, easing == null ? Easing.LINEAR : easing);
        project.addCameraKey(recordingCamera, key);
        if (CinematicProject.MAIN_CAMERA.equals(recordingCamera)) {
            return String.format(Locale.ROOT, "Camera key #%d at %.2fs (fov %.1f, %s)",
                    target.keys().size(), time, fov, key.easing());
        }
        return String.format(Locale.ROOT, "Camera '%s' key #%d at %.2fs (fov %.1f, %s)",
                recordingCamera, target.keys().size(), time, fov, key.easing());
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

    public String addTimedExpressionKey(String name, float weight, double duration, double fadeIn, double fadeOut) {
        if (!recording) {
            throw new IllegalStateException("Not recording: /boombox record start <name>");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Expression name is required");
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Expression weight must be within 0..1");
        }
        if (!Double.isFinite(duration) || duration <= 0.0) {
            throw new IllegalArgumentException("Expression duration must be > 0");
        }
        if (!Double.isFinite(fadeIn) || fadeIn < 0.0 || !Double.isFinite(fadeOut) || fadeOut < 0.0) {
            throw new IllegalArgumentException("Expression fades must be >= 0");
        }
        double lastTime = project.expressionKeys().isEmpty() ? 0.0
                : project.expressionKeys().get(project.expressionKeys().size() - 1).time();
        double time = nextRecordingTime(lastTime);
        ExpressionKeyframe key = new ExpressionKeyframe(time, name, weight, duration, fadeIn, fadeOut);
        project.addExpressionKey(key);
        ExpressionState now = project.expressionStateAt(time);
        boolean applied = CelerantBridge.applyExpressionState(now);
        String suffix = applied ? "" : " (Celerant could not apply it now)";
        return String.format(Locale.ROOT, "Timed expression key #%d at %.2fs: %s %.2f for %.2fs%s",
                project.expressionKeys().size(), time, key.name(), key.weight(), duration, suffix);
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
        return editorPlayStartTime + elapsed * project.timeScale();
    }

    public void beginEditorPreview() {
        if (editorPreviewActive) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (playing || exporting) {
            stopPlayback(client, true);
        }
        try {
            loadTakes();
        } catch (IllegalStateException exception) {
            message(client, exception.getMessage());
        }
        editorPreviewActive = true;
        leaveFirstPerson(client);
        editorPlaying = false;
        editorPausedTime = 0.0;
        editorSavedAvatar = CelerantBridge.readAvatar().orElse(null);
        if (editorSavedAvatar != null && !editorSavedAvatar.enabled()) {
            CelerantBridge.setAvatarEnabled(true);
        }
        editorSavedSpringBonesEnabled = CelerantBridge.springBonesEnabled().orElse(null);
        CelerantBridge.setSpringBonesEnabled(true);
        appliedExpressionKey = null;
        appliedPoseKey = null;
    }

    /** Pauses editor playback and positions the timeline at {@code time} (seconds). */
    public void editorScrub(double time) {
        if (!editorPreviewActive) {
            return;
        }
        editorPlaying = false;
        editorPausedTime = Math.max(0.0, time);
        cameraRigState.reset();
        audioPlayer.stop();
        audioPreviewStarted = false;
    }

    public void editorPlayFrom(double time) {
        if (!editorPreviewActive) {
            return;
        }
        editorPlaying = true;
        editorPlayStartTime = Math.max(0.0, time);
        editorPlayStartNanos = System.nanoTime();
        cameraRigState.reset();
        audioPlayer.stop();
        audioPreviewStarted = false;
        maybeStartAudio(Minecraft.getInstance(), editorPlayStartTime);
    }

    public void editorPause() {
        if (!editorPreviewActive || !editorPlaying) {
            return;
        }
        editorPausedTime = editorTime();
        editorPlaying = false;
        audioPlayer.stop();
        audioPreviewStarted = false;
    }

    public void endEditorPreview(Minecraft client) {
        if (!editorPreviewActive) {
            return;
        }
        editorPreviewActive = false;
        client.options.setCameraType(previousCameraType);
        editorPlaying = false;
        editorPausedTime = 0.0;
        audioPlayer.stop();
        audioPreviewStarted = false;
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
        shownTake = null;
        takePose = null;
        CelerantBridge.clearPose();
        if (editorSavedSpringBonesEnabled != null) {
            CelerantBridge.setSpringBonesEnabled(editorSavedSpringBonesEnabled);
        }
        WorldReplay.endPlayback(client);
        editorSavedSpringBonesEnabled = null;
        editorSavedAvatar = null;
        appliedExpressionKey = null;
        appliedPoseKey = null;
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
        if (project.sampleCamera(0.0).isEmpty() && project.takeNames().isEmpty()) {
            throw new IllegalStateException("Project has no camera keys");
        }
        beginPlayback(client, System.nanoTime());
        maybeStartAudio(client, 0.0);
        if (project.duration() <= 0.0) {
            return "Playing still shot '" + project.name() + "'; use /boombox stop when done";
        }
        return String.format(Locale.ROOT, "Playing '%s' (%.2fs); /boombox stop ends preview",
                project.name(), project.duration());
    }

    private void beginPlayback(Minecraft client, long startNanos) {
        loadTakes();
        if (editorPreviewActive) {
            endEditorPreview(client);
        }
        prepareCinematicMode(client);
        playing = true;
        exporting = false;
        firedMarkers.clear();
        audioPlayer.stop();
        audioPreviewStarted = false;
        cameraRigState.reset();
        playStartNanos = startNanos;
    }

    /** In VR the window's own picture holds the menus only; an export would save black frames. */
    private static void requireFlatScreen() {
        if (VivecraftBridge.active()) {
            throw new IllegalStateException("Turn VR off to export; takes and hand-held shots play the same without it");
        }
    }

    public String startExport(double fps) {
        requireFlatScreen();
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
        loadTakes();
        FrameExporter created;
        try {
            created = FrameExporter.create(gameDir(client), project, useFps,
                    client.getWindow().getWidth(), client.getWindow().getHeight());
        } catch (IOException exception) {
            throw new IllegalStateException(exception.getMessage());
        }
        if (editorPreviewActive) {
            endEditorPreview(client);
        }
        prepareCinematicMode(client);
        cameraRigState.reset();
        exporter = created;
        exportFps = useFps;
        exportSupersample = created.supersample();
        exportRangeStart = created.rangeStart();
        exportTimeScale = project.timeScale();
        exportTotalFrames = created.totalFrames();
        exportFrameIndex = 0;
        settlePictures = SETTLE_PICTURES;
        settling = false;
        playing = true;
        exporting = true;
        firedMarkers.clear();
        String supersampleNote = exportSupersample > 1 ? " (supersample x" + exportSupersample + ")" : "";
        return String.format(Locale.ROOT, "Exporting '%s': %d frames at %.0f fps%s -> %s",
                project.name(), exportTotalFrames, useFps, supersampleNote, created.exportRoot());
    }

    public String stopAnything(Minecraft client) {
        if (recording) {
            return stopRecording();
        }
        if (takeRecorder != null) {
            return stopTake();
        }
        if (playing || exporting) {
            boolean wasExporting = exporting;
            boolean wasQueue = queueRunning;
            stopPlayback(client, true);
            if (wasQueue) {
                return "Render queue cancelled";
            }
            return wasExporting ? "Export cancelled" : "Playback stopped";
        }
        if (queueRunning) {
            cancelRenderQueue(client);
            return "Render queue cancelled";
        }
        return "Nothing is playing or recording";
    }

    // ---- batch render queue ----

    public boolean isQueueRunning() {
        return queueRunning;
    }

    public String queueAdd(String projectName) {
        if (!ProjectStore.isValidName(projectName)) {
            throw new IllegalArgumentException("Invalid project name (use 1-64 letters, digits, '_' or '-'): " + projectName);
        }
        Path path;
        try {
            path = ProjectStore.pathFor(gameDir(Minecraft.getInstance()), projectName);
        } catch (IOException exception) {
            throw new IllegalArgumentException(exception.getMessage());
        }
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("Project not found: " + projectName);
        }
        if (renderQueue.contains(projectName)) {
            return "Already queued: " + projectName;
        }
        renderQueue.addLast(projectName);
        return "Queued '" + projectName + "' (" + renderQueue.size() + " job(s))";
    }

    public String queueList() {
        if (renderQueue.isEmpty()) {
            return queueRunning ? "Render queue is running (no waiting jobs)" : "Render queue is empty";
        }
        return "Render queue: " + String.join(", ", renderQueue) + (queueRunning ? " (running)" : "");
    }

    public String queueClear() {
        int count = renderQueue.size();
        renderQueue.clear();
        return "Cleared " + count + " queued job(s)";
    }

    public String queueStart(double fps) {
        requireFlatScreen();
        if (recording) {
            throw new IllegalStateException("Stop recording before starting the render queue");
        }
        if (playing || exporting || queueRunning) {
            throw new IllegalStateException("Already playing or exporting; use /boombox stop");
        }
        if (fps > 0.0 && (!Double.isFinite(fps) || fps < CinematicProject.MIN_FPS || fps > CinematicProject.MAX_FPS)) {
            throw new IllegalArgumentException("Export fps must be within 1..240");
        }
        if (renderQueue.isEmpty()) {
            throw new IllegalStateException("Render queue is empty; add jobs with /boombox queue add <project>");
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            throw new IllegalStateException("Join a world first");
        }
        queueRunning = true;
        queueFps = fps;
        queueReturnProject = project;
        String message = startNextQueued(client);
        if (!queueRunning) {
            message(client, "Render queue finished");
        }
        return message;
    }

    private String startNextQueued(Minecraft client) {
        while (!renderQueue.isEmpty()) {
            String name = renderQueue.removeFirst();
            CinematicProject loaded;
            try {
                loaded = ProjectStore.load(gameDir(client), name);
            } catch (IOException exception) {
                message(client, "Queue skipped '" + name + "': " + exception.getMessage());
                continue;
            }
            project = loaded;
            recordingCamera = CinematicProject.MAIN_CAMERA;
            appliedExpressionKey = null;
            appliedPoseKey = null;
            firedMarkers.clear();
            audioPlayer.stop();
            audioPreviewStarted = false;
            try {
                String started = startExport(queueFps);
                return "Queue job '" + name + "': " + started;
            } catch (RuntimeException exception) {
                message(client, "Queue skipped '" + name + "': " + exception.getMessage());
            }
        }
        finishRenderQueue(client);
        return "Render queue finished";
    }

    private void finishRenderQueue(Minecraft client) {
        queueRunning = false;
        queueFps = 0.0;
        renderQueue.clear();
        if (queueReturnProject != null) {
            project = queueReturnProject;
            queueReturnProject = null;
            recordingCamera = CinematicProject.MAIN_CAMERA;
            appliedExpressionKey = null;
            appliedPoseKey = null;
            firedMarkers.clear();
        }
    }

    private void cancelRenderQueue(Minecraft client) {
        if (!queueRunning && renderQueue.isEmpty() && queueReturnProject == null) {
            return;
        }
        boolean wasRunning = queueRunning;
        finishRenderQueue(client);
        if (wasRunning) {
            audioPlayer.stop();
            audioPreviewStarted = false;
        }
    }

    /**
     * In first person the game draws only the arms or a headless body, and puts it where the film camera is. In VR the
     * film camera has a view of its own, so performers keep their own body in the headset unless a take wears it.
     */
    private void leaveFirstPerson(Minecraft client) {
        previousCameraType = client.options.getCameraType();
        boolean performs = VivecraftBridge.active() && (recordsBody() || project.takeNames().isEmpty());
        if (previousCameraType.isFirstPerson() && !performs) {
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    private void prepareCinematicMode(Minecraft client) {
        if (cinematicModePrepared) {
            return;
        }
        cinematicModePrepared = true;
        leaveFirstPerson(client);
        // A recording is no picture yet, and its performer needs to see the count-in.
        if (!client.gui.hud.isHidden() && takeRecorder == null) {
            client.gui.hud.toggle();
            hudHiddenByUs = true;
        }
        savedAvatar = CelerantBridge.readAvatar().orElse(null);
        if (savedAvatar != null && !savedAvatar.enabled()) {
            CelerantBridge.setAvatarEnabled(true);
        }
        savedSpringBonesEnabled = CelerantBridge.springBonesEnabled().orElse(null);
        CelerantBridge.setSpringBonesEnabled(true);
        appliedExpressionKey = null;
        appliedPoseKey = null;
    }

    private void restoreCinematicMode(Minecraft client) {
        if (!cinematicModePrepared) {
            return;
        }
        cinematicModePrepared = false;
        client.options.setCameraType(previousCameraType);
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
        shownTake = null;
        takePose = null;
        CelerantBridge.clearPose();
        VivecraftBridge.releaseCamera();
        WorldReplay.endPlayback(client);
        if (savedSpringBonesEnabled != null) {
            CelerantBridge.setSpringBonesEnabled(savedSpringBonesEnabled);
        }
        savedSpringBonesEnabled = null;
        savedAvatar = null;
        appliedExpressionKey = null;
        appliedPoseKey = null;
    }

    private void stopPlayback(Minecraft client, boolean cancelExporter) {
        TakeRecorder interrupted = takeRecorder;
        takeRecorder = null;
        if (interrupted != null) {
            try {
                message(client, finishTake(interrupted));
            } catch (RuntimeException exception) {
                message(client, exception.getMessage());
            }
        }
        playing = false;
        exporting = false;
        exportFrameIndex = 0;
        exportTotalFrames = 0;
        exportSupersample = 1;
        exportRangeStart = 0.0;
        exportTimeScale = 1.0;
        audioPlayer.stop();
        audioPreviewStarted = false;
        cameraRigState.reset();
        firedMarkers.clear();
        FrameExporter current = exporter;
        exporter = null;
        if (current != null && cancelExporter) {
            current.cancel();
        }
        restoreCinematicMode(client);
        if (queueRunning) {
            if (cancelExporter) {
                cancelRenderQueue(client);
            } else if (current != null) {
                client.execute(() -> {
                    if (queueRunning) {
                        startNextQueued(client);
                    }
                });
            }
        }
    }

    public void tick(Minecraft client) {
        if (!playing && !exporting) {
            return;
        }
        if (client.player == null || client.level == null) {
            stopPlayback(client, true);
            return;
        }
        if (takeRecorder != null) {
            if (takeRecorder.full() || audioPlayer.finished()) {
                stopPlayback(client, false);
            }
        } else if (playing && !exporting && currentTime() >= project.duration()) {
            stopPlayback(client, false);
            message(client, "Preview finished");
        }
    }

    private double currentTime() {
        if (exporting) {
            double captureFps = exportFps * Math.max(1, exportSupersample);
            return exportRangeStart + (captureFps <= 0.0 ? 0.0 : exportFrameIndex * exportTimeScale / captureFps);
        }
        double elapsed = Math.max(0.0, (System.nanoTime() - playStartNanos) / 1_000_000_000.0);
        return elapsed * project.timeScale();
    }

    /**
     * Milliseconds the world moves on before the next picture, or -1 while the wall clock rules. An export hands the
     * world exactly the time of one picture, however long the picture takes to render.
     */
    public long gameClockStep(long nowMillis) {
        if (exporting) {
            double captureFps = exportFps * Math.max(1, exportSupersample);
            return filmClock.export(settling ? 0.0 : exportTimeScale / captureFps, project.worldSpeedAt(currentTime()),
                    System.nanoTime());
        }
        Double time = playing || editorPlaying ? activeSampleTime() : null;
        if (time != null && !project.speedKeys().isEmpty()) {
            return filmClock.preview(nowMillis, project.worldSpeedAt(time), System.nanoTime());
        }
        filmClock.stop();
        return -1L;
    }

    /** The time ShaderPacks animate with; it follows {@link #gameClockStep}. */
    public long shaderClock(long nowNanos) {
        return filmClock.running() ? filmClock.shaderNanos() : nowNanos;
    }

    /** Runs before the camera of every previewed or exported picture is placed, with the film time in seconds. */
    public void setFrameListener(DoubleConsumer listener) {
        frameListener = listener;
    }

    /** Current preview/playback/export timeline time for overlays, or null when idle. */
    public Double activeTime() {
        return activeSampleTime();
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
        return sampleCameraAt(time);
    }

    /** Called once per frame before any camera is placed, in VR and on the screen; also syncs expressions/markers. */
    public CameraSample cameraSampleAndSync() {
        Double time = activeSampleTime();
        Minecraft client = Minecraft.getInstance();
        if (time == null || client.player == null || client.level == null) {
            return null;
        }
        if (frameListener != null) {
            frameListener.accept(time);
        }
        WorldReplay.syncProject(client, project, time);
        syncExpression(time);
        syncPose(time);
        boolean previews = playing && !exporting && System.nanoTime() >= playStartNanos;
        if (previews || (editorPreviewActive && editorPlaying)) {
            maybeStartAudio(client, time);
        }
        if (previews) {
            fireMarkers(time, client);
        }
        CameraSample film = sampleCameraAt(time);
        if (takeRecorder != null) {
            takeRecorder.sample(client, time, takeRecorder.camera ? VivecraftBridge.handheldCamera() : null);
        }
        if (playing && film != null && VivecraftBridge.active() && (takeRecorder == null || !takeRecorder.camera)) {
            VivecraftBridge.showFilm(film);
        }
        return film;
    }

    private CameraSample sampleCameraAt(double time) {
        Minecraft client = Minecraft.getInstance();
        PlayerAnchor anchor = currentAnchor(time);
        TargetProvider provider = EntityTargetResolver.forClient(client, anchor);
        return project.sampleCamera(time, anchor, provider, cameraRigState).orElse(null);
    }

    /** Where the acting player stands: in the take, or else in the world. */
    private PlayerAnchor currentAnchor(double time) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            return null;
        }
        Take.Frame take = takeFrame(time);
        if (take != null) {
            return new PlayerAnchor(take.x(), take.y(), take.z());
        }
        return EntityTargetResolver.anchor(client, client.player);
    }

    private void syncExpression(double time) {
        ExpressionState state = project.expressionStateAt(time);
        String id = state.key();
        if (id.equals(appliedExpressionKey)) {
            return;
        }
        appliedExpressionKey = id;
        CelerantBridge.applyExpressionState(state);
    }

    private boolean recordsBody() {
        return takeRecorder != null && !takeRecorder.camera;
    }

    private Take.Frame takeFrame(double time) {
        CinematicProject.TakeMoment moment = recordsBody() ? null : project.takeAt(time);
        Take take = moment == null ? null : loadedTakes.get(moment.take());
        return take == null ? null : take.sample(moment.time());
    }

    /** What the avatar shows instead of the player, or null. */
    public Take.Frame shownTake() {
        return shownTake;
    }

    /**
     * Celerant draws a tracking pose before any other one, and live VR sets a new one for every picture. So the body
     * goes to the take, then to pose keys, and then to live VR.
     */
    private void syncPose(double time) {
        if (recordsBody()) {
            return;
        }
        Take.Frame take = takeFrame(time);
        if (take != null) {
            takePose = CelerantBridge.setTrackingPose(take.rotations(), take.hips());
            shownTake = takePose == null ? null : take;
            appliedPoseKey = null;
            return;
        }
        shownTake = null;
        Object tracking = CelerantBridge.trackingPose();
        if (tracking != null && tracking == takePose) {
            CelerantBridge.clearPose();
            tracking = null;
        }
        takePose = null;
        PoseState state = project.poseStateAt(time);
        if (tracking != null && state.isEmpty()) {
            return;
        }
        LinkedHashMap<String, float[]> bones = new LinkedHashMap<>();
        for (Map.Entry<String, float[]> entry : state.bones().entrySet()) {
            bones.put(entry.getKey(), entry.getValue().clone());
        }
        LinkedHashMap<String, float[]> translations = new LinkedHashMap<>();
        for (Map.Entry<String, float[]> entry : state.translations().entrySet()) {
            translations.put(entry.getKey(), entry.getValue().clone());
        }
        float gaze = project.cameraGaze();
        if (gaze > 0.001F) {
            applyCameraGazeAim(bones, gaze, time);
        }
        if (project.hasIkTargets()) {
            Minecraft client = Minecraft.getInstance();
            PlayerAnchor anchor = currentAnchor(time);
            if (client != null && client.player != null && anchor != null) {
                float avatarScale = CelerantBridge.readAvatar()
                        .map(CelerantBridge.AvatarInfo::scale)
                        .orElse(project.avatarScale());
                var profile = CelerantBridge.skeletonProfile()
                        .map(joints -> TwoBoneIk.SkeletonProfile.fromJoints(joints, avatarScale))
                        .orElse(TwoBoneIk.SkeletonProfile.DEFAULT);
                bones = new LinkedHashMap<>(TwoBoneIk.applyAll(bones, project.ikTargets(), anchor,
                        client.player.getYRot(), profile));
            }
        }
        PoseState effective = bones.isEmpty() && translations.isEmpty() ? PoseState.EMPTY
                : new PoseState(bones, translations, state.weight() > 0.0F || !bones.isEmpty() ? 1.0F : state.weight());
        String id = effective.key();
        // Live VR that ends takes every pose with it, so a pose that should be there is checked.
        if (id.equals(appliedPoseKey) && tracking == null && (effective.isEmpty() || CelerantBridge.hasPose())) {
            return;
        }
        appliedPoseKey = id;
        if (effective.isEmpty() || tracking != null) {
            CelerantBridge.clearPose();
        }
        if (!effective.isEmpty()) {
            CelerantBridge.setPose(effective.bones(), effective.translations());
        }
    }

    /**
     * Procedural head/neck aim-IK layer: turns the avatar's neck and head toward the sampled
     * camera position, blended by the project's camera-gaze weight.
     */
    private void applyCameraGazeAim(Map<String, float[]> bones, float weight, double time) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        CameraSample camera = sampleCameraAt(time);
        if (camera == null) {
            return;
        }
        double headX = client.player.getX();
        double headY = client.player.getY() + 1.5;
        double headZ = client.player.getZ();
        double dx = camera.x() - headX;
        double dy = camera.y() - headY;
        double dz = camera.z() - headZ;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1e-3 && Math.abs(dy) < 1e-3) {
            return;
        }
        float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float yawDelta = Math.max(-100.0F, Math.min(100.0F,
                CinematicProject.wrapDegrees(targetYaw - client.player.getYRot())));
        float pitch = Math.max(-55.0F, Math.min(55.0F,
                (float) Math.toDegrees(-Math.atan2(dy, horizontal))));
        float yawRadians = (float) Math.toRadians(yawDelta) * weight;
        float pitchRadians = (float) Math.toRadians(pitch) * weight;
        addBoneDelta(bones, "neck", pitchRadians * 0.3F, yawRadians * 0.3F, 0.0F);
        addBoneDelta(bones, "head", pitchRadians * 0.7F, yawRadians * 0.7F, 0.0F);
    }

    private static void addBoneDelta(Map<String, float[]> bones, String bone, float x, float y, float z) {
        float[] current = bones.get(bone);
        if (current == null) {
            bones.put(bone, new float[]{x, y, z});
        } else {
            current[0] += x;
            current[1] += y;
            current[2] += z;
        }
    }

    public String setCameraGaze(float weight) {
        project.setCameraGaze(weight);
        return String.format(Locale.ROOT,
                "Procedural head/neck aim IK toward camera: %.2f (Blend with pose keys; 0 disables)",
                weight);
    }

    private void fireMarkers(double time, Minecraft client) {
        List<Marker> markers = project.markers();
        for (int i = 0; i < markers.size(); i++) {
            Marker marker = markers.get(i);
            if (marker.time() <= time + 1e-6 && firedMarkers.add(i)) {
                message(client, "Marker [" + marker.label() + "] " + marker.displayMessage());
            }
        }
    }

    private void maybeStartAudio(Minecraft client, double timelineTime) {
        if (audioPreviewStarted || client == null || project.audioTrack() == null) {
            return;
        }
        AudioTrack track = project.audioTrack();
        if (timelineTime + 1e-3 < track.startOffset()) {
            return;
        }
        audioPreviewStarted = true;
        audioPlayer.play(gameDir(client), track, Math.max(timelineTime, track.startOffset()));
    }

    /**
     * True when the camera jumps between two pictures. The first pictures from a new place would show the history of a
     * ShaderPack from the old one and miss the buildings that the renderer has not found yet.
     */
    static boolean isCut(CameraSample before, CameraSample after) {
        if (before == null || after == null) {
            return false;
        }
        double turn = Math.abs(Mth.wrapDegrees(after.yaw() - before.yaw())) + Math.abs(after.pitch() - before.pitch());
        return before.position().distanceToSqr(after.position()) > 4.0 || turn > 30.0;
    }

    /** Called by the Minecraft mixin after each rendered frame. */
    public void afterFrame(Minecraft client) {
        if (!exporting || !playing) {
            return;
        }
        if (settlePictures > 0) {
            settlePictures--;
            settling = true;
            return;
        }
        settling = false;
        if (exportFrameIndex < exportTotalFrames) {
            FrameExporter current = exporter;
            if (current != null) {
                current.capture(client, exportFrameIndex);
            }
            CameraSample before = sampleCameraAt(currentTime());
            exportFrameIndex++;
            if (exportFrameIndex < exportTotalFrames && isCut(before, sampleCameraAt(currentTime()))) {
                settlePictures = SETTLE_PICTURES;
            }
        }
        if (exportFrameIndex >= exportTotalFrames) {
            FrameExporter finished = exporter;
            exporter = null;
            playing = false;
            exporting = false;
            int frames = exportTotalFrames;
            exportFrameIndex = 0;
            exportTotalFrames = 0;
            exportSupersample = 1;
            exportRangeStart = 0.0;
            exportTimeScale = 1.0;
            audioPreviewStarted = false;
            firedMarkers.clear();
            restoreCinematicMode(client);
            if (finished != null) {
                finished.complete(client);
            }
            message(client, "Captured " + frames + " frames; encoding started");
            if (queueRunning) {
                client.execute(() -> {
                    if (queueRunning) {
                        String nextMessage = startNextQueued(client);
                        if ("Render queue finished".equals(nextMessage)) {
                            message(client, nextMessage);
                        }
                    }
                });
            }
        }
    }

    // ---- camera tracks, rigs, shots, subtitles, markers, audio, render settings ----

    public String addCamera(String name) {
        CameraTrack track = project.addCamera(name);
        recordingCamera = track.name();
        return "Added camera '" + name + "'; /boombox camera use <name> selects it for recording";
    }

    public String useCamera(String name) {
        project.requireCamera(name);
        recordingCamera = name;
        return "Active camera: " + name;
    }

    public String listCameras() {
        StringBuilder builder = new StringBuilder("Cameras: ");
        List<String> names = project.cameraNames();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            CameraTrack track = project.requireCamera(name);
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(name).append(" (").append(track.keys().size()).append(" keys");
            if (!track.modifiers().isDefault()) {
                builder.append(", rig");
            }
            builder.append(')');
        }
        return builder.toString();
    }

    public String removeCamera(String name) {
        project.removeCamera(name);
        if (name.equals(recordingCamera)) {
            recordingCamera = CinematicProject.MAIN_CAMERA;
        }
        return "Removed camera '" + name + "'";
    }

    public String setCameraFollow(double x, double y, double z, float weight) {
        CameraTrack track = project.requireCamera(recordingCamera);
        track.modifiers().setFollow(true, x, y, z, weight);
        return String.format(Locale.ROOT, "Camera '%s' follows player offset (%.2f, %.2f, %.2f) at weight %.2f",
                recordingCamera, x, y, z, weight);
    }

    public String setCameraLookAt(double x, double y, double z, float weight) {
        CameraTrack track = project.requireCamera(recordingCamera);
        track.modifiers().setLookAt(true, x, y, z, weight);
        return String.format(Locale.ROOT, "Camera '%s' looks at player offset (%.2f, %.2f, %.2f) at weight %.2f",
                recordingCamera, x, y, z, weight);
    }

    public String setCameraLookAtWorld(double x, double y, double z, float weight) {
        CameraTrack track = project.requireCamera(recordingCamera);
        track.modifiers().setLookAtWorld(true, x, y, z, weight);
        return String.format(Locale.ROOT, "Camera '%s' looks at world waypoint (%.2f, %.2f, %.2f) at weight %.2f",
                recordingCamera, x, y, z, weight);
    }

    public String setCameraShake(String mode, float positionAmplitude, float rotationDegrees, float frequency,
            int seed) {
        CameraTrack track = project.requireCamera(recordingCamera);
        ShakeSettings.ShakeMode shakeMode = ShakeSettings.ShakeMode.parse(mode);
        if (shakeMode == ShakeSettings.ShakeMode.NONE) {
            track.modifiers().setShake(ShakeSettings.NONE);
            return "Camera '" + recordingCamera + "' shake cleared";
        }
        ShakeSettings settings = new ShakeSettings(shakeMode, positionAmplitude, rotationDegrees, frequency, seed);
        track.modifiers().setShake(settings);
        return String.format(Locale.ROOT, "Camera '%s' shake: %s pos %.2f rot %.1f deg %.2f Hz seed %d",
                recordingCamera, shakeMode.name().toLowerCase(Locale.ROOT), positionAmplitude, rotationDegrees,
                frequency, seed);
    }

    public String clearCameraRig() {
        project.requireCamera(recordingCamera).modifiers().clear();
        return "Cleared follow/look-at/shake on camera '" + recordingCamera + "'";
    }

    public String addShot(String camera, double start, double end, double blendIn) {
        project.addShot(new Shot(camera, start, end, blendIn));
        return String.format(Locale.ROOT, "Added shot on '%s': %.2f-%.2fs (blend %.2fs%s)", camera, start, end,
                blendIn, blendIn <= 0.0 ? ", hard cut" : "");
    }

    public String listShots() {
        List<Shot> shots = project.shots();
        if (shots.isEmpty()) {
            return "No shots (main camera drives the whole timeline)";
        }
        StringBuilder builder = new StringBuilder("Shots: ");
        for (int i = 0; i < shots.size(); i++) {
            Shot shot = shots.get(i);
            if (i > 0) {
                builder.append("; ");
            }
            builder.append('#').append(i + 1).append(' ').append(shot.camera())
                    .append(String.format(Locale.ROOT, " %.2f-%.2fs", shot.start(), shot.end()));
            if (shot.blendIn() > 0.0) {
                builder.append(String.format(Locale.ROOT, " blend %.2fs", shot.blendIn()));
            }
        }
        return builder.toString();
    }

    public String removeShot(int index) {
        Shot removed = project.removeShot(index);
        return "Removed shot #" + (index + 1) + " (" + removed.camera() + ")";
    }

    public String clearShots() {
        int count = project.shots().size();
        project.clearShots();
        return "Cleared " + count + " shot(s)";
    }

    public String addSubtitle(double start, double end, String text, String position) {
        project.addSubtitle(new SubtitleCue(start, end, text, SubtitleCue.SubtitlePosition.parse(position)));
        return String.format(Locale.ROOT, "Added subtitle %.2f-%.2fs: %s", start, end, text);
    }

    public String addTitle(double start, double end, double x, double y, double size, double tracking,
            String face, String text) {
        project.addSubtitle(new SubtitleCue(start, end, text, SubtitleCue.SubtitlePosition.CENTER,
                new TitleLayout(x, y, size, tracking, face)));
        return String.format(Locale.ROOT, "Added %s title %.2f-%.2fs: %s", face, start, end, text);
    }

    public String removeSubtitle(int index) {
        if (index < 0 || index >= project.subtitles().size()) {
            throw new IllegalArgumentException("Subtitle index out of range");
        }
        return "Removed: " + project.removeSubtitle(index).text();
    }

    public String clearSubtitles() {
        int count = project.subtitles().size();
        project.clearSubtitles();
        return "Cleared " + count + " subtitle(s)";
    }

    public String listSubtitles() {
        List<SubtitleCue> cues = project.subtitles();
        if (cues.isEmpty()) {
            return "No subtitles";
        }
        StringBuilder builder = new StringBuilder("Subtitles: ");
        for (int i = 0; i < cues.size(); i++) {
            SubtitleCue cue = cues.get(i);
            if (i > 0) {
                builder.append(" | ");
            }
            builder.append(String.format(Locale.ROOT, "#%d %.2f-%.2fs [%s] %s", i + 1, cue.start(), cue.end(),
                    cue.layout() == null ? cue.position().name().toLowerCase(Locale.ROOT) : cue.layout(), cue.text()));
        }
        return builder.toString();
    }

    public String addMarker(double time, String label, String message) {
        project.addMarker(new Marker(time, label, message));
        return String.format(Locale.ROOT, "Added marker [%s] at %.2fs", label, time);
    }

    public String clearMarkers() {
        int count = project.markers().size();
        project.clearMarkers();
        return "Cleared " + count + " marker(s)";
    }

    public String listMarkers() {
        List<Marker> markers = project.markers();
        if (markers.isEmpty()) {
            return "No markers";
        }
        StringBuilder builder = new StringBuilder("Markers: ");
        for (int i = 0; i < markers.size(); i++) {
            Marker marker = markers.get(i);
            if (i > 0) {
                builder.append(" | ");
            }
            builder.append(String.format(Locale.ROOT, "#%d %.2fs [%s]", i + 1, marker.time(), marker.label()));
            if (!marker.message().isBlank()) {
                builder.append(' ').append(marker.message());
            }
        }
        return builder.toString();
    }

    public String setAudio(String file, double startOffset, float volume) {
        Minecraft client = Minecraft.getInstance();
        Path path;
        try {
            path = ProjectStore.resolveAudioPath(gameDir(client), file);
        } catch (IOException exception) {
            throw new IllegalArgumentException(exception.getMessage());
        }
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("Audio file not found under boombox/audio: " + file);
        }
        if (volume < 0.0F || volume > 2.0F || !Float.isFinite(volume)) {
            throw new IllegalArgumentException("Audio volume must be within 0..2");
        }
        String relative;
        try {
            relative = ProjectStore.relativizeAudioFile(gameDir(client), path);
        } catch (IOException exception) {
            throw new IllegalArgumentException(exception.getMessage());
        }
        double duration = WavAudio.tryDuration(path).orElse(0.0);
        project.setAudioTrack(new AudioTrack(relative, startOffset, volume, duration));
        return String.format(Locale.ROOT, "Audio bed: %s (offset %.2fs, volume %.2f%s)", relative, startOffset,
                volume, duration > 0.0 ? String.format(Locale.ROOT, ", %.2fs", duration) : "");
    }

    public String clearAudio() {
        project.setAudioTrack(null);
        return "Audio bed cleared";
    }

    public String generateLipSync(String file, float weight) {
        Minecraft client = Minecraft.getInstance();
        Path path;
        try {
            path = ProjectStore.resolveAudioPath(gameDir(client), file);
        } catch (IOException exception) {
            throw new IllegalArgumentException(exception.getMessage());
        }
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("Audio file not found under boombox/audio: " + file);
        }
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Lip-sync weight must be within 0..1");
        }
        WavAudio.Pcm pcm;
        try {
            pcm = WavAudio.read(path);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not read WAV for lip-sync: " + exception.getMessage());
        }
        double offset = 0.0;
        try {
            String relative = ProjectStore.relativizeAudioFile(gameDir(client), path);
            AudioTrack audio = project.audioTrack();
            if (audio != null && relative.equals(audio.file())) {
                offset = audio.startOffset();
            }
        } catch (IOException ignored) {
            // keep zero offset
        }
        String[] visemes = LipSyncGenerator.visemesFor(CelerantBridge.expressionNames());
        List<ExpressionKeyframe> keys = LipSyncGenerator.generate(pcm, offset, weight, visemes);
        project.addExpressionKeys(keys);
        return String.format(Locale.ROOT, "Generated %d lip-sync keys from %s (%.2fs, visemes %s, offset %.2fs)",
                keys.size(), path.getFileName(), pcm.duration(), String.join("/", visemes), offset);
    }

    public String setRenderAspect(String aspect) {
        RenderSettings.OutputAspect parsed = RenderSettings.OutputAspect.parse(aspect);
        if (parsed == RenderSettings.OutputAspect.SOURCE && aspect != null
                && !aspect.trim().equalsIgnoreCase("source")) {
            throw new IllegalArgumentException("Aspect must be source, 16:9, 9:16, 1:1, 4:3 or 21:9");
        }
        project.renderSettings().setAspect(parsed);
        return "Render aspect: " + parsed.label();
    }

    public String setRenderSize(int width, int height) {
        project.renderSettings().setSize(width, height);
        if (width == 0 && height == 0) {
            return "Render size: source";
        }
        return "Render size: " + project.renderSettings().effectiveWidth() + "x"
                + project.renderSettings().effectiveHeight();
    }

    public String setRenderFit(String fit) {
        String normalized = fit == null ? "" : fit.trim().toLowerCase(Locale.ROOT);
        if (!"pad".equals(normalized) && !"crop".equals(normalized)) {
            throw new IllegalArgumentException("Fit must be 'pad' or 'crop'");
        }
        project.renderSettings().setFit(RenderSettings.FitMode.parse(normalized));
        return "Render fit: " + normalized;
    }

    public String setRenderGrade(float brightness, float contrast, float saturation, float gamma, float vignette,
            float grain) {
        project.renderSettings().setGrade(brightness, contrast, saturation, gamma, vignette, grain);
        return String.format(Locale.ROOT, "Render grade: brightness %.2f, contrast %.2f, saturation %.2f, gamma %.2f, vignette %.2f, grain %.1f",
                brightness, contrast, saturation, gamma, vignette, grain);
    }

    public String setRenderFade(double fadeIn, double fadeOut) {
        project.renderSettings().setFade(fadeIn, fadeOut);
        return String.format(Locale.ROOT, "Render fade: in %.2fs, out %.2fs", fadeIn, fadeOut);
    }

    public String setRenderSupersample(int supersample) {
        project.renderSettings().setSupersample(supersample);
        return "Render supersample (motion-blur accumulation): x" + supersample;
    }

    public String setRenderSubtitles(boolean enabled) {
        project.renderSettings().setBurnSubtitles(enabled);
        return "Render subtitle burn-in: " + (enabled ? "on" : "off");
    }

    public String setRenderCrf(int crf) {
        project.renderSettings().setCrf(crf);
        return "Render CRF: " + crf;
    }

    public String setRenderPreset(String preset) {
        project.renderSettings().setPreset(preset == null ? null : preset.trim().toLowerCase(Locale.ROOT));
        return "Render x264 preset: " + project.renderSettings().preset();
    }

    public String setRenderRange(double start, double end) {
        project.renderSettings().setRange(start, end);
        return end <= 0.0
                ? String.format(Locale.ROOT, "Render range: %.2fs to end", start)
                : String.format(Locale.ROOT, "Render range: %.2fs-%.2fs", start, end);
    }

    public String setRenderAntiAliasing(boolean enabled) {
        project.renderSettings().setAntiAliasing(enabled);
        return "Render post FXAA anti-aliasing: " + (enabled ? "on" : "off");
    }

    public String setRenderAmbientOcclusion(float strength) {
        project.renderSettings().setAmbientOcclusion(strength);
        return String.format(Locale.ROOT, "Render screen-space ray-marched AO: %.2f", strength);
    }

    public String setRenderFreezeWorld(boolean enabled) {
        project.renderSettings().setFreezeWorld(enabled);
        return "Freeze client world/entities while exporting: " + (enabled ? "on" : "off");
    }

    public String setRenderKeepFrames(boolean keep) {
        project.renderSettings().setKeepFrames(keep);
        return "PNG frames after encoding: " + (keep ? "keep" : "delete");
    }

    public String addHit(double time, String kind, float strength, double decay) {
        HitKeyframe hit = hit(time, kind, strength, decay);
        project.addHit(hit);
        return "Added " + describe(hit);
    }

    /** The same hit on every beat from {@code start} until {@code end}. */
    public String addHitsOnBeat(double bpm, double start, double end, String kind, float strength, double decay) {
        if (end <= start) {
            throw new IllegalArgumentException("End must be after start");
        }
        double beat = 60.0 / bpm;
        int count = (int) Math.ceil((end - start) / beat - 1e-6);
        if (project.hits().size() + count > CinematicProject.MAX_KEYS) {
            throw new IllegalStateException("Too many hits");
        }
        for (int i = 0; i < count; i++) {
            project.addHit(hit(start + i * beat, kind, strength, decay));
        }
        return String.format(Locale.ROOT, "Added %d %s hit(s) at %.2f BPM", count, kind, bpm);
    }

    private static HitKeyframe hit(double time, String kind, float strength, double decay) {
        HitKeyframe.Kind parsed = HitKeyframe.Kind.parse(kind);
        return new HitKeyframe(time, parsed, strength > 0.0F ? strength : parsed.defaultStrength,
                decay > 0.0 ? decay : parsed.defaultDecay);
    }

    private static String describe(HitKeyframe hit) {
        return String.format(Locale.ROOT, "%s hit at %.2fs: strength %.2f, decay %.2fs",
                hit.kind().id(), hit.time(), hit.strength(), hit.decay());
    }

    public String listHits() {
        if (project.hits().isEmpty()) {
            return "No hits";
        }
        StringBuilder builder = new StringBuilder("Hits: ");
        for (int i = 0; i < project.hits().size(); i++) {
            builder.append(i > 0 ? " | #" : "#").append(i + 1).append(' ').append(describe(project.hits().get(i)));
        }
        return builder.toString();
    }

    public String removeHit(int index) {
        return "Removed " + describe(project.removeHit(index));
    }

    public String clearHits() {
        int count = project.hits().size();
        project.clearHits();
        return "Cleared " + count + " hit(s)";
    }

    public String addSpeedKey(double time, double speed) {
        project.addSpeedKey(new SpeedKeyframe(time, speed));
        return String.format(Locale.ROOT, "The world runs at %.2fx from %.2fs", speed, time);
    }

    public String clearSpeedKeys() {
        int count = project.speedKeys().size();
        project.clearSpeedKeys();
        return "Cleared " + count + " world speed key(s)";
    }

    public String setTimeScale(double timeScale) {
        project.setTimeScale(timeScale);
        return String.format(Locale.ROOT, "Time dilation: %.2fx", timeScale);
    }

    public String timeSummary() {
        return String.format(Locale.ROOT,
                "Time dilation: %.2fx (preview and export; output duration is divided by %.2f; audio tempo follows when muxed)",
                project.timeScale(), project.timeScale())
                + (project.speedKeys().isEmpty() ? "" : "; world speed " + project.speedKeys().stream()
                .map(key -> String.format(Locale.ROOT, "%.2fs %.2fx", key.time(), key.speed()))
                .collect(java.util.stream.Collectors.joining(", ")));
    }

    // ---- body pose track / depth-of-field focus track ----

    public String addPoseKey(double time, String preset, float weight, double duration, double fadeIn, double fadeOut) {
        if (!PoseLibrary.hasPreset(preset)) {
            throw new IllegalArgumentException("Unknown pose preset '" + preset + "' (have "
                    + String.join(", ", PoseLibrary.presetNames()) + ")");
        }
        PoseKeyframe key = PoseKeyframe.ofPreset(time, preset.trim().toLowerCase(Locale.ROOT), weight, duration,
                fadeIn, fadeOut);
        project.addPoseKey(key);
        return String.format(Locale.ROOT, "Added pose key [%s] at %.2fs for %.2fs (weight %.2f)",
                key.preset(), time, duration, weight);
    }

    public String clearPoseKeys() {
        int count = project.poseKeys().size();
        project.clearPoseKeys();
        return "Cleared " + count + " pose key(s)";
    }

    public String removePoseKey(int index) {
        PoseKeyframe removed = project.removePoseKey(index);
        return "Removed pose key #" + (index + 1) + " (" + removed.preset() + ")";
    }

    public String listPoseKeys() {
        List<PoseKeyframe> keys = project.poseKeys();
        if (keys.isEmpty()) {
            return "No pose keys (normal player/locomotion animation)";
        }
        StringBuilder builder = new StringBuilder("Pose keys: ");
        for (int i = 0; i < keys.size(); i++) {
            PoseKeyframe key = keys.get(i);
            if (i > 0) {
                builder.append(" | ");
            }
            builder.append(String.format(Locale.ROOT, "#%d %.2f-%.2fs [%s] %.2f%s", i + 1, key.time(),
                    key.endTime(), key.preset(), key.weight(), key.usesCustomBones() ? " custom" : ""));
        }
        return builder.toString();
    }

    public String addFocusKey(double time, double distance, double range, float blur, Easing easing) {
        FocusKeyframe key = new FocusKeyframe(time, distance, range, blur, easing == null ? Easing.LINEAR : easing);
        project.addFocusKey(key);
        return String.format(Locale.ROOT, "Added focus key at %.2fs: distance %.2f, range %.2f, blur %.2f px (%s)",
                time, distance, range, blur, key.easing().name().toLowerCase(Locale.ROOT));
    }

    public String clearFocusKeys() {
        int count = project.focusKeys().size();
        project.clearFocusKeys();
        return "Cleared " + count + " focus key(s)";
    }

    public String removeFocusKey(int index) {
        FocusKeyframe removed = project.removeFocusKey(index);
        return "Removed focus key #" + (index + 1) + " (distance " + removed.distance() + ")";
    }

    public String listFocusKeys() {
        List<FocusKeyframe> keys = project.focusKeys();
        if (keys.isEmpty()) {
            return "No focus keys (depth of field disabled)";
        }
        StringBuilder builder = new StringBuilder("Focus keys: ");
        for (int i = 0; i < keys.size(); i++) {
            FocusKeyframe key = keys.get(i);
            if (i > 0) {
                builder.append(" | ");
            }
            builder.append(String.format(Locale.ROOT, "#%d %.2fs dist %.2f range %.2f blur %.2fpx %s",
                    i + 1, key.time(), key.distance(), key.range(), key.blur(),
                    key.easing().name().toLowerCase(Locale.ROOT)));
        }
        return builder.toString();
    }

    // ---- world state clip recording/replay ----

    public String worldRecordStart(String name) {
        if (!ProjectStore.isValidName(name)) {
            throw new IllegalArgumentException("Invalid world clip name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            throw new IllegalStateException("Join a world first");
        }
        WorldReplay.startRecording(client, name);
        return "Recording world clip '" + name + "' (entities + block changes at 20 Hz). "
                + "Use /boombox world record stop when done.";
    }

    public String worldRecordStop() {
        Minecraft client = Minecraft.getInstance();
        WorldClip clip = WorldReplay.stopRecording(gameDir(client));
        project.setWorldClip(clip.name());
        return String.format(Locale.ROOT,
                "Saved world clip '%s': %d entity tracks (%d keys), %d block changes, %.2fs; attached to project",
                clip.name(), clip.entities().size(), clip.entityKeyCount(), clip.blockChangeCount(),
                clip.durationSeconds());
    }

    public String worldUse(String name) {
        if (!ProjectStore.isValidName(name)) {
            throw new IllegalArgumentException("Invalid world clip name: " + name);
        }
        Minecraft client = Minecraft.getInstance();
        try {
            Path path = WorldClipStore.pathFor(gameDir(client), name);
            if (!Files.isRegularFile(path)) {
                throw new IllegalArgumentException("World clip not found: " + name);
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException(exception.getMessage());
        }
        WorldReplay.endPlayback(client);
        project.setWorldClip(name);
        return "Attached world clip '" + name + "' to project '" + project.name() + "'";
    }

    public String worldClear() {
        WorldReplay.endPlayback(Minecraft.getInstance());
        String previous = project.worldClip();
        project.setWorldClip(null);
        return previous == null ? "No world clip attached" : "Cleared world clip '" + previous + "'";
    }

    public String worldList() {
        List<String> names = WorldClipStore.list(gameDir(Minecraft.getInstance()));
        return names.isEmpty() ? "No saved world clips" : "World clips: " + String.join(", ", names);
    }

    public String worldStatus() {
        StringBuilder builder = new StringBuilder();
        builder.append("World clip: ").append(project.worldClip() == null ? "(none)" : project.worldClip());
        if (WorldReplay.isRecording()) {
            builder.append(String.format(Locale.ROOT, ", RECORDING %.2fs", WorldReplay.recordingTicks() / 20.0));
        } else if (WorldReplay.isPlaying()) {
            WorldClip clip = WorldReplay.playbackClip();
            builder.append(", REPLAYING ").append(WorldReplay.playingName());
            if (clip != null) {
                builder.append(" (").append(clip.entities().size()).append(" entities, ")
                        .append(clip.blockChangeCount()).append(" block changes)");
            }
        } else {
            builder.append(", idle");
        }
        return builder.toString();
    }

    // ---- VR takes: recorded body and hand-held camera ----

    private void loadTakes() {
        loadedTakes.keySet().retainAll(project.takeNames());
        for (String name : project.takeNames()) {
            if (!loadedTakes.containsKey(name)) {
                loadTake(name);
            }
        }
    }

    private Take loadTake(String name) {
        try {
            Take take = TakeStore.load(gameDir(Minecraft.getInstance()), name);
            loadedTakes.put(name, take);
            return take;
        } catch (IOException exception) {
            throw new IllegalStateException(exception.getMessage());
        }
    }

    /** Records the live VR body from {@code start} while the timeline plays along. */
    public String recordTake(String name, double start, double countIn) {
        if (!ProjectStore.isValidName(name)) {
            throw new IllegalArgumentException("Invalid take name (use 1-64 letters, digits, '_' or '-'): " + name);
        }
        if (CelerantBridge.trackingPose() == null) {
            throw new IllegalStateException("No live VR body to record. It needs Vivecraft with VR on, Celerant VR, and a "
                    + "loaded avatar; a body that the sidecar moves cannot be recorded");
        }
        return startTake(new TakeRecorder(name, false, start, countIn, 0.0));
    }

    /** Films by hand from {@code start} and turns the shot into keys of the active camera. */
    public String recordCamera(double start, double countIn, double smoothing) {
        if (!VivecraftBridge.active()) {
            throw new IllegalStateException("Hand-held shots need Vivecraft with VR on");
        }
        if (project.requireCamera(recordingCamera).keys().size() > CinematicProject.MAX_KEYS - 2) {
            throw new IllegalStateException("Too many camera keys");
        }
        return startTake(new TakeRecorder(recordingCamera, true, start, countIn, smoothing));
    }

    private String startTake(TakeRecorder recorder) {
        if (recording) {
            throw new IllegalStateException("Stop recording first: /boombox record stop");
        }
        if (playing || exporting || queueRunning) {
            throw new IllegalStateException("Already playing; use /boombox stop");
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            throw new IllegalStateException("Join a world first");
        }
        takeRecorder = recorder;
        try {
            // The film runs through the count-in as far as it can, so that it passes the start on time.
            beginPlayback(client, recorder.startNanos - (long) (recorder.start / project.timeScale() * 1e9));
        } catch (RuntimeException exception) {
            takeRecorder = null;
            throw exception;
        }
        return String.format(Locale.ROOT, "%s from %.2fs; /boombox take stop ends it, and so does the end of the song",
                recorder.camera ? "Filming camera '" + recorder.name + "' by hand" : "Recording take '" + recorder.name + "'",
                recorder.start);
    }

    public boolean isRecordingTake() {
        return takeRecorder != null;
    }

    public String stopTake() {
        TakeRecorder finished = takeRecorder;
        if (finished == null) {
            throw new IllegalStateException("Not recording a take");
        }
        takeRecorder = null;
        stopPlayback(Minecraft.getInstance(), false);
        return finishTake(finished);
    }

    private String finishTake(TakeRecorder recorder) {
        if (recorder.size() < 2) {
            return "Stopped before anything was recorded";
        }
        if (recorder.camera) {
            CameraTrack track = project.requireCamera(recorder.name);
            List<CameraKeyframe> keys = recorder.cameraKeys(CinematicProject.MAX_KEYS - track.keys().size());
            double end = keys.get(keys.size() - 1).time();
            track.replaceRange(recorder.start, end, keys);
            cameraRigState.reset();
            return String.format(Locale.ROOT, "Camera '%s': %d keys from %.2fs to %.2fs", recorder.name, keys.size(),
                    recorder.start, end);
        }
        Take take = recorder.take();
        String name;
        try {
            name = TakeStore.save(gameDir(Minecraft.getInstance()), recorder.name, take);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save the take: " + exception.getMessage());
        }
        loadedTakes.put(name, take);
        // A new performance goes over the older ones that start inside it. Their files stay.
        int replaced = 0;
        for (int i = project.takes().size() - 1; i >= 0; i--) {
            double start = project.takes().get(i).start();
            if (start >= recorder.start && start < recorder.start + take.duration()) {
                project.removeTake(i);
                replaced++;
            }
        }
        project.addTake(new TakeCue(name, recorder.start, take.duration()));
        return String.format(Locale.ROOT, "Saved take '%s' (%.2fs) and put it at %.2fs%s", name, take.duration(),
                recorder.start, replaced > 0 ? " in place of " + replaced + " older take(s)" : "");
    }

    public String takeUse(String name, double start) {
        Take take = loadTake(name);
        project.addTake(new TakeCue(name, start, take.duration()));
        return String.format(Locale.ROOT, "Take '%s' (%.2fs) plays from %.2fs", name, take.duration(), start);
    }

    public String takeList() {
        StringBuilder builder = new StringBuilder("Takes in the project: ");
        List<TakeCue> cues = project.takes();
        for (int i = 0; i < cues.size(); i++) {
            builder.append(String.format(Locale.ROOT, "%s#%d %s %.2f-%.2fs", i > 0 ? " | " : "", i + 1,
                    cues.get(i).name(), cues.get(i).start(), cues.get(i).end()));
        }
        List<String> saved = TakeStore.list(gameDir(Minecraft.getInstance()));
        return builder.append(cues.isEmpty() ? "(none)" : "").append("; saved: ")
                .append(saved.isEmpty() ? "(none)" : String.join(", ", saved)).toString();
    }

    public String takeRemove(int index) {
        if (index < 0 || index >= project.takes().size()) {
            throw new IllegalArgumentException("No take #" + (index + 1));
        }
        return "Removed take '" + project.removeTake(index).name() + "' from the project; its file stays";
    }

    public String takeClear() {
        int count = project.takes().size();
        project.clearTakes();
        return "Removed " + count + " take(s) from the project; their files stay";
    }

    public String setCameraTarget(String modifier, String target) {
        CameraTrack track = project.requireCamera(recordingCamera);
        String normalized = modifier == null ? "" : modifier.trim().toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "follow" -> track.modifiers().setFollowTarget(target);
            case "lookat", "look-at", "look_at" -> track.modifiers().setLookAtTarget(target);
            default -> throw new IllegalArgumentException("Target modifier must be 'follow' or 'lookat'");
        }
        cameraRigState.reset();
        return "Camera '" + recordingCamera + "' " + normalized + " target: "
                + cameraTarget(track, normalized);
    }

    private static String cameraTarget(CameraTrack track, String modifier) {
        return "follow".equals(modifier) ? track.modifiers().followTarget()
                : track.modifiers().lookAtTarget();
    }

    public String setCameraDamping(String modifier, double seconds) {
        CameraTrack track = project.requireCamera(recordingCamera);
        String normalized = modifier == null ? "" : modifier.trim().toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "follow" -> track.modifiers().setFollowDamping(seconds);
            case "lookat", "look-at", "look_at" -> track.modifiers().setLookAtDamping(seconds);
            case "both" -> {
                track.modifiers().setFollowDamping(seconds);
                track.modifiers().setLookAtDamping(seconds);
            }
            default -> throw new IllegalArgumentException("Damping modifier must be follow, lookat or both");
        }
        cameraRigState.reset();
        return String.format(Locale.ROOT, "Camera '%s' %s damping: %.2fs", recordingCamera, normalized, seconds);
    }

    public String setRenderRayTracing(float strength) {
        project.renderSettings().setRayTracing(strength);
        return String.format(Locale.ROOT, "Render screen-space ray-traced reflections/AO strength: %.2f", strength);
    }

    // ---- ragdoll / IK / VMD / nested subsequences ----

    public String addRagdollKey(double time, double duration, float weight,
            float impulseX, float impulseY, float impulseZ, int seed) {
        RagdollKeyframe key = new RagdollKeyframe(time, duration, weight, impulseX, impulseY, impulseZ, seed);
        project.addRagdollKey(key);
        return String.format(Locale.ROOT, "Added ragdoll key at %.2fs for %.2fs (weight %.2f, seed %d)",
                time, duration, weight, seed);
    }

    public String listRagdollKeys() {
        List<RagdollKeyframe> keys = project.ragdollKeys();
        if (keys.isEmpty()) {
            return "No ragdoll keys";
        }
        StringBuilder builder = new StringBuilder("Ragdoll keys: ");
        for (int i = 0; i < keys.size(); i++) {
            RagdollKeyframe key = keys.get(i);
            if (i > 0) {
                builder.append(" | ");
            }
            builder.append(String.format(Locale.ROOT, "#%d %.2f-%.2fs w%.2f seed %d", i + 1, key.time(),
                    key.endTime(), key.weight(), key.seed()));
        }
        return builder.toString();
    }

    public String clearRagdollKeys() {
        int count = project.ragdollKeys().size();
        project.clearRagdollKeys();
        return "Cleared " + count + " ragdoll key(s)";
    }

    public String removeRagdollKey(int index) {
        RagdollKeyframe removed = project.removeRagdollKey(index);
        return "Removed ragdoll key #" + (index + 1) + " at " + String.format(Locale.ROOT, "%.2fs", removed.time());
    }

    public String setIkTarget(String limb, String side, double x, double y, double z, float weight) {
        IkTarget target = IkTarget.parse(limb, side, x, y, z, weight);
        project.setIkTarget(target);
        return String.format(Locale.ROOT, "IK target %s -> world (%.2f, %.2f, %.2f) weight %.2f",
                target.chain(), x, y, z, weight);
    }

    public String clearIkTargets() {
        int count = project.ikTargets().size();
        project.clearIkTargets();
        return "Cleared " + count + " IK target(s)";
    }

    public String removeIkTarget(String chain) {
        IkTarget removed = project.removeIkTarget(chain);
        return removed == null ? "No IK target for " + chain : "Removed IK target " + chain;
    }

    public String listIkTargets() {
        List<IkTarget> targets = project.ikTargets();
        if (targets.isEmpty()) {
            return "No IK targets";
        }
        StringBuilder builder = new StringBuilder("IK targets: ");
        for (int i = 0; i < targets.size(); i++) {
            IkTarget target = targets.get(i);
            if (i > 0) {
                builder.append(" | ");
            }
            builder.append(String.format(Locale.ROOT, "%s (%.2f, %.2f, %.2f) w%.2f", target.chain(),
                    target.x(), target.y(), target.z(), target.weight()));
        }
        return builder.toString();
    }

    public String importVmd(String file, boolean camera, boolean motion, boolean morphs) {
        Minecraft client = Minecraft.getInstance();
        Path path;
        try {
            path = VmdImporter.resolvePath(gameDir(client), file);
        } catch (IOException exception) {
            throw new IllegalArgumentException(exception.getMessage());
        }
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("VMD file not found under boombox/vmd: " + file);
        }
        VmdImporter.VmdFile vmd;
        try {
            vmd = VmdImporter.read(path);
        } catch (IOException | RuntimeException exception) {
            throw new IllegalArgumentException("Could not read VMD: " + exception.getMessage());
        }
        var available = new java.util.LinkedHashSet<>(CelerantBridge.expressionNames());
        VmdImporter.ImportSummary summary = VmdImporter.importInto(project, vmd, camera, motion, morphs, available);
        appliedExpressionKey = null;
        appliedPoseKey = null;
        return String.format(Locale.ROOT,
                "Imported VMD %s: %d camera keys, %d pose keys (%d mapped bones), %d expression keys (%.2fs source)",
                path.getFileName(), summary.cameraKeys(), summary.poseKeys(), summary.importedBones(),
                summary.expressionKeys(), summary.duration());
    }

    public String importVmdAll(String file) {
        return importVmd(file, true, true, true);
    }

    public String addSubsequence(String projectName, String name, double start, double speed, boolean camera) {
        Minecraft client = Minecraft.getInstance();
        CinematicProject child;
        try {
            child = ProjectStore.load(gameDir(client), projectName);
        } catch (IOException exception) {
            throw new IllegalArgumentException(exception.getMessage());
        }
        Subsequence sequence = new Subsequence(name, start, speed, camera, child);
        project.addSubsequence(sequence);
        appliedExpressionKey = null;
        appliedPoseKey = null;
        return String.format(Locale.ROOT, "Added nested sequence '%s' from project '%s' at %.2fs speed %.2fx (%.2fs long)",
                name, projectName, start, speed, sequence.duration());
    }

    public String listSubsequences() {
        List<Subsequence> sequences = project.subsequences();
        if (sequences.isEmpty()) {
            return "No nested subsequences";
        }
        StringBuilder builder = new StringBuilder("Subsequences: ");
        for (int i = 0; i < sequences.size(); i++) {
            Subsequence sequence = sequences.get(i);
            if (i > 0) {
                builder.append(" | ");
            }
            builder.append(String.format(Locale.ROOT, "#%d %s (%.2f-%.2fs, %.2fx%s)", i + 1, sequence.name(),
                    sequence.start(), sequence.endTime(), sequence.speed(),
                    sequence.camera() ? ", camera" : ", animations only"));
        }
        return builder.toString();
    }

    public String clearSubsequences() {
        int count = project.subsequences().size();
        project.clearSubsequences();
        return "Cleared " + count + " nested subsequence(s)";
    }

    public String removeSubsequence(int index) {
        Subsequence removed = project.removeSubsequence(index);
        return "Removed subsequence #" + (index + 1) + " (" + removed.name() + ")";
    }

    public String renderSummary() {
        RenderSettings render = project.renderSettings();
        StringBuilder builder = new StringBuilder("Render: ");
        builder.append("aspect ").append(render.aspect().label()).append(", fit ")
                .append(render.fit().name().toLowerCase(Locale.ROOT));
        if (render.transformsFrame()) {
            builder.append(", size ").append(render.effectiveWidth()).append('x').append(render.effectiveHeight());
        } else {
            builder.append(", size source");
        }
        builder.append(", supersample x").append(render.supersample())
                .append(", crf ").append(render.crf()).append(", preset ").append(render.preset())
                .append(", subtitles ").append(render.burnSubtitles() ? "burn" : "off")
                .append(", aa ").append(render.antiAliasing() ? "fxaa" : "off")
                .append(", ao ").append(String.format(Locale.ROOT, "%.2f", render.ambientOcclusion()))
                .append(", rays ").append(String.format(Locale.ROOT, "%.2f", render.rayTracing()))
                .append(", freeze ").append(render.freezeWorld() ? "on" : "off")
                .append(", frames ").append(render.keepFrames() ? "keep" : "delete")
                .append(String.format(Locale.ROOT, ", time %.2fx", project.timeScale()));
        if (render.hasFade()) {
            builder.append(String.format(Locale.ROOT, ", fade %.2f/%.2f", render.fadeIn(), render.fadeOut()));
        }
        if (render.colorGraded()) {
            builder.append(String.format(Locale.ROOT, ", grade b%.2f c%.2f s%.2f g%.2f v%.2f n%.1f",
                    render.brightness(), render.contrast(), render.saturation(), render.gamma(),
                    render.vignette(), render.grain()));
        }
        if (render.rangeStart() > 0.0 || render.rangeEnd() > 0.0) {
            builder.append(String.format(Locale.ROOT, ", range %.2f-%.2f", render.rangeStart(),
                    render.rangeEnd() > 0.0 ? render.rangeEnd() : project.duration()));
        }
        return builder.toString();
    }

    public String status() {
        StringBuilder builder = new StringBuilder();
        builder.append("Project '").append(project.name()).append("': ")
                .append(project.cameraKeys().size()).append(" camera keys, ")
                .append(project.expressionKeys().size()).append(" expression keys, ")
                .append(String.format(Locale.ROOT, "duration %.2fs, fps %.0f", project.duration(), project.fps()));
        if (recording) {
            builder.append(String.format(Locale.ROOT, ", RECORDING %.2fs", recordingElapsed()));
        } else if (takeRecorder != null) {
            builder.append(String.format(Locale.ROOT, ", RECORDING %s %.2fs",
                    takeRecorder.camera ? "CAMERA" : "TAKE", currentTime()));
        } else if (exporting) {
            builder.append(", EXPORTING ").append(exportFrameIndex).append("/").append(exportTotalFrames);
        } else if (playing) {
            builder.append(String.format(Locale.ROOT, ", PLAYING %.2fs", currentTime()));
        } else {
            builder.append(", idle");
        }
        builder.append("; cameras ").append(project.cameras().size())
                .append(" (active ").append(recordingCamera).append(")")
                .append(", shots ").append(project.shots().size())
                .append(", takes ").append(project.takes().size())
                .append(", poses ").append(project.poseKeys().size())
                .append(", ragdolls ").append(project.ragdollKeys().size())
                .append(", ik ").append(project.ikTargets().size())
                .append(", sequences ").append(project.subsequences().size())
                .append(", focus ").append(project.focusKeys().size())
                .append(", subtitles ").append(project.subtitles().size())
                .append(", markers ").append(project.markers().size());
        if (project.audioTrack() != null) {
            builder.append(", audio ").append(project.audioTrack().file());
        }
        if (project.worldClip() != null) {
            builder.append(", worldClip ").append(project.worldClip());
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
