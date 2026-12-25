package io.github.singlerr.boombox.client.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.ExpressionKeyframe;
import io.github.singlerr.boombox.cinematic.HitKeyframe;
import io.github.singlerr.boombox.cinematic.Marker;
import io.github.singlerr.boombox.cinematic.ProjectHistory;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import io.github.singlerr.boombox.cinematic.Shot;
import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.BoomboxOverlay;
import io.github.singlerr.boombox.client.CelerantBridge;
import io.github.singlerr.boombox.client.CinematicController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Flashback-style timeline editor for Boombox projects. The world stays visible behind the
 * transparent screen and the camera/expression tracks are scrubbed live through the controller.
 */
public final class BoomboxEditorScreen extends Screen {
    public enum Track {
        CAMERA,
        EXPRESSION,
        SHOT
    }

    public record Selection(Track track, int index) {
    }

    private enum DragMode {
        NONE,
        PLAYHEAD,
        KEY,
        PAN
    }

    private static final int COLOR_PANEL = 0xD610141C;
    private static final int COLOR_PANEL_EDGE = 0x55FFFFFF;
    private static final int COLOR_TEXT = 0xFFE6EAF2;
    private static final int COLOR_DIM = 0xFF8791A3;
    private static final int COLOR_ACCENT = 0xFFE8A33D;
    private static final int COLOR_CAMERA_KEY = 0xFFE8A33D;
    private static final int COLOR_CAMERA_INNER = 0xFFFFD58A;
    private static final int COLOR_EXPR_KEY = 0xFF5CC8FF;
    private static final int COLOR_CLEAR_KEY = 0xFF8E97A6;
    private static final int COLOR_PLAYHEAD = 0xFFFF5C66;
    private static final int COLOR_TRACK_BG = 0xFF151A23;
    private static final int COLOR_TRACK_LINE = 0xFF2A3342;
    private static final int COLOR_RULER_BG = 0xFF10151E;
    private static final int COLOR_SELECTED = 0xFFFFFFFF;

    private static final int TOP_BAR_HEIGHT = 26;
    private static final int ROW_HEIGHT = 20;
    private static final int TRACK_HEIGHT = 32;
    private static final int SHOT_TRACK_HEIGHT = 22;
    private static final int RULER_HEIGHT = 16;
    private static final int COLOR_SHOT = 0xFF7BD88F;
    private static final int COLOR_SHOT_SELECTED = 0xFFB8FFC6;

    private static final double MIN_VISIBLE_DURATION = 0.25;
    private static final double MAX_VISIBLE_DURATION = 120.0;
    private static final double[] NICE_STEPS = {0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 15.0, 30.0, 60.0, 120.0, 300.0};

    private final CinematicController controller = BoomboxClient.controller();

    private Track selectionTrack;
    private int selectionIndex = -1;

    private double playhead;
    private double viewStart;
    private double visibleDuration = 6.0;
    private boolean loop;
    private boolean showProjects;
    private int projectPage;
    private final List<String> projects = new ArrayList<>();
    private String statusMessage = "";
    private boolean pendingRebuild;

    private EditBox nameBox;
    private EditBox fpsBox;
    private int fpsLabelX;

    private EditBox fieldTime;
    private EditBox fieldFov;
    private EditBox fieldX;
    private EditBox fieldY;
    private EditBox fieldZ;
    private EditBox fieldYaw;
    private EditBox fieldPitch;
    private EditBox fieldRoll;
    private EditBox fieldExprTime;
    private EditBox fieldExprName;
    private EditBox fieldExprWeight;
    private EditBox fieldShotCamera;
    private EditBox fieldShotStart;
    private EditBox fieldShotEnd;
    private EditBox fieldShotBlend;

    private Button playButton;
    private Button loopButton;
    private Button easingButton;
    private Button cameraButton;
    private int toolbarEndX;
    private String editingCamera = CinematicProject.MAIN_CAMERA;
    private boolean showGuides;
    private final ProjectHistory history = new ProjectHistory();

    private DragMode dragMode = DragMode.NONE;
    private boolean dragUndoPushed;
    private double dragStartX;
    private double dragStartViewStart;
    private boolean hudHiddenByUs;

    public BoomboxEditorScreen() {
        super(Component.literal("Boombox Editor"));
    }

    // ---- lifecycle ----

    @Override
    public void added() {
        super.added();
        if (minecraft != null && !minecraft.gui.hud.isHidden()) {
            minecraft.gui.hud.toggle();
            hudHiddenByUs = true;
        }
        controller.beginEditorPreview();
        controller.editorScrub(playhead);
    }

    @Override
    protected void setInitialFocus() {
        // Do not focus the first EditBox automatically; keyboard shortcuts should work on open.
        clearFocus();
    }

    @Override
    protected void init() {
        super.init();
        pendingRebuild = false;
        nameBox = null;
        fpsBox = null;
        fieldTime = null;
        fieldFov = null;
        fieldX = null;
        fieldY = null;
        fieldZ = null;
        fieldYaw = null;
        fieldPitch = null;
        fieldRoll = null;
        fieldExprTime = null;
        fieldExprName = null;
        fieldExprWeight = null;
        fieldShotCamera = null;
        fieldShotStart = null;
        fieldShotEnd = null;
        fieldShotBlend = null;
        playButton = null;
        loopButton = null;
        easingButton = null;
        cameraButton = null;
        toolbarEndX = 0;

        if (showProjects) {
            buildProjectBrowser();
            return;
        }
        buildTopBar();
        buildTimelineToolbar();
        buildInspector();
    }

    @Override
    public void tick() {
        super.tick();
        if (pendingRebuild) {
            pendingRebuild = false;
            rebuildWidgets();
        }
        if (!controller.isEditorPreviewActive()) {
            return;
        }
        double duration = controller.project().duration();
        if (controller.isEditorPlaying()) {
            double time = controller.editorTime();
            if (duration > 0.0 && time >= duration) {
                if (loop) {
                    controller.editorPlayFrom(0.0);
                    playhead = 0.0;
                } else {
                    controller.editorPause();
                    playhead = duration;
                }
            } else {
                playhead = time;
            }
        }
        if (playButton != null) {
            String label = controller.isEditorPlaying() ? "Pause" : "Play";
            if (!label.equals(playButton.getMessage().getString())) {
                playButton.setMessage(Component.literal(label));
            }
        }
    }

    @Override
    public void removed() {
        if (minecraft != null) {
            controller.endEditorPreview(minecraft);
            if (hudHiddenByUs && minecraft.gui.hud.isHidden()) {
                minecraft.gui.hud.toggle();
            }
        }
        hudHiddenByUs = false;
        dragMode = DragMode.NONE;
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Keep the world preview clear behind the editor panels (no vanilla pause-menu dark wash).
    }

    private void requestRebuild() {
        pendingRebuild = true;
    }

    // ---- widget construction ----

    private Button button(String label, int x, int y, int w, int h, Button.OnPress onPress) {
        return addRenderableWidget(Button.builder(Component.literal(label), onPress).bounds(x, y, w, h).build());
    }

    private EditBox addField(int x, int y, int w, String value, String hint) {
        EditBox box = new EditBox(font, x, y, Math.max(20, w), 16, Component.literal(hint));
        box.setMaxLength(32);
        box.setValue(value);
        box.setHint(Component.literal(hint));
        addRenderableWidget(box);
        return box;
    }

    private void buildTopBar() {
        CinematicProject project = controller.project();
        int y = 5;
        int right = width - 8;
        button("Export", right - 50, y, 50, 16, b -> exportFromEditor());
        right -= 54;
        button("New", right - 36, y, 36, 16, b -> newFromFields());
        right -= 40;
        button("Open", right - 42, y, 42, 16, b -> openProjectBrowser());
        right -= 46;
        button("Save", right - 42, y, 42, 16, b -> saveFromFields());
        right -= 46;
        int fpsBoxX = right - 34;
        fpsLabelX = fpsBoxX - 22;
        fpsBox = new EditBox(font, fpsBoxX, y, 34, 16, Component.literal("FPS"));
        fpsBox.setMaxLength(8);
        fpsBox.setValue(formatFps(project.fps()));
        fpsBox.setHint(Component.literal("FPS"));
        addRenderableWidget(fpsBox);
        right -= 34 + 26;
        int nameX = 64;
        int nameW = Math.max(50, right - nameX);
        nameBox = new EditBox(font, nameX, y, nameW, 16, Component.literal("Project name"));
        nameBox.setMaxLength(64);
        nameBox.setValue(project.name());
        nameBox.setHint(Component.literal("project name"));
        addRenderableWidget(nameBox);
    }

    private void buildTimelineToolbar() {
        int x = timelineX() + 6;
        int y = timelineY() + 4;
        int h = 16;
        playButton = button(controller.isEditorPlaying() ? "Pause" : "Play", x, y, 42, h, b -> togglePlayback());
        x += 46;
        button("Stop", x, y, 38, h, b -> stopPreviewToStart());
        x += 42;
        loopButton = button(loop ? "Loop: ON" : "Loop: OFF", x, y, 62, h, b -> toggleLoop());
        x += 66;
        button("+ Cam", x, y, 46, h, b -> addCameraKeyAtPlayhead());
        x += 50;
        button("+ Expr", x, y, 50, h, b -> addExpressionKeyAtPlayhead());
        x += 54;
        button("Del", x, y, 32, h, b -> deleteSelected());
        x += 36;
        button("-", x, y, 18, h, b -> zoom(1.25));
        x += 22;
        button("+", x, y, 18, h, b -> zoom(0.8));
        x += 22;
        button("Fit", x, y, 28, h, b -> fitTimeline());
        x += 32;
        button("+ Shot", x, y, 46, h, b -> addShotAtPlayhead());
        x += 50;
        String camLabel = "Cam: " + editingCamera;
        if (camLabel.length() > 18) {
            camLabel = camLabel.substring(0, 15) + "...";
        }
        cameraButton = button(camLabel, x, y, 64, h, b -> cycleCamera());
        x += 68;
        toolbarEndX = x;
    }

    private void buildInspector() {
        if (!hasSelection()) {
            return;
        }
        int fieldsY = inspectorFieldsY();
        int lx = inspectorLeftFieldX();
        int rx = inspectorRightFieldX();
        int fw = inspectorFieldW();
        if (selectionTrack == Track.CAMERA) {
            CameraKeyframe key = cameraKeysForEditing().get(selectionIndex);
            fieldTime = addField(lx, fieldsY, fw, formatNumber(key.time()), "t");
            fieldFov = addField(rx, fieldsY, fw, formatNumber(key.fov()), "fov");
            fieldX = addField(lx, fieldsY + ROW_HEIGHT, fw, formatNumber(key.x()), "x");
            fieldY = addField(rx, fieldsY + ROW_HEIGHT, fw, formatNumber(key.y()), "y");
            fieldZ = addField(lx, fieldsY + ROW_HEIGHT * 2, fw, formatNumber(key.z()), "z");
            fieldYaw = addField(rx, fieldsY + ROW_HEIGHT * 2, fw, formatNumber(key.yaw()), "yaw");
            fieldPitch = addField(lx, fieldsY + ROW_HEIGHT * 3, fw, formatNumber(key.pitch()), "pitch");
            fieldRoll = addField(rx, fieldsY + ROW_HEIGHT * 3, fw, formatNumber(key.roll()), "roll");
            int contentX = inspectorContentX();
            int contentW = inspectorContentW();
            int buttonsY = fieldsY + ROW_HEIGHT * 4 + 4;
            easingButton = button("Easing: " + easingLabel(key.easing()), contentX, buttonsY, contentW, 16,
                    b -> cycleEasing());
            int half = (contentW - 4) / 2;
            button("Apply", contentX, buttonsY + 20, half, 16, b -> applyInspector());
            button("Use View", contentX + half + 4, buttonsY + 20, contentW - half - 4, 16, b -> poseFromView());
        } else if (selectionTrack == Track.EXPRESSION) {
            ExpressionKeyframe key = controller.project().expressionKeys().get(selectionIndex);
            fieldExprTime = addField(lx, fieldsY, fw, formatNumber(key.time()), "t");
            fieldExprWeight = addField(rx, fieldsY, fw, formatNumber(key.weight()), "weight");
            fieldExprName = addField(inspectorContentX() + 14, fieldsY + ROW_HEIGHT,
                    inspectorContentW() - 14, key.name(), "expression name");
            int contentX = inspectorContentX();
            int contentW = inspectorContentW();
            int buttonsY = fieldsY + ROW_HEIGHT * 2 + 4;
            int half = (contentW - 4) / 2;
            button("Clear", contentX, buttonsY, half, 16, b -> clearExpressionSelection());
            button("Apply", contentX + half + 4, buttonsY, contentW - half - 4, 16, b -> applyInspector());
        } else {
            Shot shot = project().shots().get(selectionIndex);
            fieldShotCamera = addField(inspectorContentX() + 16, fieldsY,
                    inspectorContentW() - 16, shot.camera(), "camera");
            fieldShotStart = addField(lx, fieldsY + ROW_HEIGHT, fw, formatNumber(shot.start()), "s");
            fieldShotEnd = addField(rx, fieldsY + ROW_HEIGHT, fw, formatNumber(shot.end()), "e");
            fieldShotBlend = addField(lx, fieldsY + ROW_HEIGHT * 2, fw, formatNumber(shot.blendIn()), "bl");
            int contentX = inspectorContentX();
            int contentW = inspectorContentW();
            int buttonsY = fieldsY + ROW_HEIGHT * 3 + 4;
            button("Apply", contentX, buttonsY, contentW, 16, b -> applyInspector());
        }
    }

    private void buildProjectBrowser() {
        refreshProjects();
        int px = projectPanelX();
        int py = projectPanelY();
        int pw = projectPanelW();
        int rows = projectRowsPerPage();
        int totalPages = Math.max(1, (projects.size() + rows - 1) / rows);
        if (projectPage >= totalPages) {
            projectPage = totalPages - 1;
        }
        if (projectPage < 0) {
            projectPage = 0;
        }
        int start = projectPage * rows;
        int shown = Math.min(rows, Math.max(0, projects.size() - start));
        for (int i = 0; i < shown; i++) {
            String name = projects.get(start + i);
            int by = py + 28 + i * 20;
            button(name, px + 10, by, pw - 20, 18, b -> loadFromBrowser(name));
        }
        int footerY = py + projectPanelH() - 24;
        button("Back", px + 10, footerY, 50, 18, b -> closeProjectBrowser());
        if (projectPage > 0) {
            button("<", px + pw - 64, footerY, 22, 18, b -> {
                projectPage--;
                requestRebuild();
            });
        }
        if (projectPage < totalPages - 1) {
            button(">", px + pw - 38, footerY, 22, 18, b -> {
                projectPage++;
                requestRebuild();
            });
        }
    }

    // ---- controller / model actions ----

    private CinematicProject project() {
        return controller.project();
    }

    private List<CameraKeyframe> cameraKeysForEditing() {
        return project().requireCamera(editingCamera).keys();
    }

    public String editingCamera() {
        return editingCamera;
    }

    public void setEditingCamera(String cameraName) {
        project().requireCamera(cameraName);
        if (!cameraName.equals(editingCamera)) {
            editingCamera = cameraName;
            clearSelection();
        }
        if (cameraButton != null) {
            String label = "Cam: " + editingCamera;
            if (label.length() > 18) {
                label = label.substring(0, 15) + "...";
            }
            cameraButton.setMessage(Component.literal(label));
        }
        requestRebuild();
    }

    private void cycleCamera() {
        List<String> names = project().cameraNames();
        if (names.isEmpty()) {
            return;
        }
        int current = names.indexOf(editingCamera);
        String next = names.get((current + 1) % names.size());
        setEditingCamera(next);
        statusMessage = "Editing camera: " + next;
    }

    private boolean hasSelection() {
        if (selectionTrack == null || selectionIndex < 0) {
            return false;
        }
        CinematicProject project = project();
        return switch (selectionTrack) {
            case CAMERA -> selectionIndex < cameraKeysForEditing().size();
            case EXPRESSION -> selectionIndex < project.expressionKeys().size();
            case SHOT -> selectionIndex < project.shots().size();
        };
    }

    private void clearSelection() {
        selectionTrack = null;
        selectionIndex = -1;
    }

    public Selection selection() {
        return hasSelection() ? new Selection(selectionTrack, selectionIndex) : null;
    }

    public void select(Track track, int index) {
        if (track == null || index < 0) {
            clearSelection();
            return;
        }
        CinematicProject project = project();
        int size = switch (track) {
            case CAMERA -> cameraKeysForEditing().size();
            case EXPRESSION -> project.expressionKeys().size();
            case SHOT -> project.shots().size();
        };
        if (index >= size) {
            clearSelection();
            return;
        }
        selectionTrack = track;
        selectionIndex = index;
        requestRebuild();
    }

    private void pushUndo() {
        history.push(project());
    }

    private void restoreSnapshot(CinematicProject restored) {
        controller.replaceProject(restored);
        if (project().camera(editingCamera) == null) {
            editingCamera = CinematicProject.MAIN_CAMERA;
        }
        clearSelection();
        controller.editorScrub(playhead);
    }

    public boolean undo() {
        CinematicProject restored = history.undo(project());
        if (restored == null) {
            statusMessage = "Nothing to undo";
            return false;
        }
        restoreSnapshot(restored);
        statusMessage = "Undo";
        requestRebuild();
        return true;
    }

    public boolean redo() {
        CinematicProject restored = history.redo(project());
        if (restored == null) {
            statusMessage = "Nothing to redo";
            return false;
        }
        restoreSnapshot(restored);
        statusMessage = "Redo";
        requestRebuild();
        return true;
    }

    public double playheadTime() {
        return playhead;
    }

    public boolean isLooping() {
        return loop;
    }

    public void setLoop(boolean value) {
        loop = value;
        if (loopButton != null) {
            loopButton.setMessage(Component.literal(loop ? "Loop: ON" : "Loop: OFF"));
        }
    }

    private void toggleLoop() {
        setLoop(!loop);
    }

    private void updatePlayButton() {
        if (playButton != null) {
            playButton.setMessage(Component.literal(controller.isEditorPlaying() ? "Pause" : "Play"));
        }
    }

    private void pauseEditorPlaybackAtPlayhead() {
        if (controller.isEditorPlaying()) {
            controller.editorPause();
            playhead = controller.editorTime();
            updatePlayButton();
        }
    }

    public void seek(double time) {
        pauseEditorPlaybackAtPlayhead();
        playhead = Math.max(0.0, time);
        controller.editorScrub(playhead);
        updatePlayButton();
    }

    public void togglePlayback() {
        if (controller.isEditorPlaying()) {
            controller.editorPause();
            playhead = controller.editorTime();
            updatePlayButton();
            return;
        }
        double duration = project().duration();
        double start = playhead;
        if (duration > 0.0 && start >= duration - 1e-6) {
            start = 0.0;
        }
        playhead = start;
        controller.editorScrub(start);
        controller.editorPlayFrom(start);
        updatePlayButton();
    }

    public void stopPreviewToStart() {
        controller.editorPause();
        playhead = 0.0;
        controller.editorScrub(0.0);
        updatePlayButton();
    }

    public boolean addCameraKeyAtPlayhead() {
        Minecraft client = minecraft != null ? minecraft : Minecraft.getInstance();
        CameraSample live = controller.liveCameraSample(client);
        if (live == null) {
            statusMessage = "Join a world first";
            return false;
        }
        pauseEditorPlaybackAtPlayhead();
        pushUndo();
        double time = roundTime(Math.max(0.0, playhead));
        CameraKeyframe key = new CameraKeyframe(time, live.x(), live.y(), live.z(),
                live.yaw(), live.pitch(), 0.0F, live.fov(), Easing.LINEAR);
        CinematicProject project = project();
        project.addCameraKey(editingCamera, key);
        int index = identityIndex(cameraKeysForEditing(), key);
        selectionTrack = Track.CAMERA;
        selectionIndex = index;
        controller.editorScrub(playhead);
        statusMessage = String.format(Locale.ROOT, "Added camera key at %.2fs (%s)", time, editingCamera);
        requestRebuild();
        return true;
    }

    public boolean addExpressionKeyAtPlayhead() {
        pauseEditorPlaybackAtPlayhead();
        pushUndo();
        double time = roundTime(Math.max(0.0, playhead));
        String name = defaultExpressionName();
        ExpressionKeyframe key = new ExpressionKeyframe(time, name, 1.0F);
        CinematicProject project = project();
        project.addExpressionKey(key);
        int index = identityIndexExpr(project, key);
        selectionTrack = Track.EXPRESSION;
        selectionIndex = index;
        controller.editorScrub(playhead);
        statusMessage = String.format(Locale.ROOT, "Added expression key at %.2fs", time);
        requestRebuild();
        return true;
    }

    /** Adds a two-second shot for the currently edited camera starting at the playhead. */
    public boolean addShotAtPlayhead() {
        pauseEditorPlaybackAtPlayhead();
        pushUndo();
        double start = roundTime(Math.max(0.0, playhead));
        double end = start + 2.0;
        Shot shot = new Shot(editingCamera, start, end, 0.0);
        CinematicProject project = project();
        project.addShot(shot);
        selectionTrack = Track.SHOT;
        selectionIndex = identityIndexShot(project, shot);
        controller.editorScrub(playhead);
        statusMessage = String.format(Locale.ROOT, "Added shot on %s at %.2f-%.2fs", editingCamera, start, end);
        requestRebuild();
        return true;
    }

    private String defaultExpressionName() {
        CinematicProject project = project();
        if (hasSelection() && selectionTrack == Track.EXPRESSION) {
            String selected = project.expressionKeys().get(selectionIndex).name();
            if (!selected.isBlank()) {
                return selected;
            }
        }
        List<ExpressionKeyframe> keys = project.expressionKeys();
        for (int i = keys.size() - 1; i >= 0; i--) {
            if (!keys.get(i).name().isBlank()) {
                return keys.get(i).name();
            }
        }
        List<String> names = CelerantBridge.expressionNames();
        return names.isEmpty() ? "happy" : names.get(0);
    }

    public boolean deleteSelected() {
        if (!hasSelection()) {
            statusMessage = "Select a key first";
            return false;
        }
        pauseEditorPlaybackAtPlayhead();
        pushUndo();
        Track removedTrack = selectionTrack;
        CinematicProject project = project();
        if (selectionTrack == Track.CAMERA) {
            project.removeCameraKey(editingCamera, selectionIndex);
        } else if (selectionTrack == Track.EXPRESSION) {
            project.removeExpressionKey(selectionIndex);
        } else {
            project.removeShot(selectionIndex);
        }
        clearSelection();
        controller.editorScrub(playhead);
        statusMessage = "Deleted " + removedTrack.name().toLowerCase(Locale.ROOT);
        requestRebuild();
        return true;
    }

    /** Retimes the selected key (used by key dragging and tests). */
    public boolean retimeSelected(double newTime) {
        if (!hasSelection()) {
            return false;
        }
        double time = roundTime(Math.max(0.0, newTime));
        CinematicProject project = project();
        if (selectionTrack == Track.CAMERA) {
            CameraKeyframe current = cameraKeysForEditing().get(selectionIndex);
            int index = project.replaceCameraKey(editingCamera, selectionIndex, current.withTime(time));
            selectionTrack = Track.CAMERA;
            selectionIndex = index;
            if (fieldTime != null) {
                fieldTime.setValue(formatNumber(time));
            }
        } else if (selectionTrack == Track.EXPRESSION) {
            ExpressionKeyframe current = project.expressionKeys().get(selectionIndex);
            int index = project.replaceExpressionKey(selectionIndex, current.withTime(time));
            selectionTrack = Track.EXPRESSION;
            selectionIndex = index;
            if (fieldExprTime != null) {
                fieldExprTime.setValue(formatNumber(time));
            }
        } else {
            return false;
        }
        return true;
    }

    public boolean applyInspector() {
        if (!hasSelection()) {
            return false;
        }
        CinematicProject project = project();
        try {
            if (selectionTrack == Track.CAMERA) {
                CameraKeyframe current = cameraKeysForEditing().get(selectionIndex);
                double time = parseNumber(fieldTime, "Time");
                if (time < 0.0) {
                    throw new IllegalArgumentException("Time must be >= 0");
                }
                double x = parseNumber(fieldX, "X");
                double y = parseNumber(fieldY, "Y");
                double z = parseNumber(fieldZ, "Z");
                float yaw = (float) parseNumber(fieldYaw, "Yaw");
                float pitch = (float) parseNumber(fieldPitch, "Pitch");
                float roll = (float) parseNumber(fieldRoll, "Roll");
                float fov = (float) parseNumber(fieldFov, "FOV");
                CameraKeyframe updated = new CameraKeyframe(time, x, y, z, yaw, pitch, roll, fov, current.easing());
                pushUndo();
                int index = project.replaceCameraKey(editingCamera, selectionIndex, updated);
                selectionTrack = Track.CAMERA;
                selectionIndex = index;
            } else if (selectionTrack == Track.EXPRESSION) {
                double time = parseNumber(fieldExprTime, "Time");
                if (time < 0.0) {
                    throw new IllegalArgumentException("Time must be >= 0");
                }
                String name = fieldExprName == null ? "" : fieldExprName.getValue().trim();
                float weight = (float) parseNumber(fieldExprWeight, "Weight");
                ExpressionKeyframe updated = new ExpressionKeyframe(time, name, weight);
                pushUndo();
                int index = project.replaceExpressionKey(selectionIndex, updated);
                selectionTrack = Track.EXPRESSION;
                selectionIndex = index;
            } else {
                String camera = fieldShotCamera == null ? "" : fieldShotCamera.getValue().trim();
                double start = parseNumber(fieldShotStart, "Start");
                double end = parseNumber(fieldShotEnd, "End");
                double blend = parseNumber(fieldShotBlend, "Blend");
                Shot current = project.shots().get(selectionIndex);
                Shot updated = new Shot(camera, start, end, blend, current.blendEasing());
                pushUndo();
                int index = project.replaceShot(selectionIndex, updated);
                selectionTrack = Track.SHOT;
                selectionIndex = index;
            }
            statusMessage = "Applied changes";
            requestRebuild();
            return true;
        } catch (RuntimeException exception) {
            statusMessage = messageOf(exception);
            return false;
        }
    }

    public boolean poseFromView() {
        if (!hasSelection() || selectionTrack != Track.CAMERA) {
            return false;
        }
        Minecraft client = minecraft != null ? minecraft : Minecraft.getInstance();
        CameraSample live = controller.liveCameraSample(client);
        if (live == null) {
            statusMessage = "Join a world first";
            return false;
        }
        CinematicProject project = project();
        CameraKeyframe current = cameraKeysForEditing().get(selectionIndex);
        CameraKeyframe updated = new CameraKeyframe(current.time(),
                live.x(), live.y(), live.z(), live.yaw(), live.pitch(),
                current.roll(), live.fov(), current.easing());
        pushUndo();
        int index = project.replaceCameraKey(editingCamera, selectionIndex, updated);
        selectionTrack = Track.CAMERA;
        selectionIndex = index;
        statusMessage = "Keyframe pose copied from player view";
        requestRebuild();
        return true;
    }

    private void clearExpressionSelection() {
        if (!hasSelection() || selectionTrack != Track.EXPRESSION) {
            return;
        }
        CinematicProject project = project();
        ExpressionKeyframe current = project.expressionKeys().get(selectionIndex);
        pushUndo();
        int index = project.replaceExpressionKey(selectionIndex,
                new ExpressionKeyframe(current.time(), "", 0.0F));
        selectionTrack = Track.EXPRESSION;
        selectionIndex = index;
        statusMessage = "Expression key now clears the active expression";
        requestRebuild();
    }

    private void cycleEasing() {
        if (!hasSelection() || selectionTrack != Track.CAMERA) {
            return;
        }
        CinematicProject project = project();
        CameraKeyframe current = cameraKeysForEditing().get(selectionIndex);
        Easing[] values = Easing.values();
        Easing next = values[(current.easing().ordinal() + 1) % values.length];
        pushUndo();
        int index = project.replaceCameraKey(editingCamera, selectionIndex, current.withEasing(next));
        selectionTrack = Track.CAMERA;
        selectionIndex = index;
        if (easingButton != null) {
            easingButton.setMessage(Component.literal("Easing: " + easingLabel(next)));
        }
        statusMessage = "Easing: " + easingLabel(next);
    }

    // ---- project actions ----

    private void saveFromFields() {
        if (nameBox == null || fpsBox == null) {
            return;
        }
        String name = nameBox.getValue().trim();
        if (!ProjectStore.isValidName(name)) {
            statusMessage = "Invalid project name (use 1-64 letters, digits, '_' or '-')";
            return;
        }
        double fps;
        try {
            fps = parseFps(fpsBox.getValue());
        } catch (IllegalArgumentException exception) {
            statusMessage = exception.getMessage();
            return;
        }
        try {
            project().setFps(fps);
            statusMessage = controller.saveProjectAs(name);
        } catch (RuntimeException exception) {
            statusMessage = messageOf(exception);
        }
    }

    private void newFromFields() {
        if (nameBox == null) {
            return;
        }
        String name = nameBox.getValue().trim();
        try {
            String message = controller.newProject(name);
            playhead = 0.0;
            viewStart = 0.0;
            visibleDuration = 6.0;
            editingCamera = CinematicProject.MAIN_CAMERA;
            history.clear();
            clearSelection();
            controller.editorScrub(0.0);
            statusMessage = message;
            requestRebuild();
        } catch (RuntimeException exception) {
            statusMessage = messageOf(exception);
        }
    }

    private void openProjectBrowser() {
        showProjects = true;
        projectPage = 0;
        refreshProjects();
        requestRebuild();
    }

    private void closeProjectBrowser() {
        showProjects = false;
        requestRebuild();
    }

    private void refreshProjects() {
        projects.clear();
        projects.addAll(ProjectStore.list(Minecraft.getInstance().gameDirectory.toPath()));
    }

    private void loadFromBrowser(String name) {
        try {
            String message = controller.loadProject(name);
            playhead = 0.0;
            viewStart = 0.0;
            visibleDuration = 6.0;
            editingCamera = CinematicProject.MAIN_CAMERA;
            history.clear();
            clearSelection();
            controller.editorScrub(0.0);
            showProjects = false;
            statusMessage = message;
        } catch (RuntimeException exception) {
            statusMessage = messageOf(exception);
        }
        requestRebuild();
    }

    private void exportFromEditor() {
        if (fpsBox != null) {
            try {
                project().setFps(parseFps(fpsBox.getValue()));
            } catch (IllegalArgumentException exception) {
                statusMessage = exception.getMessage();
                return;
            }
        }
        CinematicProject project = project();
        int cameraKeys = 0;
        for (var track : project.cameras()) {
            cameraKeys += track.keys().size();
        }
        if (cameraKeys < 2 || project.duration() <= 0.0 || !project.hasCameraContent()) {
            statusMessage = "Need at least two camera keys before export";
            return;
        }
        Minecraft client = minecraft;
        controller.endEditorPreview(client);
        client.gui.setScreen(null);
        try {
            String message = controller.startExport(0.0);
            sendChat(client, message);
        } catch (RuntimeException exception) {
            sendChat(client, messageOf(exception));
        }
    }

    // ---- timeline view helpers ----

    private int timelineHeight() {
        int preferred = height * 2 / 5 + 24;
        return Math.max(176, Math.min(208, preferred));
    }

    private int timelineX() {
        return 8;
    }

    private int timelineW() {
        return Math.max(120, width - 16);
    }

    private int timelineY() {
        return height - timelineHeight() - 8;
    }

    private int inspectorWidth() {
        return Math.min(210, Math.max(168, width / 3));
    }

    private int inspectorX() {
        return width - inspectorWidth() - 8;
    }

    private int inspectorY() {
        return TOP_BAR_HEIGHT + 6;
    }

    private int inspectorBottom() {
        return timelineY() - 6;
    }

    private int inspectorContentX() {
        return inspectorX() + 6;
    }

    private int inspectorContentW() {
        return inspectorWidth() - 12;
    }

    private int inspectorFieldsY() {
        return inspectorY() + 34;
    }

    private int inspectorColW() {
        return (inspectorContentW() - 4) / 2;
    }

    private int inspectorLeftFieldX() {
        return inspectorContentX() + 14;
    }

    private int inspectorRightColX() {
        return inspectorContentX() + inspectorColW() + 4;
    }

    private int inspectorRightFieldX() {
        return inspectorRightColX() + 14;
    }

    private int inspectorFieldW() {
        return inspectorColW() - 14;
    }

    private int contentLeft() {
        return timelineX() + 72;
    }

    private int contentRight() {
        return timelineX() + timelineW() - 8;
    }

    private int contentWidth() {
        return Math.max(1, contentRight() - contentLeft());
    }

    private int rulerY() {
        return timelineY() + 26;
    }

    private int cameraTrackY() {
        return rulerY() + RULER_HEIGHT + 2;
    }

    private int exprTrackY() {
        return cameraTrackY() + TRACK_HEIGHT + 4;
    }

    private int shotTrackY() {
        return exprTrackY() + TRACK_HEIGHT + 4;
    }

    private int timelineFooterY() {
        return timelineY() + timelineHeight() - 12;
    }

    private double timeToX(double time) {
        return contentLeft() + (time - viewStart) / visibleDuration * contentWidth();
    }

    private double xToTime(double x) {
        return viewStart + (x - contentLeft()) / contentWidth() * visibleDuration;
    }

    private boolean inTimeline(double x, double y) {
        return x >= timelineX() && x <= timelineX() + timelineW()
                && y >= timelineY() && y <= timelineY() + timelineHeight();
    }

    private double clampViewStart(double value) {
        double maxStart = Math.max(0.0, project().duration() + 30.0);
        return Math.max(0.0, Math.min(maxStart, value));
    }

    private static boolean inRect(double x, double y, int x1, int y1, int x2, int y2) {
        return x >= x1 && x <= x2 && y >= y1 && y <= y2;
    }

    private Selection hitTestKey(double mouseX, double mouseY) {
        CinematicProject project = project();
        if (mouseY >= cameraTrackY() && mouseY <= cameraTrackY() + TRACK_HEIGHT) {
            Selection best = null;
            double bestDistance = 8.0;
            List<CameraKeyframe> keys = cameraKeysForEditing();
            for (int i = 0; i < keys.size(); i++) {
                double distance = Math.abs(timeToX(keys.get(i).time()) - mouseX);
                if (distance <= bestDistance) {
                    bestDistance = distance;
                    best = new Selection(Track.CAMERA, i);
                }
            }
            if (best != null) {
                return best;
            }
        } else if (mouseY >= exprTrackY() && mouseY <= exprTrackY() + TRACK_HEIGHT) {
            Selection best = null;
            double bestDistance = 8.0;
            List<ExpressionKeyframe> keys = project.expressionKeys();
            for (int i = 0; i < keys.size(); i++) {
                double distance = Math.abs(timeToX(keys.get(i).time()) - mouseX);
                if (distance <= bestDistance) {
                    bestDistance = distance;
                    best = new Selection(Track.EXPRESSION, i);
                }
            }
            if (best != null) {
                return best;
            }
        } else if (mouseY >= shotTrackY() && mouseY <= shotTrackY() + SHOT_TRACK_HEIGHT) {
            double time = xToTime(mouseX);
            List<Shot> shots = project.shots();
            for (int i = shots.size() - 1; i >= 0; i--) {
                Shot shot = shots.get(i);
                if (time >= shot.start() && time <= shot.end()) {
                    return new Selection(Track.SHOT, i);
                }
            }
        }
        return null;
    }

    public void zoom(double factor) {
        double center = viewStart + visibleDuration / 2.0;
        double newDuration = clamp(visibleDuration * factor, MIN_VISIBLE_DURATION, MAX_VISIBLE_DURATION);
        visibleDuration = newDuration;
        viewStart = clampViewStart(center - newDuration / 2.0);
    }

    private void zoomAt(double mouseX, double scrollY) {
        double anchorTime = xToTime(mouseX);
        double factor = Math.pow(1.25, -scrollY);
        double newDuration = clamp(visibleDuration * factor, MIN_VISIBLE_DURATION, MAX_VISIBLE_DURATION);
        double ratio = clamp((mouseX - contentLeft()) / contentWidth(), 0.0, 1.0);
        visibleDuration = newDuration;
        viewStart = clampViewStart(anchorTime - ratio * newDuration);
    }

    private void fitTimeline() {
        double duration = Math.max(2.0, project().duration() * 1.1 + 0.5);
        visibleDuration = clamp(duration, MIN_VISIBLE_DURATION, MAX_VISIBLE_DURATION);
        viewStart = 0.0;
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (super.mouseClicked(event, doubled)) {
            return true;
        }
        if (showProjects) {
            return true;
        }
        double mouseX = event.x();
        double mouseY = event.y();
        if (!inTimeline(mouseX, mouseY)) {
            return false;
        }
        clearFocus();
        pauseEditorPlaybackAtPlayhead();
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_RIGHT || button == InputConstants.MOUSE_BUTTON_MIDDLE) {
            dragMode = DragMode.PAN;
            dragStartX = mouseX;
            dragStartViewStart = viewStart;
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        Selection hit = hitTestKey(mouseX, mouseY);
        if (hit != null) {
            selectionTrack = hit.track();
            selectionIndex = hit.index();
            dragMode = hit.track() == Track.SHOT ? DragMode.NONE : DragMode.KEY;
            dragUndoPushed = false;
            requestRebuild();
            return true;
        }
        dragMode = DragMode.PLAYHEAD;
        seek(xToTime(mouseX));
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragMode != DragMode.NONE) {
            double mouseX = event.x();
            if (dragMode == DragMode.PAN) {
                double delta = (mouseX - dragStartX) / contentWidth() * visibleDuration;
                viewStart = clampViewStart(dragStartViewStart - delta);
                return true;
            }
            if (dragMode == DragMode.PLAYHEAD) {
                seek(xToTime(mouseX));
                return true;
            }
            if (dragMode == DragMode.KEY) {
                if (!hasSelection()) {
                    dragMode = DragMode.NONE;
                    return false;
                }
                if (!dragUndoPushed) {
                    pushUndo();
                    dragUndoPushed = true;
                }
                double newTime = Math.max(0.0, xToTime(mouseX));
                if (event.hasShiftDown()) {
                    newTime = Math.round(newTime / 0.05) * 0.05;
                }
                retimeSelected(newTime);
                return true;
            }
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragMode != DragMode.NONE) {
            dragMode = DragMode.NONE;
            dragUndoPushed = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!showProjects && inTimeline(mouseX, mouseY) && verticalAmount != 0.0) {
            zoomAt(mouseX, verticalAmount);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (showProjects) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                closeProjectBrowser();
                return true;
            }
            return super.keyPressed(event);
        }
        boolean editingText = getFocused() instanceof EditBox;
        int key = event.key();
        if (key == InputConstants.KEY_RETURN && hasSelection()) {
            applyInspector();
            return true;
        }
        if (!editingText) {
            double step = event.hasShiftDown() ? 1.0 : 0.1;
            if (key == InputConstants.KEY_SPACE) {
                togglePlayback();
                return true;
            }
            if (key == InputConstants.KEY_LEFT) {
                seek(playhead - step);
                return true;
            }
            if (key == InputConstants.KEY_RIGHT) {
                seek(playhead + step);
                return true;
            }
            if (key == InputConstants.KEY_HOME) {
                seek(0.0);
                return true;
            }
            if (key == InputConstants.KEY_END) {
                seek(project().duration());
                return true;
            }
            if (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE) {
                deleteSelected();
                return true;
            }
            if (key == InputConstants.KEY_K) {
                addCameraKeyAtPlayhead();
                return true;
            }
            if (key == InputConstants.KEY_E && !event.hasControlDown()) {
                addExpressionKeyAtPlayhead();
                return true;
            }
            if (key == InputConstants.KEY_S && event.hasControlDown()) {
                saveFromFields();
                return true;
            }
            if (key == InputConstants.KEY_Z && event.hasControlDown()) {
                if (event.hasShiftDown()) {
                    redo();
                } else {
                    undo();
                }
                return true;
            }
            if (key == InputConstants.KEY_Y && event.hasControlDown()) {
                redo();
                return true;
            }
            if (key == InputConstants.KEY_G) {
                showGuides = !showGuides;
                statusMessage = showGuides ? "Guides: ON" : "Guides: OFF";
                return true;
            }
        }
        return super.keyPressed(event);
    }

    // ---- rendering ----

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (showProjects) {
            drawProjectBrowser(graphics);
        } else {
            BoomboxOverlay.extractEditorPreview(graphics);
            if (showGuides) {
                drawGuides(graphics);
            }
            drawTopBar(graphics);
            drawTimeline(graphics, mouseX, mouseY);
            drawInspector(graphics, mouseX, mouseY);
            drawStatus(graphics);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private void drawGuides(GuiGraphicsExtractor graphics) {
        int top = TOP_BAR_HEIGHT + 1;
        int bottom = timelineY();
        if (bottom <= top + 10) {
            return;
        }
        int color = 0x66FFFFFF;
        for (int i = 1; i <= 2; i++) {
            int x = width * i / 3;
            graphics.fill(x, top, x + 1, bottom, color);
            int y = top + (bottom - top) * i / 3;
            graphics.fill(0, y, width, y + 1, color);
        }
        int safeX = width / 20;
        int safeY = (bottom - top) / 20;
        graphics.outline(safeX, top + safeY, Math.max(1, width - safeX * 2),
                Math.max(1, bottom - top - safeY * 2), 0x88FFD58A);
        int cx = width / 2;
        int cy = top + (bottom - top) / 2;
        graphics.fill(cx - 8, cy, cx + 9, cy + 1, 0x99FFD58A);
        graphics.fill(cx, cy - 8, cx + 1, cy + 9, 0x99FFD58A);
    }

    private void drawTopBar(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, TOP_BAR_HEIGHT, COLOR_PANEL);
        graphics.fill(0, TOP_BAR_HEIGHT, width, TOP_BAR_HEIGHT + 1, COLOR_PANEL_EDGE);
        graphics.text(font, "BOOMBOX", 8, 9, COLOR_ACCENT);
        graphics.text(font, "FPS", fpsLabelX, 9, COLOR_DIM);
    }

    private void drawPanel(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, COLOR_PANEL);
        graphics.outline(x, y, x + w, y + h, COLOR_PANEL_EDGE);
    }

    private void drawTimeline(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int tx = timelineX();
        int ty = timelineY();
        int tw = timelineW();
        int th = timelineHeight();
        drawPanel(graphics, tx, ty, tw, th);

        String timeText = String.format(Locale.ROOT, "%.2f / %.2fs  (%.2fs view)", playhead, project().duration(), visibleDuration);
        int timeX = tx + tw - 8 - font.width(timeText);
        if (timeX > toolbarEndX + 6) {
            graphics.text(font, timeText, timeX, ty + 8, COLOR_DIM);
        }

        int left = contentLeft();
        int right = contentRight();
        int rulerTop = rulerY();
        int rulerBottom = rulerTop + RULER_HEIGHT;
        int camTop = cameraTrackY();
        int camMid = camTop + TRACK_HEIGHT / 2;
        int exprTop = exprTrackY();
        int exprMid = exprTop + TRACK_HEIGHT / 2;
        int shotTop = shotTrackY();
        int shotMid = shotTop + SHOT_TRACK_HEIGHT / 2;
        int shotBottom = shotTop + SHOT_TRACK_HEIGHT;

        // Track labels in the fixed left column.
        graphics.text(font, "CAMERA", tx + 8, camMid - 4, COLOR_CAMERA_KEY);
        graphics.text(font, "EXPR", tx + 8, exprMid - 4, COLOR_EXPR_KEY);
        graphics.text(font, "SHOT", tx + 8, shotMid - 4, COLOR_SHOT);
        graphics.fill(tx + 68, camTop, tx + 69, shotBottom, COLOR_TRACK_LINE);

        graphics.enableScissor(left, rulerTop, right, shotBottom);
        try {
            graphics.fill(left, rulerTop, right, rulerBottom, COLOR_RULER_BG);
            graphics.fill(left, camTop, right, camTop + TRACK_HEIGHT, COLOR_TRACK_BG);
            graphics.fill(left, exprTop, right, exprTop + TRACK_HEIGHT, COLOR_TRACK_BG);
            graphics.fill(left, shotTop, right, shotBottom, 0xFF11161F);
            graphics.fill(left, camMid, right, camMid + 1, COLOR_TRACK_LINE);
            graphics.fill(left, exprMid, right, exprMid + 1, COLOR_TRACK_LINE);
            graphics.fill(left, shotMid, right, shotMid + 1, COLOR_TRACK_LINE);

            double pxPerSecond = contentWidth() / visibleDuration;
            double step = chooseStep(pxPerSecond);
            double minor = Math.max(step / 5.0, 1e-6);
            double end = viewStart + visibleDuration;
            double first = Math.ceil(viewStart / minor) * minor;
            int iterations = 0;
            for (double t = first; t <= end + 1e-9 && iterations < 2000; t += minor, iterations++) {
                if (t < -1e-9) {
                    continue;
                }
                int x = (int) Math.round(timeToX(t));
                boolean major = Math.abs(t / step - Math.rint(t / step)) < 1e-6;
                int tickTop = major ? rulerTop + 4 : rulerTop + 10;
                graphics.fill(x, tickTop, x + 1, rulerBottom, major ? 0xFFB8C2D6 : 0xFF5A667A);
                if (major) {
                    graphics.text(font, formatTime(t), x + 2, rulerTop + 2, COLOR_DIM);
                }
            }

            for (Marker marker : project().markers()) {
                int mx = (int) Math.round(timeToX(marker.time()));
                if (mx < left - 2 || mx > right + 2) {
                    continue;
                }
                graphics.fill(mx, rulerTop + 1, mx + 2, rulerBottom, 0xFFFF7AD9);
            }
            for (HitKeyframe hit : project().hits()) {
                int hx = (int) Math.round(timeToX(hit.time()));
                graphics.fill(hx, rulerBottom - 5, hx + 1, rulerBottom, 0xFFFF9A5C);
            }

            List<CameraKeyframe> cameraKeys = cameraKeysForEditing();
            for (int i = 0; i + 1 < cameraKeys.size(); i++) {
                int x1 = (int) Math.round(timeToX(cameraKeys.get(i).time()));
                int x2 = (int) Math.round(timeToX(cameraKeys.get(i + 1).time()));
                if (x2 > x1) {
                    graphics.fill(x1, camMid, x2, camMid + 1, 0x66E8A33D);
                }
            }
            for (int i = 0; i < cameraKeys.size(); i++) {
                int x = (int) Math.round(timeToX(cameraKeys.get(i).time()));
                if (x < left - 10 || x > right + 10) {
                    continue;
                }
                boolean selected = selectionTrack == Track.CAMERA && selectionIndex == i;
                if (selected) {
                    fillDiamond(graphics, x, camMid, 7, COLOR_SELECTED);
                }
                fillDiamond(graphics, x, camMid, 5, COLOR_CAMERA_KEY);
                fillDiamond(graphics, x, camMid, 2, COLOR_CAMERA_INNER);
            }

            List<ExpressionKeyframe> expressionKeys = project().expressionKeys();
            for (int i = 0; i < expressionKeys.size(); i++) {
                int x = (int) Math.round(timeToX(expressionKeys.get(i).time()));
                if (x < left - 10 || x > right + 10) {
                    continue;
                }
                ExpressionKeyframe key = expressionKeys.get(i);
                boolean selected = selectionTrack == Track.EXPRESSION && selectionIndex == i;
                int color = key.clears() ? COLOR_CLEAR_KEY : COLOR_EXPR_KEY;
                if (key.timed()) {
                    int xEnd = (int) Math.round(timeToX(key.time() + key.duration()));
                    if (xEnd > x) {
                        graphics.fill(x, exprMid - 3, xEnd, exprMid + 4, 0x445CC8FF);
                        graphics.fill(x, exprMid - 3, xEnd, exprMid - 2, 0xAA5CC8FF);
                    }
                }
                if (selected) {
                    fillDiamond(graphics, x, exprMid, 7, COLOR_SELECTED);
                }
                fillDiamond(graphics, x, exprMid, 5, color);
                if (key.clears()) {
                    fillDiamond(graphics, x, exprMid, 2, COLOR_TRACK_BG);
                } else {
                    fillDiamond(graphics, x, exprMid, 2, 0xFF1D5C80);
                }
            }

            List<Shot> shots = project().shots();
            for (int i = 0; i < shots.size(); i++) {
                Shot shot = shots.get(i);
                int x1 = (int) Math.round(timeToX(shot.start()));
                int x2 = (int) Math.round(timeToX(shot.end()));
                int clipLeft = Math.max(left, x1);
                int clipRight = Math.min(right, x2);
                if (clipRight <= clipLeft) {
                    continue;
                }
                boolean selected = selectionTrack == Track.SHOT && selectionIndex == i;
                int fill = selected ? COLOR_SHOT_SELECTED : COLOR_SHOT;
                graphics.fill(clipLeft, shotTop + 2, clipRight, shotBottom - 1, selected ? 0xBB7BD88F : 0x667BD88F);
                graphics.outline(clipLeft, shotTop + 2, clipRight - clipLeft, SHOT_TRACK_HEIGHT - 3, fill);
                String label = shot.camera() + (shot.blendIn() > 0.0 ? " +" + formatNumber(shot.blendIn()) : "");
                if (clipRight - clipLeft > 14) {
                    String trimmed = font.plainSubstrByWidth(label, Math.max(4, clipRight - clipLeft - 6));
                    graphics.text(font, trimmed, clipLeft + 3, shotTop + 7, selected ? 0xFF0B1A0F : 0xFFD9FFE2);
                }
            }

            double duration = project().duration();
            if (duration > 0.0) {
                int dx = (int) Math.round(timeToX(duration));
                if (dx >= left && dx <= right) {
                    graphics.fill(dx, camTop, dx + 1, shotBottom, 0x55FFFFFF);
                }
            }

            int px = (int) Math.round(timeToX(playhead));
            if (px >= left - 1 && px <= right + 1) {
                graphics.fill(px, rulerTop, px + 1, shotBottom, COLOR_PLAYHEAD);
                fillDiamond(graphics, px, rulerTop + 4, 4, COLOR_PLAYHEAD);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private void drawInspector(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int ix = inspectorX();
        int iy = inspectorY();
        int iw = inspectorWidth();
        int ih = Math.max(60, inspectorBottom() - iy);
        drawPanel(graphics, ix, iy, iw, ih);
        graphics.text(font, "INSPECTOR", ix + 6, iy + 5, COLOR_ACCENT);

        if (!hasSelection()) {
            int cx = inspectorContentX();
            graphics.text(font, "No key selected", cx, iy + 22, COLOR_TEXT);
            graphics.text(font, "Click a key on the", cx, iy + 40, COLOR_DIM);
            graphics.text(font, "timeline to edit it.", cx, iy + 52, COLOR_DIM);
            graphics.text(font, "Drag keys to retime.", cx, iy + 70, COLOR_DIM);
            graphics.text(font, "Use + Cam / + Expr", cx, iy + 88, COLOR_DIM);
            graphics.text(font, "to add keys.", cx, iy + 100, COLOR_DIM);
            return;
        }

        int fieldsY = inspectorFieldsY();
        CinematicProject project = project();
        if (selectionTrack == Track.CAMERA) {
            CameraKeyframe key = cameraKeysForEditing().get(selectionIndex);
            graphics.text(font, String.format(Locale.ROOT, "%s key #%d  %.2fs", editingCamera, selectionIndex + 1,
                    key.time()), inspectorContentX(), iy + 19, COLOR_TEXT);
            int lx = inspectorContentX();
            int rx = inspectorRightColX();
            String[] leftLabels = {"T", "X", "Z", "Pt"};
            String[] rightLabels = {"F", "Y", "Yw", "Rl"};
            for (int row = 0; row < 4; row++) {
                int labelY = fieldsY + row * ROW_HEIGHT + 4;
                graphics.text(font, leftLabels[row], lx, labelY, COLOR_DIM);
                graphics.text(font, rightLabels[row], rx, labelY, COLOR_DIM);
            }
            int buttonsY = fieldsY + ROW_HEIGHT * 4 + 4;
            if (buttonsY + 52 <= inspectorBottom() - 4) {
                graphics.text(font, "Shift = snap 0.05s", inspectorContentX(), buttonsY + 42, COLOR_DIM);
            }
        } else if (selectionTrack == Track.EXPRESSION) {
            ExpressionKeyframe key = project.expressionKeys().get(selectionIndex);
            graphics.text(font, String.format(Locale.ROOT, "Expression key #%d  %.2fs", selectionIndex + 1, key.time()),
                    inspectorContentX(), iy + 19, COLOR_TEXT);
            graphics.text(font, "T", inspectorContentX(), fieldsY + 4, COLOR_DIM);
            graphics.text(font, "W", inspectorRightColX(), fieldsY + 4, COLOR_DIM);
            graphics.text(font, "E", inspectorContentX(), fieldsY + ROW_HEIGHT + 4, COLOR_DIM);
        } else {
            Shot shot = project.shots().get(selectionIndex);
            graphics.text(font, String.format(Locale.ROOT, "Shot #%d  %.2f-%.2fs", selectionIndex + 1, shot.start(),
                    shot.end()), inspectorContentX(), iy + 19, COLOR_TEXT);
            graphics.text(font, "Cam", inspectorContentX(), fieldsY + 4, COLOR_DIM);
            graphics.text(font, "S", inspectorContentX(), fieldsY + ROW_HEIGHT + 4, COLOR_DIM);
            graphics.text(font, "E", inspectorRightColX(), fieldsY + ROW_HEIGHT + 4, COLOR_DIM);
            graphics.text(font, "Bl", inspectorContentX(), fieldsY + ROW_HEIGHT * 2 + 4, COLOR_DIM);
        }
    }

    private void drawStatus(GuiGraphicsExtractor graphics) {
        String text = statusMessage;
        if (text == null || text.isBlank()) {
            text = "Space play  |  drag keys  |  scroll zoom  |  right-drag pan  |  G guides  |  Ctrl+Z/Y undo/redo";
        }
        int maxWidth = Math.max(20, timelineW() - 12);
        String trimmed = font.plainSubstrByWidth(text, maxWidth);
        graphics.text(font, trimmed, timelineX() + 6, timelineFooterY(), COLOR_DIM);
    }

    private int projectRowsPerPage() {
        return Math.max(1, Math.min(8, (height - 170) / 20));
    }

    private int projectPanelW() {
        return Math.min(280, Math.max(180, width - 32));
    }

    private int projectPanelH() {
        return 28 + projectRowsPerPage() * 20 + 28;
    }

    private int projectPanelX() {
        return (width - projectPanelW()) / 2;
    }

    private int projectPanelY() {
        return (height - projectPanelH()) / 2;
    }

    private void drawProjectBrowser(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0x99000000);
        int px = projectPanelX();
        int py = projectPanelY();
        int pw = projectPanelW();
        int ph = projectPanelH();
        drawPanel(graphics, px, py, pw, ph);
        graphics.text(font, "OPEN PROJECT", px + 10, py + 8, COLOR_ACCENT);
        if (projects.isEmpty()) {
            graphics.text(font, "No saved projects", px + 10, py + 30, COLOR_DIM);
        }
        int rows = projectRowsPerPage();
        int totalPages = Math.max(1, (projects.size() + rows - 1) / rows);
        String page = "Page " + (projectPage + 1) + "/" + totalPages;
        int pageX = px + pw - 70 - font.width(page);
        int footerY = py + ph - 19;
        if (pageX > px + 66) {
            graphics.text(font, page, pageX, footerY, COLOR_DIM);
        }
        if (statusMessage != null && !statusMessage.isBlank()) {
            int maxWidth = Math.max(20, pageX - (px + 66) - 4);
            graphics.text(font, font.plainSubstrByWidth(statusMessage, maxWidth), px + 66, footerY, COLOR_DIM);
        }
    }

    private static void fillDiamond(GuiGraphicsExtractor graphics, int cx, int cy, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = radius - Math.abs(dy);
            graphics.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    private static double chooseStep(double pxPerSecond) {
        for (double step : NICE_STEPS) {
            if (step * pxPerSecond >= 54.0) {
                return step;
            }
        }
        return NICE_STEPS[NICE_STEPS.length - 1];
    }

    // ---- formatting / parsing ----

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double roundTime(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private static String formatTime(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-6) {
            return String.format(Locale.ROOT, "%.0fs", value);
        }
        return String.format(Locale.ROOT, "%.1fs", value);
    }

    private static String formatNumber(double value) {
        String text = String.format(Locale.ROOT, "%.3f", value);
        if (text.indexOf('.') >= 0) {
            text = text.replaceAll("0+$", "");
            text = text.replaceAll("\\.$", "");
        }
        if ("-0".equals(text)) {
            text = "0";
        }
        return text;
    }

    private static String formatFps(double fps) {
        if (Math.abs(fps - Math.rint(fps)) < 1e-6) {
            return Long.toString(Math.round(fps));
        }
        return String.format(Locale.ROOT, "%.2f", fps);
    }

    private static String easingLabel(Easing easing) {
        return easing.name().toLowerCase(Locale.ROOT);
    }

    private static double parseFps(String text) {
        double value;
        try {
            value = Double.parseDouble(text == null ? "" : text.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("FPS must be a number");
        }
        if (!Double.isFinite(value) || value < CinematicProject.MIN_FPS || value > CinematicProject.MAX_FPS) {
            throw new IllegalArgumentException("FPS must be within 1..240");
        }
        return value;
    }

    private static double parseNumber(EditBox box, String label) {
        if (box == null) {
            throw new IllegalArgumentException(label + " is required");
        }
        String text = box.getValue() == null ? "" : box.getValue().trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException(label + " is required");
        }
        try {
            double value = Double.parseDouble(text);
            if (!Double.isFinite(value)) {
                throw new NumberFormatException("not finite");
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(label + " must be a number");
        }
    }

    private static String messageOf(RuntimeException exception) {
        return exception.getMessage() == null ? exception.toString() : exception.getMessage();
    }

    private static int identityIndex(List<CameraKeyframe> keys, CameraKeyframe keyframe) {
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) == keyframe) {
                return i;
            }
        }
        return Math.max(0, keys.indexOf(keyframe));
    }

    private static int identityIndexExpr(CinematicProject project, ExpressionKeyframe keyframe) {
        List<ExpressionKeyframe> keys = project.expressionKeys();
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) == keyframe) {
                return i;
            }
        }
        return Math.max(0, keys.indexOf(keyframe));
    }

    private static int identityIndexShot(CinematicProject project, Shot shot) {
        List<Shot> shots = project.shots();
        for (int i = 0; i < shots.size(); i++) {
            if (shots.get(i) == shot) {
                return i;
            }
        }
        return Math.max(0, shots.indexOf(shot));
    }

    private static void sendChat(Minecraft client, String text) {
        if (client != null && client.player != null) {
            client.player.sendSystemMessage(Component.literal("[Boombox] " + text));
        }
    }
}
