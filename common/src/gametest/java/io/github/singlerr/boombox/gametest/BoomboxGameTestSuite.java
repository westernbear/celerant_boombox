package io.github.singlerr.boombox.gametest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.joml.Vector3f;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;

import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.BoomboxCommands;
import io.github.singlerr.boombox.client.BoomboxPostEffect;
import io.github.singlerr.boombox.client.CelerantBridge;
import io.github.singlerr.boombox.client.CinematicController;
import io.github.singlerr.boombox.client.WorldReplay;
import io.github.singlerr.boombox.client.editor.BoomboxEditorScreen;
import io.github.singlerr.boombox.cinematic.CameraKeyframe;
import io.github.singlerr.boombox.cinematic.CameraSample;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.ExpressionKeyframe;
import io.github.singlerr.boombox.cinematic.FrameExporter;
import io.github.singlerr.boombox.cinematic.Marker;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import io.github.singlerr.boombox.cinematic.RenderSettings;
import io.github.singlerr.boombox.cinematic.Shot;
import io.github.singlerr.boombox.cinematic.SubtitleCue;
import io.github.singlerr.boombox.cinematic.Take;
import io.github.singlerr.boombox.cinematic.TakeStore;
import io.github.singlerr.boombox.cinematic.WorldClipStore;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * End-to-end client checks shared by the Fabric and NeoForge GameTest harnesses. Every check runs
 * against the real Minecraft client, the registered loader commands, and a live singleplayer world.
 */
public final class BoomboxGameTestSuite {
    private static final String ROUNDTRIP_PROJECT = "gt_roundtrip";
    private static final String ROUNDTRIP_COPY = "gt_roundtrip_copy";
    private static final String PLAYBACK_PROJECT = "gt_playback";
    private static final String EXPORT_PROJECT = "gt_export_ctrl";

    private BoomboxGameTestSuite() {
    }

    public static void runAll(GameTestDriver driver) throws Exception {
        if (NightShiftCapture.captureIfRequested(driver)) {
            return;
        }
        if (VivecraftChecks.runIfRequested(driver)) {
            return;
        }
        long startNanos = System.nanoTime();
        System.out.println("[Boombox GameTest] starting suite (celerantInstalled=" + driver.isCelerantInstalled() + ")");
        testCelerantBridge(driver);
        testCommands(driver);
        testRecordingAndProjectRoundTrip(driver);
        testPlaybackCameraHudAndExpressions(driver);
        testEditorScreen(driver);
        testRollOrientation(driver);
        testFrameExport(driver);
        testStudioFeatures(driver);
        testCelerantRuntimeIntegration(driver);
        double seconds = (System.nanoTime() - startNanos) / 1_000_000_000.0;
        System.out.printf(Locale.ROOT, "[Boombox GameTest] all scenarios passed in %.2fs%n", seconds);
        GalleryCapture.captureIfRequested(driver);
    }

    // ---- Celerant bridge ----

    private static void testCelerantBridge(GameTestDriver driver) throws Exception {
        boolean installed = driver.isCelerantInstalled();
        driver.runOnClient(client -> {
            if (!installed) {
                CelerantBridge.setPresent(false);
                require(!CelerantBridge.available(), "bridge must report unavailable without Celerant");
                require(CelerantBridge.readAvatar().isEmpty(), "readAvatar must be empty without Celerant");
                require(!CelerantBridge.applyExpression("happy", 1.0F), "applyExpression must no-op without Celerant");
                require(!CelerantBridge.clearExpression(), "clearExpression must no-op without Celerant");
                require(!CelerantBridge.setAvatarEnabled(true), "setAvatarEnabled must no-op without Celerant");
                require(CelerantBridge.expressionNames().isEmpty(), "expressionNames must be empty without Celerant");

                // Even if the mod-presence flag is wrong, missing classes must degrade gracefully.
                CelerantBridge.setPresent(true);
                require(!CelerantBridge.available(), "bridge must handle missing Celerant classes gracefully");
                require(CelerantBridge.readAvatar().isEmpty(), "readAvatar must survive missing classes");
                require(!CelerantBridge.applyExpression("happy", 0.5F), "applyExpression must survive missing classes");
                require(!CelerantBridge.clearExpression(), "clearExpression must survive missing classes");
                require(!CelerantBridge.setAvatarEnabled(true), "setAvatarEnabled must survive missing classes");
                require(CelerantBridge.expressionNames().isEmpty(), "expressionNames must survive missing classes");
                CelerantBridge.setPresent(false);
            } else {
                CelerantBridge.setPresent(true);
                if (!CelerantBridge.available()) {
                    System.out.println("[Boombox GameTest] Celerant installed but bridge API unavailable; "
                            + "skipping Celerant-dependent assertions");
                } else {
                    require(CelerantBridge.readAvatar() != null, "readAvatar must never return null");
                    require(CelerantBridge.expressionNames() != null, "expressionNames must never return null");
                    if (CelerantBridge.readAvatar().isEmpty()) {
                        require(!CelerantBridge.applyExpression("__boombox_gametest_missing__", 0.5F),
                                "unknown expression must not apply when no avatar is loaded");
                        require(!CelerantBridge.clearExpression(), "clearExpression must be safe without an avatar");
                    }
                }
            }
            String expected = CelerantBridge.available() ? "Celerant detected" : "Celerant not detected";
            String status = BoomboxClient.controller().status();
            require(status.contains(expected), "status must report '" + expected + "': " + status);
        });
        System.out.println("[Boombox GameTest] Celerant bridge graceful-absence checks passed");
    }

    // ---- commands ----

    private static void testCommands(GameTestDriver driver) throws Exception {
        driver.runOnClient(client -> {
            CommandDispatcher<RecordingSource> dispatcher = new CommandDispatcher<>();
            RecordingSource builder = new RecordingSource();
            BoomboxCommands.register(dispatcher, builder);

            var boombox = dispatcher.getRoot().getChild("boombox");
            require(boombox != null, "boombox root command must be registered");
            for (String child : List.of("project", "record", "key", "expr", "play", "export", "editor", "stop", "status")) {
                require(boombox.getChild(child) != null, "missing /boombox " + child + " command");
            }
            var project = boombox.getChild("project");
            for (String child : List.of("new", "save", "load", "list")) {
                require(project.getChild(child) != null, "missing /boombox project " + child + " command");
            }
            require(project.getChild("new").getChild("name") != null, "missing project new name argument");
            require(project.getChild("save").getChild("name") != null, "missing project save name argument");
            require(project.getChild("load").getChild("name") != null, "missing project load name argument");
            var record = boombox.getChild("record");
            require(record.getChild("start").getChild("name") != null, "missing record start name argument");
            require(record.getChild("stop") != null, "missing record stop command");
            require(boombox.getChild("key").getChild("easing").getChild("roll") != null,
                    "missing key easing/roll arguments");
            require(boombox.getChild("expr").getChild("clear") != null, "missing expr clear command");
            require(boombox.getChild("expr").getChild("name").getChild("weight") != null,
                    "missing expr name/weight arguments");
            require(boombox.getChild("export").getChild("fps") != null, "missing export fps argument");

            RecordingSource status = new RecordingSource();
            int statusResult = dispatcher.execute("boombox status", status);
            require(statusResult == 1, "status should return 1, got " + statusResult);
            require(status.errors.isEmpty(), "status should not error: " + status.errors);
            require(status.feedback.size() == 1 && status.feedback.get(0).startsWith("Project '"),
                    "unexpected status feedback: " + status.feedback);

            RecordingSource keyError = new RecordingSource();
            int keyResult = dispatcher.execute("boombox key", keyError);
            require(keyResult == 0, "key while idle should return 0, got " + keyResult);
            require(keyError.errors.stream().anyMatch(message -> message.contains("Not recording")),
                    "key while idle should explain it is not recording: " + keyError.errors);

            RecordingSource loadError = new RecordingSource();
            int loadResult = dispatcher.execute("boombox project load definitely_missing_project", loadError);
            require(loadResult == 0, "loading a missing project should return 0, got " + loadResult);
            require(loadError.errors.stream().anyMatch(message -> message.contains("not found")),
                    "loading a missing project should report not found: " + loadError.errors);

            RecordingSource created = new RecordingSource();
            int createResult = dispatcher.execute("boombox project new gt_cmd_tree", created);
            require(createResult == 1, "project new should return 1, got " + createResult);
            require(created.feedback.stream().anyMatch(message -> message.contains("New project 'gt_cmd_tree'")),
                    "project new feedback missing: " + created.feedback);
            require("gt_cmd_tree".equals(BoomboxClient.controller().project().name()),
                    "project new must replace the in-memory project");

            RecordingSource suggestionSource = new RecordingSource();
            var parse = dispatcher.parse("boombox key ", suggestionSource);
            Suggestions suggestions = dispatcher.getCompletionSuggestions(parse).get(2, TimeUnit.SECONDS);
            List<String> suggested = suggestions.getList().stream().map(Suggestion::getText)
                    .collect(Collectors.toList());
            require(suggested.contains("ease_in_out") && suggested.contains("linear"),
                    "key easing suggestions missing: " + suggested);
        });

        driver.runOnClient(client -> {
            require(driver.hasRegisteredClientCommand("boombox"),
                    "loader client command dispatcher must contain the boombox root");
            int loaderStatus = driver.runLoaderClientCommand("boombox status");
            require(loaderStatus == 1, "loader /boombox status returned " + loaderStatus);
            int loaderCreate = driver.runLoaderClientCommand("boombox project new gt_loader_cmd");
            require(loaderCreate == 1, "loader /boombox project new returned " + loaderCreate);
            require("gt_loader_cmd".equals(BoomboxClient.controller().project().name()),
                    "loader /boombox project new must update the controller project");
            require(driver.runLoaderClientCommand("boombox title add 0 1 0.25 0.67 0.08 0.12 plain TITLE A") == 1,
                    "loader must author the first title");
            require(driver.runLoaderClientCommand("boombox title add 0 1 0.75 0.31 0.12 0.03 italic Title B") == 1,
                    "loader must author the simultaneous title");
            var titles = BoomboxClient.controller().project().subtitles();
            require(titles.size() == 2 && titles.get(1).layout().x() == 0.75
                    && titles.get(1).layout().face().equals("italic"), "loader title layout mismatch");
            require(driver.runLoaderClientCommand("boombox subtitle remove 2") == 1 && titles.size() == 1,
                    "removing one cue must preserve its sibling");
            int loaderError = driver.runLoaderClientCommand("boombox key");
            require(loaderError == 0, "loader /boombox key while idle must return 0, got " + loaderError);
        });
        System.out.println("[Boombox GameTest] command tree and loader registration checks passed");
    }

    // ---- recording + project roundtrip ----

    private static void testRecordingAndProjectRoundTrip(GameTestDriver driver) throws Exception {
        Path gameDir = driver.gameDirectory();
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            if (controller.isRecording() || controller.isPlaying()) {
                controller.stopAnything(client);
            }
            controller.newProject("untitled");
            controller.startRecording(ROUNDTRIP_PROJECT);
            require(controller.isRecording(), "recording should start");
            require(ROUNDTRIP_PROJECT.equals(controller.project().name()), "recording must create a fresh project");
            expectThrows(IllegalArgumentException.class, () -> controller.startRecording("bad name"),
                    "invalid project names must be rejected");
        });
        driver.waitTicks(2);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            Camera camera = client.gameRenderer.mainCamera();
            Vec3 position = camera.position();
            float yaw = camera.yRot();
            float pitch = camera.xRot();
            float fov = Math.max(1.0F, Math.min(179.0F, camera.getFov()));

            String message = controller.addCameraKey(Easing.EASE_IN_OUT, 12.5F);
            require(message.startsWith("Camera key #1"), "unexpected camera key feedback: " + message);
            List<CameraKeyframe> cameraKeys = controller.project().cameraKeys();
            require(cameraKeys.size() == 1, "expected one recorded camera key");
            CameraKeyframe key = cameraKeys.get(0);
            require(key.easing() == Easing.EASE_IN_OUT && key.roll() == 12.5F,
                    "camera key did not keep easing/roll: " + key);
            require(near(key.x(), position.x) && near(key.y(), position.y) && near(key.z(), position.z),
                    "camera key position does not match live camera: " + key + " vs " + position);
            require(near(key.yaw(), yaw, 1e-3F) && near(key.pitch(), pitch, 1e-3F),
                    "camera key rotation does not match live camera: " + key);
            require(near(key.fov(), fov, 1e-3F), "camera key fov does not match live camera: " + key);

            String expressionMessage = controller.addExpressionKey("happy", 0.5F);
            require(expressionMessage.contains("Expression key #1"),
                    "unexpected expression key feedback: " + expressionMessage);
            List<ExpressionKeyframe> expressions = controller.project().expressionKeys();
            require(expressions.size() == 1, "expected one expression key");
            require("happy".equals(expressions.get(0).name()) && expressions.get(0).weight() == 0.5F
                    && !expressions.get(0).clears(), "expression key values mismatch");
            expectThrows(IllegalArgumentException.class, () -> controller.addExpressionKey("happy", 1.5F),
                    "expression weight above 1 must be rejected");
            expectThrows(IllegalArgumentException.class, () -> controller.addExpressionKey("", 0.5F),
                    "blank expression name must be rejected");
        });
        driver.waitTicks(1);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            String message = controller.addClearExpressionKey();
            require(message.contains("Expression clear key #2"), "unexpected clear expression feedback: " + message);
            List<ExpressionKeyframe> expressions = controller.project().expressionKeys();
            require(expressions.size() == 2 && expressions.get(1).clears(),
                    "clear expression key should clear the active expression");
        });
        driver.waitTicks(2);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            controller.addCameraKey(Easing.EASE_OUT, -7.0F);
            require(controller.project().cameraKeys().size() == 2, "expected two recorded camera keys");
            String stopped = controller.stopRecording();
            require(!controller.isRecording(), "recording should stop");
            require(stopped.contains("Saved '" + ROUNDTRIP_PROJECT + "'"), "unexpected stop feedback: " + stopped);
            Path path = ProjectStore.pathFor(gameDir, ROUNDTRIP_PROJECT);
            require(Files.isRegularFile(path), "stopRecording must write " + path);
            JsonObject json = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            require(json.getAsJsonArray("cameraKeys").size() == 2, "saved JSON missing camera keys");
            require(json.getAsJsonArray("expressionKeys").size() == 2, "saved JSON missing expression keys");

            controller.newProject("gt_other");
            require("gt_other".equals(controller.project().name()) && controller.project().cameraKeys().isEmpty(),
                    "newProject must reset the project");
            String loaded = controller.loadProject(ROUNDTRIP_PROJECT);
            require(loaded.contains("2 camera keys") && loaded.contains("2 expression keys"),
                    "unexpected load feedback: " + loaded);
            CinematicProject project = controller.project();
            require(ROUNDTRIP_PROJECT.equals(project.name()), "loaded project name mismatch");
            require(project.cameraKeys().size() == 2 && project.cameraKeys().get(0).easing() == Easing.EASE_IN_OUT
                    && project.cameraKeys().get(1).easing() == Easing.EASE_OUT, "loaded camera keys mismatch");
            require(project.cameraKeys().get(0).roll() == 12.5F && project.cameraKeys().get(1).roll() == -7.0F,
                    "loaded camera rolls mismatch");
            require(project.expressionKeys().size() == 2 && "happy".equals(project.expressionKeys().get(0).name())
                    && project.expressionKeys().get(1).clears(), "loaded expression keys mismatch");
            String listed = controller.listProjects();
            require(listed.contains(ROUNDTRIP_PROJECT), "project list should include " + ROUNDTRIP_PROJECT + ": " + listed);

            controller.saveProjectAs(ROUNDTRIP_COPY);
            Path copyPath = ProjectStore.pathFor(gameDir, ROUNDTRIP_COPY);
            require(Files.isRegularFile(copyPath), "saveProjectAs must write " + copyPath);
            controller.loadProject(ROUNDTRIP_COPY);
            require(ROUNDTRIP_COPY.equals(controller.project().name()), "copied project should load by its new name");
            expectThrows(IllegalStateException.class, () -> controller.loadProject("../escape"),
                    "invalid project name must be rejected on load");
            expectThrows(IllegalArgumentException.class, () -> controller.newProject("bad name"),
                    "invalid project name must be rejected");
        });
        Files.deleteIfExists(ProjectStore.pathFor(gameDir, ROUNDTRIP_PROJECT));
        Files.deleteIfExists(ProjectStore.pathFor(gameDir, ROUNDTRIP_COPY));
        System.out.println("[Boombox GameTest] recording + project save/load roundtrip passed");
    }

    // ---- playback camera override + HUD/camera-type restore + expressions ----

    private static void testPlaybackCameraHudAndExpressions(GameTestDriver driver) throws Exception {
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            if (controller.isRecording() || controller.isPlaying()) {
                controller.stopAnything(client);
            }
            controller.newProject(PLAYBACK_PROJECT);
            CinematicProject project = controller.project();
            Vec3 base = client.player.position();
            project.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.0, base.z,
                    0.0F, 0.0F, 0.0F, 60.0F, Easing.LINEAR));
            project.addCameraKey(new CameraKeyframe(5.0, base.x + 4.0, base.y + 1.0, base.z,
                    90.0F, 10.0F, 5.0F, 80.0F, Easing.LINEAR));
            project.addExpressionKey(new ExpressionKeyframe(0.0, "happy", 0.5F));
            project.addExpressionKey(new ExpressionKeyframe(1.0, "", 0.0F));

            client.options.setCameraType(CameraType.FIRST_PERSON);
            if (client.gui.hud.isHidden()) {
                client.gui.hud.toggle();
            }
            require(!client.gui.hud.isHidden(), "test setup expected visible HUD");
            String started = controller.startPlayback();
            require(controller.isPlaying(), "playback should start: " + started);
            require(client.options.getCameraType() == CameraType.THIRD_PERSON_BACK,
                    "playback must switch first-person to third-person back, got " + client.options.getCameraType());
            require(client.gui.hud.isHidden(), "playback must hide the HUD");
        });

        driver.waitForClient("camera position override applied", client -> {
            CinematicController controller = BoomboxClient.controller();
            CameraSample sample = controller.cameraSample();
            if (sample == null) {
                return false;
            }
            Camera camera = client.gameRenderer.mainCamera();
            Vec3 position = camera.position();
            return Math.abs(position.x - sample.x()) < 0.5
                    && Math.abs(position.y - sample.y()) < 0.5
                    && Math.abs(position.z - sample.z()) < 0.5
                    && Math.abs(CinematicProject.wrapDegrees(camera.yRot() - sample.yaw())) < 3.0;
        }, 8000);

        driver.waitForClient("camera FOV override applied", client -> {
            CameraSample sample = BoomboxClient.controller().cameraSample();
            return sample != null && Math.abs(client.gameRenderer.mainCamera().getFov() - sample.fov()) < 2.0;
        }, 5000);

        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            CameraSample sample = controller.cameraSampleAndSync();
            require(sample != null, "cameraSampleAndSync must return a sample while playing");
            String status = controller.status();
            require(status.contains("PLAYING"), "status must report PLAYING: " + status);
            String expectedBridge = CelerantBridge.available() ? "Celerant detected" : "Celerant not detected";
            require(status.contains(expectedBridge), "playback status missing Celerant state: " + status);
            String stopped = controller.stopAnything(client);
            require("Playback stopped".equals(stopped), "unexpected stop feedback: " + stopped);
            require(!controller.isPlaying(), "playback should stop");
            require(controller.cameraSample() == null, "camera sample must be null after stopping playback");
            require(client.options.getCameraType() == CameraType.FIRST_PERSON,
                    "playback must restore FIRST_PERSON camera type, got " + client.options.getCameraType());
            require(!client.gui.hud.isHidden(), "playback must restore a HUD it hid");
        });

        // If the HUD was already hidden and perspective was non-first-person, stopping must not change them.
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            controller.newProject("gt_playback_user_state");
            Vec3 base = client.player.position();
            controller.project().addCameraKey(new CameraKeyframe(0.0,
                    base.x, base.y + 1.0, base.z, 0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            controller.project().addCameraKey(new CameraKeyframe(5.0,
                    base.x + 2.0, base.y + 1.0, base.z, 30.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (!client.gui.hud.isHidden()) {
                client.gui.hud.toggle();
            }
            controller.startPlayback();
            require(controller.isPlaying(), "second playback should start");
            require(client.options.getCameraType() == CameraType.THIRD_PERSON_FRONT,
                    "already-third-person playback must keep its perspective");
            require(client.gui.hud.isHidden(), "already-hidden HUD must stay hidden");
            String stopped = controller.stopAnything(client);
            require("Playback stopped".equals(stopped), "unexpected second stop feedback: " + stopped);
            require(client.options.getCameraType() == CameraType.THIRD_PERSON_FRONT,
                    "stop must not overwrite a user-selected perspective");
            require(client.gui.hud.isHidden(), "stop must not reveal a user-hidden HUD");
            client.options.setCameraType(CameraType.FIRST_PERSON);
            if (client.gui.hud.isHidden()) {
                client.gui.hud.toggle();
            }
        });
        System.out.println("[Boombox GameTest] playback camera override, expression guard and HUD/camera restore passed");
    }

    // ---- timeline editor screen ----

    private static final String EDITOR_PROJECT = "gt_editor";

    private static void testEditorScreen(GameTestDriver driver) throws Exception {
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            if (controller.isRecording() || controller.isPlaying()) {
                controller.stopAnything(client);
            }
            controller.newProject(EDITOR_PROJECT);
            CinematicProject project = controller.project();
            Vec3 base = client.player.position();
            project.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.0, base.z,
                    0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            project.addCameraKey(new CameraKeyframe(2.0, base.x + 2.0, base.y + 1.0, base.z,
                    90.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            project.addExpressionKey(new ExpressionKeyframe(0.0, "happy", 0.5F));
            client.options.setCameraType(CameraType.FIRST_PERSON);
            String message = BoomboxClient.openEditor();
            require(message.contains("Opened editor"), "unexpected openEditor message: " + message);
            require(client.gui.screen() instanceof BoomboxEditorScreen,
                    "openEditor must display BoomboxEditorScreen, got " + client.gui.screen());
        });
        driver.waitTicks(2);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            require(client.gui.screen() instanceof BoomboxEditorScreen, "editor screen must stay open");
            BoomboxEditorScreen editor = (BoomboxEditorScreen) client.gui.screen();
            require(controller.isEditorPreviewActive(), "editor must activate controller preview");
            require(!client.options.getCameraType().isFirstPerson(), "the preview must not draw the first-person body");
            require(!controller.isEditorPlaying(), "editor preview must start paused");
            require(near(editor.playheadTime(), 0.0), "editor playhead must start at 0");

            editor.seek(1.0);
            require(near(editor.playheadTime(), 1.0), "seek must move the playhead");
            CameraSample sample = controller.cameraSample();
            CameraSample expected = controller.project().sampleCamera(1.0).orElseThrow();
            require(sample != null, "editor scrub must expose a camera sample");
            require(near(sample.x(), expected.x()) && near(sample.y(), expected.y())
                    && near(sample.z(), expected.z()) && near(sample.yaw(), expected.yaw(), 1e-3F),
                    "editor scrub camera sample must match timeline sample");

            int cameraBefore = controller.project().cameraKeys().size();
            require(editor.addCameraKeyAtPlayhead(), "adding a camera key at the playhead must succeed");
            require(controller.project().cameraKeys().size() == cameraBefore + 1,
                    "camera key count should increase");
            BoomboxEditorScreen.Selection selection = editor.selection();
            require(selection != null && selection.track() == BoomboxEditorScreen.Track.CAMERA,
                    "new camera key must be selected: " + selection);
            CameraKeyframe added = controller.project().cameraKeys().get(selection.index());
            require(near(added.time(), 1.0), "new camera key must sit at the playhead time");
            require(Math.abs(added.y() - client.player.getEyePosition().y) <= 1.5,
                    "new camera key should capture the live player view");

            require(editor.retimeSelected(0.5), "retiming the selected key must succeed");
            selection = editor.selection();
            require(selection != null && selection.index() == 1,
                    "retimed camera key should re-sort between 0s and 2s: " + selection);
            require(controller.project().cameraKeys().size() == 3, "camera key count should stay 3");
            require(near(controller.project().cameraKeys().get(1).time(), 0.5),
                    "retimed key should be at 0.5s");

            require(editor.deleteSelected(), "deleting the selected key must succeed");
            require(controller.project().cameraKeys().size() == 2, "camera key count should drop back to 2");
            require(editor.selection() == null, "selection must clear after delete");

            editor.seek(1.5);
            require(editor.addExpressionKeyAtPlayhead(), "adding an expression key must succeed");
            selection = editor.selection();
            require(selection != null && selection.track() == BoomboxEditorScreen.Track.EXPRESSION,
                    "new expression key must be selected: " + selection);
            require(controller.project().expressionKeys().size() == 2,
                    "expression key count should increase");
            require(editor.retimeSelected(0.25), "retiming expression key must succeed");
            selection = editor.selection();
            require(selection != null && selection.index() == 1,
                    "retimed expression key should sort after the 0s key: " + selection);
            require(near(controller.project().expressionKeys().get(1).time(), 0.25),
                    "retimed expression key should be at 0.25s");

            editor.seek(0.0);
            editor.togglePlayback();
            require(controller.isEditorPlaying(), "togglePlayback must start editor playback");
        });
        driver.waitTicks(3);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            BoomboxEditorScreen editor = (BoomboxEditorScreen) client.gui.screen();
            require(editor != null, "editor should still be open");
            require(controller.isEditorPlaying(), "editor playback should still be running");
            require(editor.playheadTime() > 0.0, "editor playhead must advance during playback: "
                    + editor.playheadTime());
            editor.togglePlayback();
            require(!controller.isEditorPlaying(), "togglePlayback must pause editor playback");

            editor.seek(1.0);
            editor.onClose();
            require(client.gui.screen() == null, "closing editor must leave no screen open");
            require(!controller.isEditorPreviewActive(), "closing editor must end editor preview");
            require(client.options.getCameraType() == CameraType.FIRST_PERSON, "closing editor must restore the perspective");
            require(controller.cameraSample() == null, "closed editor must not expose a camera sample");
            require(!controller.isEditorPlaying(), "closed editor must not keep playing");
        });

        int viaCommand = driver.runLoaderClientCommand("boombox editor");
        require(viaCommand == 1, "/boombox editor should return 1, got " + viaCommand);
        driver.waitForClient("editor opened by /boombox editor", client ->
                client.gui.screen() instanceof BoomboxEditorScreen, 5000);
        driver.waitTicks(1);
        driver.runOnClient(client -> {
            require(client.gui.screen() instanceof BoomboxEditorScreen,
                    "/boombox editor must open the editor screen");
            client.gui.screen().onClose();
            require(client.gui.screen() == null, "closing command-opened editor must restore the game");
            require(!BoomboxClient.controller().isEditorPreviewActive(),
                    "closing command-opened editor must end preview");
        });
        System.out.println("[Boombox GameTest] timeline editor screen, retime/delete/add keys and preview passed");
    }

    // ---- roll orientation regression ----

    private static void testRollOrientation(GameTestDriver driver) throws Exception {
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            if (controller.isRecording() || controller.isPlaying()) {
                controller.stopAnything(client);
            }
            controller.newProject("gt_roll");
            Vec3 base = client.player.position();
            controller.project().addCameraKey(new CameraKeyframe(0.0,
                    base.x, base.y + 1.0, base.z, 90.0F, 10.0F, 35.0F, 70.0F, Easing.LINEAR));
            BoomboxClient.openEditor();
        });
        driver.waitTicks(2);
        driver.runOnClient(client -> {
            BoomboxEditorScreen editor = (BoomboxEditorScreen) client.gui.screen();
            require(editor != null, "editor must be open for roll check");
            editor.seek(0.0);
        });
        driver.waitTicks(2);
        driver.runOnClient(client -> {
            Camera camera = client.gameRenderer.mainCamera();
            double yaw = Math.toRadians(90.0);
            double pitch = Math.toRadians(10.0);
            Vector3f expected = new Vector3f(
                    (float) (-Math.sin(yaw) * Math.cos(pitch)),
                    (float) (-Math.sin(pitch)),
                    (float) (Math.cos(yaw) * Math.cos(pitch)));
            Vector3f actual = new Vector3f(0.0F, 0.0F, -1.0F).rotate(camera.rotation());
            require(actual.distance(expected) < 0.02F,
                    "nonzero roll must compose with yaw/pitch instead of overriding orientation; expected "
                            + expected + " got " + actual);
            client.gui.setScreen(null);
            require(!BoomboxClient.controller().isEditorPreviewActive(),
                    "closing roll editor must end preview");
        });
        System.out.println("[Boombox GameTest] roll orientation with yaw/pitch passed");
    }

    // ---- frame export ----

    private static void testFrameExport(GameTestDriver driver) throws Exception {
        FrameExporter[] directExporter = new FrameExporter[1];
        Path[] directFrames = new Path[1];
        driver.runOnClient(client -> {
            CinematicProject project = new CinematicProject("gt_export_direct");
            project.addCameraKey(new CameraKeyframe(0.0, 0.0, 64.0, 0.0, 0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            project.addCameraKey(new CameraKeyframe(0.5, 5.0, 64.0, 0.0, 45.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            FrameExporter exporter = FrameExporter.create(client.gameDirectory.toPath(), project, 10.0);
            require(exporter.totalFrames() == 5, "expected 5 frames for 0.5s at 10 fps, got " + exporter.totalFrames());
            Path exportsRoot = client.gameDirectory.toPath().resolve("boombox").resolve("exports");
            require(exporter.framesDir().startsWith(exportsRoot),
                    "frames dir must live under boombox/exports: " + exporter.framesDir());
            require(Files.isDirectory(exporter.framesDir()), "frame exporter must create its frames directory");
            directExporter[0] = exporter;
            directFrames[0] = exporter.framesDir();
            exporter.capture(client, 0);
        });
        driver.waitForClient("direct FrameExporter PNG capture", client -> {
            try {
                Path file = directFrames[0].resolve(FrameExporter.frameFileName(0));
                return Files.isRegularFile(file) && Files.size(file) > 0L;
            } catch (IOException exception) {
                return false;
            }
        }, 10000);
        driver.runOnClient(client -> {
            directExporter[0].cancel();
            Path file = directFrames[0].resolve(FrameExporter.frameFileName(0));
            byte[] header = new byte[8];
            try (var input = Files.newInputStream(file)) {
                require(input.read(header) == header.length, "captured frame is too short");
            }
            require(header[0] == (byte) 0x89 && header[1] == 'P' && header[2] == 'N' && header[3] == 'G',
                    "captured frame must be a PNG");
        });

        String[] exportRoot = new String[1];
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            if (controller.isPlaying() || controller.isRecording()) {
                controller.stopAnything(client);
            }
            controller.newProject(EXPORT_PROJECT);
            CinematicProject project = controller.project();
            project.setFps(10.0);
            project.renderSettings().setFreezeWorld(true);
            Vec3 base = client.player.position();
            project.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.0, base.z,
                    0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            project.addCameraKey(new CameraKeyframe(0.2, base.x + 1.0, base.y + 1.0, base.z,
                    30.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            client.options.setCameraType(CameraType.FIRST_PERSON);
            if (client.gui.hud.isHidden()) {
                client.gui.hud.toggle();
            }
            controller.addTitle(0, 0.2, 0.25, 0.3, 0.10, 0.1, "italic", "Frame A");
            controller.addTitle(0, 0.2, 0.75, 0.7, 0.15, 0.05, "plain", "FRAME B");
            String started = controller.startExport(10.0);
            require(started.contains("Exporting '" + EXPORT_PROJECT + "'") && started.contains("2 frames"),
                    "unexpected export feedback: " + started);
            int marker = started.indexOf(" -> ");
            require(marker > 0, "export feedback must include the output directory: " + started);
            Path root = Path.of(started.substring(marker + 4));
            require(Files.isDirectory(root.resolve("frames")), "export must create frames directory");
            exportRoot[0] = root.toString();
            require(controller.isExporting() && controller.isPlaying(), "controller must report exporting state");
            require(client.options.getCameraType() == CameraType.THIRD_PERSON_BACK,
                    "export must switch first-person to third-person back");
            require(client.gui.hud.isHidden(), "export must hide the HUD");
        });
        driver.waitForClient("controller export frames captured", client -> {
            if (BoomboxClient.controller().isExporting()) {
                return false;
            }
            Path frames = Path.of(exportRoot[0]).resolve("frames");
            try {
                Path first = frames.resolve(FrameExporter.frameFileName(0));
                Path second = frames.resolve(FrameExporter.frameFileName(1));
                return Files.isRegularFile(first) && Files.size(first) > 0L
                        && Files.isRegularFile(second) && Files.size(second) > 0L;
            } catch (IOException exception) {
                return false;
            }
        }, 20000);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            require(!controller.isPlaying() && !controller.isExporting(), "export must finish");
            require(client.options.getCameraType() == CameraType.FIRST_PERSON,
                    "export must restore FIRST_PERSON camera type, got " + client.options.getCameraType());
            require(!client.gui.hud.isHidden(), "export must restore the HUD");
        });
        System.out.println("[Boombox GameTest] FrameExporter frame count/capture path and export lifecycle passed");
    }

    // ---- studio features: multi-camera, shots, rigs, subtitles, markers, audio, lip-sync, render, editor undo ----

    private static final String STUDIO_PROJECT = "gt_studio";
    private static final String STUDIO_EDITOR_PROJECT = "gt_editor_studio";
    private static final String QUEUE_HOME_PROJECT = "gt_queue_home";
    private static final String QUEUE_PROJECT_A = "gt_queue_a";
    private static final String QUEUE_PROJECT_B = "gt_queue_b";

    private static void testStudioFeatures(GameTestDriver driver) throws Exception {
        Path gameDir = driver.gameDirectory();
        Path wavFile = ProjectStore.audioDir(gameDir).resolve("gt_tone.wav");
        driver.runOnClient(client -> {
            CommandDispatcher<RecordingSource> dispatcher = new CommandDispatcher<>();
            RecordingSource builder = new RecordingSource();
            BoomboxCommands.register(dispatcher, builder);
            var boombox = dispatcher.getRoot().getChild("boombox");
            for (String child : List.of("camera", "shot", "subtitle", "marker", "audio", "lipsync", "render",
                    "pose", "take", "ragdoll", "ik", "import", "sequence", "world", "focus", "time", "queue")) {
                require(boombox.getChild(child) != null, "missing /boombox " + child + " command");
            }
            require(boombox.getChild("world").getChild("record").getChild("start").getChild("name") != null
                    && boombox.getChild("world").getChild("record").getChild("stop") != null,
                    "missing world record commands");
            require(boombox.getChild("world").getChild("use").getChild("name") != null,
                    "missing world use argument");
            require(boombox.getChild("ragdoll").getChild("add").getChild("time").getChild("duration") != null,
                    "missing ragdoll add arguments");
            require(boombox.getChild("ik").getChild("set").getChild("limb").getChild("side") != null,
                    "missing ik set arguments");
            require(boombox.getChild("import").getChild("vmd").getChild("file") != null,
                    "missing import vmd argument");
            require(boombox.getChild("sequence").getChild("add").getChild("project").getChild("start") != null,
                    "missing sequence add arguments");
            require(boombox.getChild("render").getChild("rays").getChild("strength") != null,
                    "missing render rays argument");
            require(boombox.getChild("camera").getChild("target").getChild("follow").getChild("target") != null,
                    "missing camera target follow argument");
            require(boombox.getChild("camera").getChild("damping").getChild("modifier").getChild("seconds") != null,
                    "missing camera damping argument");
            require(boombox.getChild("time").getChild("scale").getChild("value") != null,
                    "missing time scale argument");
            require(boombox.getChild("queue").getChild("add").getChild("project") != null,
                    "missing queue add argument");
            require(boombox.getChild("queue").getChild("start").getChild("fps") != null,
                    "missing queue start fps argument");
            require(boombox.getChild("pose").getChild("add").getChild("time").getChild("preset") != null,
                    "missing pose add arguments");
            require(boombox.getChild("pose").getChild("lookat").getChild("weight") != null,
                    "missing pose lookat argument");
            require(boombox.getChild("focus").getChild("add").getChild("time").getChild("distance") != null,
                    "missing focus add arguments");
            require(boombox.getChild("render").getChild("aa").getChild("state") != null,
                    "missing render aa argument");
            require(boombox.getChild("render").getChild("ao").getChild("strength") != null,
                    "missing render ao argument");
            require(boombox.getChild("camera").getChild("follow").getChild("x").getChild("y").getChild("z") != null,
                    "missing camera follow x/y/z arguments");
            require(boombox.getChild("camera").getChild("shake").getChild("mode") != null,
                    "missing camera shake mode argument");
            require(boombox.getChild("shot").getChild("add").getChild("camera")
                    .getChild("start").getChild("end") != null, "missing shot add arguments");
            require(boombox.getChild("render").getChild("supersample").getChild("factor") != null,
                    "missing render supersample argument");
            require(boombox.getChild("expr").getChild("timed").getChild("name") != null,
                    "missing expr timed arguments");

            exec(dispatcher, "boombox project new " + STUDIO_PROJECT);
            exec(dispatcher, "boombox camera add cam_b");
            require("cam_b".equals(BoomboxClient.controller().recordingCamera()),
                    "camera add should select the new camera");
            exec(dispatcher, "boombox camera use main");
            exec(dispatcher, "boombox camera list");

            RecordingSource duplicate = new RecordingSource();
            int duplicateResult = dispatcher.execute("boombox camera add main", duplicate);
            require(duplicateResult == 0 && duplicate.errors.stream().anyMatch(m -> m.contains("already exists")),
                    "duplicate camera add must fail: " + duplicate.errors);

            exec(dispatcher, "boombox camera follow 0 1 -4 0.5");
            require(BoomboxClient.controller().project().mainCamera().modifiers().follow(),
                    "camera follow must enable the follow modifier");
            exec(dispatcher, "boombox camera lookat 0 1.6 0 1");
            require(BoomboxClient.controller().project().mainCamera().modifiers().lookAt(),
                    "camera lookat must enable the look-at modifier");
            exec(dispatcher, "boombox camera shake handheld 0.1 2 1.5 3");
            require(BoomboxClient.controller().project().mainCamera().modifiers().shake().enabled(),
                    "camera shake must enable shake settings");
            exec(dispatcher, "boombox camera lookatworld 10 70 10 0.75");
            require(BoomboxClient.controller().project().mainCamera().modifiers().lookAt()
                    && !BoomboxClient.controller().project().mainCamera().modifiers().lookAtAnchored(),
                    "camera lookatworld must enable an absolute waypoint target");
            exec(dispatcher, "boombox camera target follow nearest");
            require("nearest".equals(BoomboxClient.controller().project().mainCamera().modifiers().followTarget()),
                    "camera target follow must set the follow target");
            exec(dispatcher, "boombox camera target lookat entity:00000000-0000-0000-0000-000000000000");
            require(BoomboxClient.controller().project().mainCamera().modifiers().lookAtTarget()
                    .startsWith("entity:"), "camera target lookat must set the look-at target");
            exec(dispatcher, "boombox camera damping both 0.35");
            require(BoomboxClient.controller().project().mainCamera().modifiers().followDamping() == 0.35
                    && BoomboxClient.controller().project().mainCamera().modifiers().lookAtDamping() == 0.35,
                    "camera damping must set follow and look-at damping");
            exec(dispatcher, "boombox camera clear");
            require(BoomboxClient.controller().project().mainCamera().modifiers().isDefault(),
                    "camera clear must reset rig modifiers");
            require("player".equals(BoomboxClient.controller().project().mainCamera().modifiers().followTarget())
                    && BoomboxClient.controller().project().mainCamera().modifiers().followDamping() == 0.0,
                    "camera clear must reset targets and damping");

            exec(dispatcher, "boombox shot add cam_b 2 4 0.5");
            require(BoomboxClient.controller().project().shots().size() == 1, "shot add must append a shot");
            RecordingSource shotList = exec(dispatcher, "boombox shot list");
            require(shotList.feedback.get(0).contains("cam_b") && shotList.feedback.get(0).contains("0.50"),
                    "shot list missing camera/blend: " + shotList.feedback);
            exec(dispatcher, "boombox shot clear");
            require(BoomboxClient.controller().project().shots().isEmpty(), "shot clear must drop shots");

            exec(dispatcher, "boombox subtitle add 0.2 1.5 Hello studio");
            require(BoomboxClient.controller().project().subtitles().size() == 1
                    && "Hello studio".equals(BoomboxClient.controller().project().subtitles().get(0).text()),
                    "subtitle add must keep the greedy text");
            exec(dispatcher, "boombox subtitle list");
            exec(dispatcher, "boombox subtitle clear");
            require(BoomboxClient.controller().project().subtitles().isEmpty(), "subtitle clear must drop cues");

            exec(dispatcher, "boombox marker add 0.1 beat Go now");
            require(BoomboxClient.controller().project().markers().size() == 1
                    && "Go now".equals(BoomboxClient.controller().project().markers().get(0).message()),
                    "marker add must keep label and message");
            exec(dispatcher, "boombox marker list");
            exec(dispatcher, "boombox marker clear");
            require(BoomboxClient.controller().project().markers().isEmpty(), "marker clear must drop markers");

            exec(dispatcher, "boombox render aspect 9:16");
            exec(dispatcher, "boombox render size 1080 1920");
            exec(dispatcher, "boombox render fit crop");
            exec(dispatcher, "boombox render supersample 2");
            exec(dispatcher, "boombox render grade 0.1 1.1 1.2 0.95 0.3 8");
            exec(dispatcher, "boombox render fade 0.1 0.2");
            exec(dispatcher, "boombox render subtitles off");
            exec(dispatcher, "boombox render crf 20");
            exec(dispatcher, "boombox render preset fast");
            exec(dispatcher, "boombox render range 0 0");
            exec(dispatcher, "boombox render aa off");
            exec(dispatcher, "boombox render ao 0.5");
            exec(dispatcher, "boombox render rays 0.6");
            exec(dispatcher, "boombox render freeze on");
            exec(dispatcher, "boombox time scale 0.5");
            RecordingSource timeShow = exec(dispatcher, "boombox time show");
            require(timeShow.feedback.get(0).contains("0.50x"), "time show missing scale: " + timeShow.feedback);
            require(BoomboxClient.controller().project().timeScale() == 0.5,
                    "time scale command did not apply");
            RecordingSource renderShow = exec(dispatcher, "boombox render show");
            require(renderShow.feedback.get(0).contains("aspect 9:16")
                    && renderShow.feedback.get(0).contains("supersample x2")
                    && renderShow.feedback.get(0).contains("subtitles off")
                    && renderShow.feedback.get(0).contains("aa off")
                    && renderShow.feedback.get(0).contains("ao 0.50")
                    && renderShow.feedback.get(0).contains("rays 0.60")
                    && renderShow.feedback.get(0).contains("freeze on")
                    && renderShow.feedback.get(0).contains("time 0.50x"),
                    "render show missing settings: " + renderShow.feedback);
            require(BoomboxClient.controller().project().renderSettings().aspect()
                    == RenderSettings.OutputAspect.VERTICAL_9_16, "render aspect command did not apply");
            require(!BoomboxClient.controller().project().renderSettings().antiAliasing()
                    && BoomboxClient.controller().project().renderSettings().ambientOcclusion() == 0.5F
                    && BoomboxClient.controller().project().renderSettings().rayTracing() == 0.6F
                    && BoomboxClient.controller().project().renderSettings().freezeWorld(),
                    "render aa/ao/rays/freeze commands did not apply");
            exec(dispatcher, "boombox time scale 1.0");

            exec(dispatcher, "boombox pose add 0.0 wave 1 2.0 0.1 0.1");
            require(BoomboxClient.controller().project().poseKeys().size() == 1
                    && "wave".equals(BoomboxClient.controller().project().poseKeys().get(0).preset()),
                    "pose add must append a pose key");
            RecordingSource poseList = exec(dispatcher, "boombox pose list");
            require(poseList.feedback.get(0).contains("wave"), "pose list missing preset: " + poseList.feedback);
            exec(dispatcher, "boombox pose lookat 0.75");
            require(BoomboxClient.controller().project().cameraGaze() == 0.75F,
                    "pose lookat command must set camera gaze aim IK weight");
            exec(dispatcher, "boombox pose lookat 0");
            exec(dispatcher, "boombox pose clear");
            require(BoomboxClient.controller().project().poseKeys().isEmpty(), "pose clear must drop pose keys");
            exec(dispatcher, "boombox ragdoll add 0.5 1.5 1.0 7");
            require(BoomboxClient.controller().project().ragdollKeys().size() == 1,
                    "ragdoll add must append a ragdoll key");
            exec(dispatcher, "boombox ragdoll list");
            exec(dispatcher, "boombox ragdoll clear");
            require(BoomboxClient.controller().project().ragdollKeys().isEmpty(),
                    "ragdoll clear must drop ragdoll keys");
            exec(dispatcher, "boombox ik set hand right 1.0 70.0 2.0");
            require(BoomboxClient.controller().project().ikTargets().size() == 1
                    && BoomboxClient.controller().project().ikTarget("rightHand") != null,
                    "ik set must add a two-bone IK target");
            exec(dispatcher, "boombox ik list");
            exec(dispatcher, "boombox ik clear");
            require(BoomboxClient.controller().project().ikTargets().isEmpty(),
                    "ik clear must drop IK targets");
            // Nested subsequence from another saved project (queue fixtures are saved before queue start).
            Path sequenceFixture = ProjectStore.pathFor(gameDir, "gt_seq_child");
            CinematicProject seqChild = new CinematicProject("gt_seq_child");
            seqChild.addCameraKey(new CameraKeyframe(0.0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
            seqChild.addCameraKey(new CameraKeyframe(1.0, 20, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
            ProjectStore.save(gameDir, seqChild);
            exec(dispatcher, "boombox sequence add gt_seq_child 2.0 2.0 on");
            require(BoomboxClient.controller().project().subsequences().size() == 1,
                    "sequence add must append a nested subsequence");
            var seqCamera = BoomboxClient.controller().project().sampleCamera(2.25).orElseThrow();
            require(Math.abs(seqCamera.x() - 10.0) < 1e-3,
                    "nested sequence camera must be remapped by start/speed, got x=" + seqCamera.x());
            exec(dispatcher, "boombox sequence list");
            exec(dispatcher, "boombox sequence clear");
            require(BoomboxClient.controller().project().subsequences().isEmpty(),
                    "sequence clear must drop nested subsequences");
            Files.deleteIfExists(sequenceFixture);

            // World state clip recording/replay: block change capture, attach, apply, restore and restore-on-stop.
            BlockPos worldPos = client.player.blockPosition().above(6);
            BlockState worldBefore = client.level.getBlockState(worldPos);
            exec(dispatcher, "boombox world record start gt_world_clip");
            require(WorldReplay.isRecording(), "world record start must mark recording active");
            boolean blockChanged = client.level.setBlock(worldPos, Blocks.GOLD_BLOCK.defaultBlockState(), 2, 0);
            require(blockChanged, "world record test block update should apply on the client level");
            RecordingSource worldStop = exec(dispatcher, "boombox world record stop");
            require(worldStop.feedback.get(0).contains("1 block changes"),
                    "world record must capture the block change: " + worldStop.feedback);
            require("gt_world_clip".equals(BoomboxClient.controller().project().worldClip()),
                    "world record stop must attach the clip to the project");
            require(Files.isRegularFile(WorldClipStore.pathFor(gameDir, "gt_world_clip")),
                    "world record stop must save the world clip file");
            RecordingSource worldList = exec(dispatcher, "boombox world list");
            require(worldList.feedback.get(0).contains("gt_world_clip"),
                    "world list missing recorded clip: " + worldList.feedback);
            RecordingSource worldStatus = exec(dispatcher, "boombox world status");
            require(worldStatus.feedback.get(0).contains("gt_world_clip"),
                    "world status missing attached clip: " + worldStatus.feedback);

            client.level.setBlock(worldPos, worldBefore, 2, 0);
            CinematicProject replayProject = new CinematicProject("gt_world_replay");
            replayProject.setWorldClip("gt_world_clip");
            WorldReplay.syncProject(client, replayProject, 0.0);
            require(WorldReplay.isPlaying()
                            && client.level.getBlockState(worldPos).is(Blocks.GOLD_BLOCK),
                    "world replay must reproduce the recorded block change");
            WorldReplay.endPlayback(client);
            require(!WorldReplay.isPlaying()
                            && client.level.getBlockState(worldPos).equals(worldBefore),
                    "ending world replay must restore the original block state");
            exec(dispatcher, "boombox world use gt_world_clip");
            require("gt_world_clip".equals(BoomboxClient.controller().project().worldClip()),
                    "world use must attach an existing clip");
            exec(dispatcher, "boombox world clear");
            require(BoomboxClient.controller().project().worldClip() == null,
                    "world clear must detach the clip");
            Files.deleteIfExists(WorldClipStore.pathFor(gameDir, "gt_world_clip"));
            RecordingSource badPose = new RecordingSource();
            int badPoseResult = dispatcher.execute("boombox pose add 0.0 missing_preset 1 1.0", badPose);
            require(badPoseResult == 0 && badPose.errors.stream().anyMatch(m -> m.contains("Unknown pose preset")),
                    "unknown pose preset must fail: " + badPose.errors);

            exec(dispatcher, "boombox focus add 0.0 4.0 2.0 2.0 linear");
            exec(dispatcher, "boombox focus add 1.0 10.0 4.0 0.5");
            require(BoomboxClient.controller().project().focusKeys().size() == 2,
                    "focus add must append focus keys");
            exec(dispatcher, "boombox focus list");
            exec(dispatcher, "boombox focus clear");
            require(BoomboxClient.controller().project().focusKeys().isEmpty(), "focus clear must drop focus keys");

            // WAV audio bed + generated lip-sync keys.
            writeTestTone(wavFile);
            String audioMessage = BoomboxClient.controller().setAudio("gt_tone.wav", 0.0, 0.5F);
            require(audioMessage.contains("gt_tone.wav") && BoomboxClient.controller().project().audioTrack() != null,
                    "audio set failed: " + audioMessage);
            int before = BoomboxClient.controller().project().expressionKeys().size();
            String lipSync = BoomboxClient.controller().generateLipSync("gt_tone.wav", 0.5F);
            require(lipSync.contains("lip-sync keys") && BoomboxClient.controller().project().expressionKeys().size() > before,
                    "lip-sync did not add keys: " + lipSync);
            exec(dispatcher, "boombox lipsync gt_tone.wav 0.5");
            exec(dispatcher, "boombox audio clear");
            require(BoomboxClient.controller().project().audioTrack() == null, "audio clear must drop the audio bed");

            // Preview overlay path: subtitles, aspect letterbox, fade and marker firing during playback.
            CinematicController controller = BoomboxClient.controller();
            controller.newProject(STUDIO_PROJECT);
            CinematicProject preview = controller.project();
            Vec3 base = client.player.position();
            preview.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.0, base.z,
                    0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            preview.addCameraKey(new CameraKeyframe(0.4, base.x + 0.5, base.y + 1.0, base.z,
                    15.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            preview.addSubtitle(new SubtitleCue(0.0, 5.0, "Overlay test"));
            controller.addTitle(0, 5, 0.4, 0.6, 0.07, 0.1, "plain", "TITLE A");
            controller.addTitle(0, 5, 0.7, 0.35, 0.12, 0.02, "italic", "Title B");
            preview.addMarker(new Marker(0.0, "start", "Go"));
            preview.addPoseKey(io.github.singlerr.boombox.cinematic.PoseKeyframe.ofPreset(0.0, "wave", 1.0F, 3.0, 0.05, 0.05));
            preview.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(0.0, 4.0, 2.0, 2.0F));
            preview.addFocusKey(new io.github.singlerr.boombox.cinematic.FocusKeyframe(0.4, 8.0, 3.0, 1.0F));
            preview.renderSettings().setAspect(RenderSettings.OutputAspect.VERTICAL_9_16);
            preview.renderSettings().setFade(0.2, 0.2);
            preview.renderSettings().setAntiAliasing(true);
            preview.renderSettings().setAmbientOcclusion(0.3F);
            String started = controller.startPlayback();
            require(controller.isPlaying(), "overlay playback must start: " + started);
        });
        driver.waitTicks(3);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            require(controller.isPlaying(), "overlay playback should still be running");
            require(controller.project().markers().size() == 1, "marker should remain on the project");
            require(client.gameRenderer.getAppliedPostEffects().contains(BoomboxPostEffect.EFFECT_ID),
                    "cinematic post effect must be applied during playback: "
                            + client.gameRenderer.getAppliedPostEffects());
            String stopped = controller.stopAnything(client);
            require("Playback stopped".equals(stopped), "overlay playback stop failed: " + stopped);
        });
        driver.waitTicks(2);
        driver.runOnClient(client -> require(!client.gameRenderer.getAppliedPostEffects()
                        .contains(BoomboxPostEffect.EFFECT_ID),
                "cinematic post effect must be removed when playback stops"));

        // Editor: camera selector, shot track, undo/redo.
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            if (controller.isRecording() || controller.isPlaying()) {
                controller.stopAnything(client);
            }
            controller.newProject(STUDIO_EDITOR_PROJECT);
            CinematicProject project = controller.project();
            Vec3 base = client.player.position();
            project.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.0, base.z,
                    0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            project.addCameraKey(new CameraKeyframe(2.0, base.x + 2.0, base.y + 1.0, base.z,
                    45.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            project.addCamera("cam_b");
            project.addCameraKey("cam_b", new CameraKeyframe(0.0, base.x - 2.0, base.y + 2.0, base.z,
                    -45.0F, 0.0F, 0.0F, 60.0F, Easing.LINEAR));
            project.addCameraKey("cam_b", new CameraKeyframe(2.0, base.x - 4.0, base.y + 2.0, base.z,
                    -90.0F, 0.0F, 0.0F, 60.0F, Easing.LINEAR));
            project.addShot(new Shot("main", 0.0, 2.0, 0.0));
            BoomboxClient.openEditor();
        });
        driver.waitTicks(2);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            require(client.gui.screen() instanceof BoomboxEditorScreen, "studio editor must open");
            BoomboxEditorScreen editor = (BoomboxEditorScreen) client.gui.screen();
            editor.setEditingCamera("cam_b");
            require("cam_b".equals(editor.editingCamera()), "editor camera selector must switch");
            editor.seek(1.0);
            CameraSample sample = controller.cameraSample();
            require(sample != null && Math.abs(sample.x() - (client.player.position().x + 1.0)) < 1e-3,
                    "editor preview must respect the shot camera track: " + sample);
            require(editor.addCameraKeyAtPlayhead(), "adding a key to the selected camera must succeed");
            require(controller.project().cameraKeys("cam_b").size() == 3, "cam_b must gain a key");
            BoomboxEditorScreen.Selection cameraSelection = editor.selection();
            require(cameraSelection != null && cameraSelection.track() == BoomboxEditorScreen.Track.CAMERA,
                    "new camera key should be selected");
            require(editor.addShotAtPlayhead(), "adding a shot from the editor must succeed");
            require(controller.project().shots().size() == 2, "editor shot add must append a shot");
            BoomboxEditorScreen.Selection shotSelection = editor.selection();
            require(shotSelection != null && shotSelection.track() == BoomboxEditorScreen.Track.SHOT,
                    "new shot should be selected: " + shotSelection);
            require(editor.undo(), "undo must succeed");
            require(controller.project().shots().size() == 1, "undo must remove the added shot");
            require(controller.project().cameraKeys("cam_b").size() == 3, "undo must keep the prior camera key");
            require(editor.undo(), "second undo must succeed");
            require(controller.project().cameraKeys("cam_b").size() == 2, "second undo must remove the added key");
            require(editor.redo(), "redo must succeed");
            require(controller.project().cameraKeys("cam_b").size() == 3, "redo must restore the camera key");
            editor.onClose();
            require(client.gui.screen() == null, "closing studio editor must leave no screen open");
            require(!controller.isEditorPreviewActive(), "closing studio editor must end preview");

            // Batch render queue: save two tiny projects and render them sequentially.
            Vec3 base = client.player.position();
            CinematicProject home = new CinematicProject(QUEUE_HOME_PROJECT);
            home.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.0, base.z,
                    0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            home.addCameraKey(new CameraKeyframe(1.0, base.x + 1.0, base.y + 1.0, base.z,
                    15.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            try {
                for (String name : List.of(QUEUE_PROJECT_A, QUEUE_PROJECT_B)) {
                    CinematicProject job = new CinematicProject(name);
                    job.setFps(10.0);
                    job.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.0, base.z,
                            0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
                    job.addCameraKey(new CameraKeyframe(0.2, base.x + 0.5, base.y + 1.0, base.z,
                            20.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
                    ProjectStore.save(gameDir, job);
                }
            } catch (IOException exception) {
                throw new AssertionError("could not save render queue fixtures", exception);
            }
            controller.newProject(QUEUE_HOME_PROJECT);
            controller.project().addCameraKey(home.cameraKeys().get(0));
            controller.project().addCameraKey(home.cameraKeys().get(1));
            CinematicController queueController = controller;
            client.execute(() -> {
                try {
                    CommandDispatcher<RecordingSource> queueDispatcher = new CommandDispatcher<>();
                    BoomboxCommands.register(queueDispatcher, new RecordingSource());
                    RecordingSource queuedA = exec(queueDispatcher, "boombox queue add " + QUEUE_PROJECT_A);
                    require(queuedA.feedback.get(0).contains("Queued"), "queue add feedback: " + queuedA.feedback);
                    exec(queueDispatcher, "boombox queue add " + QUEUE_PROJECT_B);
                    RecordingSource listed = exec(queueDispatcher, "boombox queue list");
                    require(listed.feedback.get(0).contains(QUEUE_PROJECT_A)
                            && listed.feedback.get(0).contains(QUEUE_PROJECT_B),
                            "queue list missing jobs: " + listed.feedback);
                    RecordingSource started = exec(queueDispatcher, "boombox queue start 10");
                    require(started.feedback.get(0).contains("Queue job '" + QUEUE_PROJECT_A + "'"),
                            "unexpected queue start feedback: " + started.feedback);
                    require(queueController.isQueueRunning(), "queue must report running after start");
                } catch (RuntimeException exception) {
                    throw new AssertionError("render queue test setup failed", exception);
                }
            });
        });
        driver.waitForClient("render queue finished", client -> {
            CinematicController controller = BoomboxClient.controller();
            return !controller.isQueueRunning() && !controller.isPlaying() && !controller.isExporting();
        }, 30000);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            require(QUEUE_HOME_PROJECT.equals(controller.project().name()),
                    "render queue must restore the pre-queue project, got " + controller.project().name());
            require(!controller.isQueueRunning() && !controller.isPlaying(), "render queue must be idle after finishing");
            controller.newProject("untitled");
        });
        for (String name : List.of(QUEUE_PROJECT_A, QUEUE_PROJECT_B)) {
            Files.deleteIfExists(ProjectStore.pathFor(gameDir, name));
        }
        Files.deleteIfExists(wavFile);
        System.out.println("[Boombox GameTest] studio features (cameras/shots/rigs/subtitles/markers/audio/lip-sync/render/undo/queue) passed");
    }

    // ---- optional real Celerant runtime integration (pose override, expression mix, spring bones) ----

    private static void testCelerantRuntimeIntegration(GameTestDriver driver) throws Exception {
        if (!driver.isCelerantInstalled()) {
            return;
        }
        String fixtureProperty = System.getProperty("celerant_boombox.celerantFixture");
        if (fixtureProperty == null || fixtureProperty.isBlank()) {
            System.out.println("[Boombox GameTest] Celerant installed but no -PboomboxCelerantFixture was supplied; "
                    + "skipping live VRM runtime checks");
            return;
        }
        Path fixture = Path.of(fixtureProperty);
        if (!Files.isRegularFile(fixture)) {
            throw new AssertionError("Celerant fixture not found: " + fixture);
        }
        Path target = driver.gameDirectory().resolve("celerant").resolve("models").resolve("minimal.vrm");
        Files.createDirectories(target.getParent());
        Files.copy(fixture, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

        driver.runOnClient(client -> CelerantBridge.setPresent(true));
        driver.waitForClient("Celerant bridge available", client -> CelerantBridge.available(), 8000);
        if (driver.hasRegisteredClientCommand("celerant")) {
            int loadResult = driver.runLoaderClientCommand("celerant vrm load minimal.vrm");
            require(loadResult == 1, "Celerant VRM load command should start, got " + loadResult);
        } else {
            driver.runOnClient(client -> {
                boolean loaded = CelerantBridge.loadAvatar("minimal.vrm", client.player.getX(),
                        client.player.getY(), client.player.getZ());
                require(loaded, "Celerant runtime loadAvatar fallback must start loading ");
            });
        }
        driver.waitForClient("minimal.vrm loaded in Celerant", client -> CelerantBridge.readAvatar()
                .map(info -> info.path() != null && info.path().endsWith("minimal.vrm")).orElse(false), 15000);
        driver.runOnClient(client -> {
            var info = CelerantBridge.readAvatar().orElseThrow();
            if (!info.enabled()) {
                require(CelerantBridge.setAvatarEnabled(true), "Celerant must enable the loaded VRM avatar");
            }
            CinematicController controller = BoomboxClient.controller();
            controller.newProject("gt_celerant_runtime");
            CinematicProject project = controller.project();
            Vec3 base = client.player.position();
            project.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.4, base.z - 3.0,
                    0.0F, 5.0F, 0.0F, 65.0F, Easing.LINEAR));
            project.addCameraKey(new CameraKeyframe(2.0, base.x + 0.5, base.y + 1.4, base.z - 3.0,
                    10.0F, 5.0F, 0.0F, 65.0F, Easing.LINEAR));
            project.addPoseKey(io.github.singlerr.boombox.cinematic.PoseKeyframe.ofPreset(0.0, "wave", 1.0F,
                    2.0, 0.05, 0.05));
            project.addExpressionKey(new ExpressionKeyframe(0.0, "smile", 0.7F));
            project.addExpressionKey(new ExpressionKeyframe(0.0, "blink", 1.0F, 0.3, 0.05, 0.05));

            Map<String, Float> mix = new java.util.LinkedHashMap<>();
            mix.put("smile", 0.7F);
            mix.put("blink", 0.8F);
            require(CelerantBridge.applyExpressionState(
                    new io.github.singlerr.boombox.cinematic.ExpressionState(mix, "smile", 0.7F)),
                    "Celerant extended API must accept an expression mix");
            require(CelerantBridge.setPose(Map.of("rightUpperArm", new float[]{-1.0F, 0.0F, 0.3F})),
                    "Celerant extended API must accept a pose override");
            require(CelerantBridge.setPose(Map.of("hips", new float[]{0.0F, 0.0F, 0.0F}),
                            Map.of("hips", new float[]{0.0F, 0.04F, 0.0F})),
                    "Celerant extended API must accept pose translation deltas");
            var skeleton = CelerantBridge.skeletonProfile()
                    .orElseThrow(() -> new AssertionError("Celerant must expose the actual avatar skeleton profile"));
            require(skeleton.containsKey("rightUpperArm") && skeleton.containsKey("rightLowerArm")
                            && skeleton.containsKey("rightHand") && skeleton.containsKey("leftUpperLeg"),
                    "Celerant skeleton profile missing limb joints: " + skeleton.keySet());
            require(CelerantBridge.hasPose(), "Celerant must report an active pose override");
            require(CelerantBridge.setSpringBonesEnabled(false), "Celerant must toggle spring bones");
            require(!CelerantBridge.springBonesEnabled().orElse(true), "spring bones must report disabled");
            require(CelerantBridge.setSpringBonesEnabled(true), "Celerant must re-enable spring bones");
            require(CelerantBridge.springBonesEnabled().orElse(false), "spring bones must report enabled");
            String started = controller.startPlayback();
            require(controller.isPlaying(), "Celerant playback must start: " + started);
        });
        driver.waitTicks(4);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            require(controller.isPlaying(), "Celerant playback should be running");
            require(CelerantBridge.hasPose(), "playback must keep the pose override applied");
            require(CelerantBridge.springBonesEnabled().orElse(false), "playback must keep spring-bone physics on");
            String stopped = controller.stopAnything(client);
            require("Playback stopped".equals(stopped), "Celerant playback stop failed: " + stopped);
            require(!CelerantBridge.hasPose(), "stopping playback must clear the pose override");

            // A take plays without VR; only recording one needs it.
            Vec3 at = client.player.position().add(4.0, 0.0, 0.0);
            var pose = new Take.Frame(at.x, at.y, at.z, 90.0F, new float[3],
                    Map.of("rightUpperArm", new float[]{0.0F, 0.0F, 0.6F, 0.8F}));
            try {
                String name = TakeStore.save(client.gameDirectory.toPath(), "gt_take",
                        Take.of(new double[]{0.0, 5.0}, List.of(pose, pose)));
                controller.newProject("gt_take");
                controller.takeUse(name, 0.0);
            } catch (IOException exception) {
                throw new AssertionError(exception);
            }
            expectThrows(IllegalStateException.class, () -> controller.recordTake("x", 0.0, 0.0),
                    "a body take must need live VR");
            expectThrows(IllegalStateException.class, () -> controller.recordCamera(0.0, 0.0, 0.3),
                    "a camera take must need VR");
            controller.startPlayback();
        });
        driver.waitTicks(4);
        driver.runOnClient(client -> {
            CinematicController controller = BoomboxClient.controller();
            var drawn = client.getEntityRenderDispatcher().extractEntity(client.player, 1.0F);
            require(controller.shownTake() != null && CelerantBridge.trackingPose() != null, "the take must be on");
            require(Math.abs(drawn.x - client.player.getX() - 4.0) < 0.01, "the avatar must stand in the take: " + drawn.x);
            controller.stopAnything(client);
            require(controller.shownTake() == null && CelerantBridge.trackingPose() == null, "the take must come off");
            CelerantBridge.clearExpression();
            CelerantBridge.setAvatarEnabled(false);
            controller.newProject("untitled");
        });
        System.out.println("[Boombox GameTest] live Celerant runtime integration "
                + "(multi-expression mix, manual pose override, spring-bone physics link) passed");
    }

    private static RecordingSource exec(CommandDispatcher<RecordingSource> dispatcher, String command) {
        RecordingSource source = new RecordingSource();
        int result;
        try {
            result = dispatcher.execute(command, source);
        } catch (Exception exception) {
            throw new AssertionError("command syntax failed: " + command, exception);
        }
        if (result != 1 || !source.errors.isEmpty()) {
            throw new AssertionError("command failed (" + result + "): " + command + " errors=" + source.errors);
        }
        return source;
    }

    private static void writeTestTone(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        int sampleRate = 16000;
        int total = (int) Math.round(sampleRate * 0.6);
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        ByteBuffer sampleBuffer = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < total; i++) {
            double t = i / (double) sampleRate;
            boolean voiced = t >= 0.1 && t < 0.5;
            double value = voiced ? Math.sin(2.0 * Math.PI * ((i / 400) % 2 == 0 ? 220.0 : 660.0) * t) * 0.7 : 0.0;
            sampleBuffer.clear();
            sampleBuffer.putShort((short) Math.round(value * 32767.0));
            pcm.write(sampleBuffer.array());
        }
        byte[] data = pcm.toByteArray();
        ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        header.putInt(36 + data.length);
        header.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        header.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) 1);
        header.putInt(sampleRate);
        header.putInt(sampleRate * 2);
        header.putShort((short) 2);
        header.putShort((short) 16);
        header.put("data".getBytes(StandardCharsets.US_ASCII));
        header.putInt(data.length);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(header.array());
        out.write(data);
        Files.write(path, out.toByteArray());
    }

    // ---- helpers ----

    private static boolean near(float first, float second, float tolerance) {
        return Math.abs(first - second) <= tolerance;
    }

    private static boolean near(double first, double second) {
        return Math.abs(first - second) <= 1e-6;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static <T extends Throwable> void expectThrows(Class<T> type, Runnable action, String message) {
        try {
            action.run();
        } catch (Throwable throwable) {
            if (type.isInstance(throwable)) {
                return;
            }
            throw new AssertionError(message + " (got " + throwable + ")", throwable);
        }
        throw new AssertionError(message + " (no exception thrown)");
    }

    /** Source for a standalone Brigadier tree used to validate our command registration and feedback. */
    private static final class RecordingSource implements BoomboxCommands.Source<RecordingSource> {
        private final List<String> feedback = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

        @Override
        public LiteralArgumentBuilder<RecordingSource> literal(String name) {
            return LiteralArgumentBuilder.literal(name);
        }

        @Override
        public <T> RequiredArgumentBuilder<RecordingSource, T> argument(String name, ArgumentType<T> type) {
            return RequiredArgumentBuilder.argument(name, type);
        }

        @Override
        public int feedback(RecordingSource source, String message) {
            source.feedback.add(message);
            return 1;
        }

        @Override
        public int error(RecordingSource source, String message) {
            source.errors.add(message);
            return 0;
        }
    }
}
