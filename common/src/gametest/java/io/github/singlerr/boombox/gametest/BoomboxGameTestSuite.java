package io.github.singlerr.boombox.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
import io.github.singlerr.boombox.client.CelerantBridge;
import io.github.singlerr.boombox.client.CinematicController;
import io.github.singlerr.boombox.client.editor.BoomboxEditorScreen;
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
        long startNanos = System.nanoTime();
        System.out.println("[Boombox GameTest] starting suite (celerantInstalled=" + driver.isCelerantInstalled() + ")");
        testCelerantBridge(driver);
        testCommands(driver);
        testRecordingAndProjectRoundTrip(driver);
        testPlaybackCameraHudAndExpressions(driver);
        testEditorScreen(driver);
        testRollOrientation(driver);
        testFrameExport(driver);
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
            Vec3 base = client.player.position();
            project.addCameraKey(new CameraKeyframe(0.0, base.x, base.y + 1.0, base.z,
                    0.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            project.addCameraKey(new CameraKeyframe(0.2, base.x + 1.0, base.y + 1.0, base.z,
                    30.0F, 0.0F, 0.0F, 70.0F, Easing.LINEAR));
            client.options.setCameraType(CameraType.FIRST_PERSON);
            if (client.gui.hud.isHidden()) {
                client.gui.hud.toggle();
            }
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
