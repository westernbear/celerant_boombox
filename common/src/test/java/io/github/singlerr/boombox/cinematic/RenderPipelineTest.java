package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RenderPipelineTest {
    @TempDir
    Path tempDir;

    private static CinematicProject exportProject() {
        CinematicProject project = new CinematicProject("render");
        project.addCameraKey(new CameraKeyframe(0, 0, 64, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(new CameraKeyframe(10, 10, 64, 0, 45, 0, 0, 70, Easing.LINEAR));
        return project;
    }

    @Test
    void ffmpegCommandCombinesSupersampleAspectGradeFadeSubtitlesAndAudio() {
        CinematicProject project = exportProject();
        project.addSubtitle(new SubtitleCue(1.0, 2.0, "Hello"));
        project.setAudioTrack(new AudioTrack("bgm.wav", 2.0, 0.5F, 12.0));
        RenderSettings render = project.renderSettings();
        render.setAspect(RenderSettings.OutputAspect.VERTICAL_9_16);
        render.setFit(RenderSettings.FitMode.CROP);
        render.setSupersample(2);
        render.setCrf(20);
        render.setPreset("fast");
        render.setGrade(0.1F, 1.1F, 1.2F, 0.95F, 0.3F, 8.0F);
        render.setFade(0.5, 1.0);
        render.setRange(1.0, 5.0);

        Path frames = tempDir.resolve("frames");
        Path output = tempDir.resolve("out.mp4");
        Path audio = tempDir.resolve("bgm.wav");
        List<String> command = FfmpegCommandBuilder.build(project, 24.0, frames, output, audio, true);
        String joined = String.join(" ", command);
        assertTrue(command.get(0).equals("ffmpeg"));
        assertTrue(command.contains("-framerate"));
        assertEquals("48", command.get(command.indexOf("-framerate") + 1));
        assertEquals(frames.resolve("frame_%06d.png").toString(), command.get(command.indexOf("-i") + 1));
        assertTrue(command.contains("-itsoffset"));
        assertEquals("1", command.get(command.indexOf("-itsoffset") + 1));
        assertFalse(command.contains("-ss"), "audio starting after the clip starts must be delayed, not seeked");
        assertTrue(command.contains(audio.toString()));
        assertEquals(output.toString(), command.get(command.size() - 1));

        String filter = command.get(command.indexOf("-vf") + 1);
        assertTrue(filter.contains("tmix=frames=2:weights='1 1'"), filter);
        assertTrue(filter.contains("select='eq(mod(n\\,2)\\,1)'"), filter);
        assertTrue(filter.contains("setpts=N/(24*TB)"), filter);
        assertTrue(filter.contains("scale=1080:1920:force_original_aspect_ratio=increase"), filter);
        assertTrue(filter.contains("crop=1080:1920"), filter);
        assertTrue(filter.contains("eq=brightness=0.1000:contrast=1.1000:saturation=1.2000:gamma=0.9500"), filter);
        assertTrue(filter.contains("vignette="), filter);
        assertTrue(filter.contains("noise=alls=8.00:allf=t+u"), filter);
        assertTrue(filter.contains("fade=t=in:st=0:d=0.500"), filter);
        assertTrue(filter.contains("fade=t=out:st=3.000:d=1.000"), filter);
        assertTrue(filter.contains("subtitles=captions.ass"), filter);
        assertTrue(joined.contains("-r 24"));
        assertTrue(joined.contains("-preset fast"));
        assertTrue(joined.contains("-crf 20"));
        assertTrue(joined.contains("-af volume=0.500"));
        assertTrue(joined.contains("-c:a aac -b:a 192k -t 4.000 -shortest"));
        assertFalse(joined.contains("pad="));

        // Audio that began before the export range is seeked into the clip.
        project.setAudioTrack(new AudioTrack("bgm.wav", 0.25, 1.0F, 12.0));
        List<String> seeked = FfmpegCommandBuilder.build(project, 24.0, frames, output, audio, true);
        int ss = seeked.indexOf("-ss");
        assertTrue(ss > 0, "audio earlier than rangeStart must seek: " + seeked);
        assertEquals("0.750", seeked.get(ss + 1));
        assertFalse(seeked.contains("-itsoffset"));
    }

    @Test
    void ffmpegCommandUsesPadFitAndSkipsVideoFiltersByDefault() {
        CinematicProject project = exportProject();
        project.setAudioTrack(new AudioTrack("bgm.wav", 0.0, 1.0F, 3.0));
        List<String> plain = FfmpegCommandBuilder.build(project, 30.0, tempDir.resolve("f"),
                tempDir.resolve("o.mp4"), null, false);
        assertFalse(plain.contains("-vf"), "default source-aspect render should not force filters");
        assertFalse(plain.contains("-af"));
        assertFalse(plain.contains("-r"));

        RenderSettings render = project.renderSettings();
        render.setAspect(RenderSettings.OutputAspect.WIDE_16_9);
        render.setFit(RenderSettings.FitMode.PAD);
        render.setSupersample(1);
        List<String> padded = FfmpegCommandBuilder.build(project, 30.0, tempDir.resolve("f"),
                tempDir.resolve("o.mp4"), null, false);
        String filter = padded.get(padded.indexOf("-vf") + 1);
        assertTrue(filter.contains("scale=1920:1080:force_original_aspect_ratio=decrease"), filter);
        assertTrue(filter.contains("pad=1920:1080:(ow-iw)/2:(oh-ih)/2:black"), filter);
    }

    @Test
    void subtitleWriterProducesValidAssWithPositionsAndEscaping() throws IOException {
        CinematicProject project = new CinematicProject("subs");
        project.addSubtitle(new SubtitleCue(1.5, 3.25, "안녕 {VRM}\nline two"));
        project.addSubtitle(new SubtitleCue(0.0, 1.0, "Title", SubtitleCue.SubtitlePosition.TOP));
        project.addSubtitle(new SubtitleCue(2.0, 4.0, "Center", SubtitleCue.SubtitlePosition.CENTER));
        String ass = SubtitleWriter.toAss(project, 1080, 1920);
        assertTrue(ass.contains("[Script Info]"));
        assertTrue(ass.contains("PlayResX: 1080"));
        assertTrue(ass.contains("PlayResY: 1920"));
        assertTrue(ass.contains("[V4+ Styles]"));
        assertTrue(ass.contains("[Events]"));
        assertTrue(ass.contains("Dialogue: 0,0:00:01.50,0:00:03.25,Default,,0,0,0,,{\\an2}안녕 \\{VRM\\}\\Nline two"), ass);
        assertTrue(ass.contains("Dialogue: 0,0:00:00.00,0:00:01.00,Title,,0,0,0,,{\\an8}Title"), ass);
        assertTrue(ass.contains("Dialogue: 0,0:00:02.00,0:00:04.00,Title,,0,0,0,,{\\an5}Center"), ass);

        Path out = tempDir.resolve("nested").resolve("captions.ass");
        assertNotNull(SubtitleWriter.write(project, out, 1920, 1080).toFile());
        String written = Files.readString(out, StandardCharsets.UTF_8);
        assertTrue(written.contains("안녕"));
    }

    @Test
    void styledSubtitleEmitsAssOverridesAndRoundTripsJson() {
        CinematicProject project = new CinematicProject("styled");
        SubtitleCue.SubtitleStyle style = new SubtitleCue.SubtitleStyle("Lobster Two", 1.5F, 0xFFE9B8, true, true, 180);
        project.addSubtitle(new SubtitleCue(0.5, 2.5, "Kinetic line", SubtitleCue.SubtitlePosition.TOP, style));
        String ass = SubtitleWriter.toAss(project, 1920, 1080);
        // 1080 * 0.048 = 52 base, title base 70, *1.5 = 105; colour 0xFFE9B8 -> BGR B8E9FF.
        assertTrue(ass.contains("{\\an8\\fnLobster Two\\fs105\\c&HB8E9FF&\\b1\\i1\\fad(180,180)}Kinetic line"), ass);

        CinematicProject copy = CinematicProject.fromJson(project.toJson());
        SubtitleCue.SubtitleStyle parsed = copy.subtitles().get(0).style();
        assertEquals("Lobster Two", parsed.font());
        assertEquals(1.5F, parsed.scale(), 1e-6F);
        assertEquals(0xFFE9B8, parsed.colorRgb());
        assertTrue(parsed.bold());
        assertTrue(parsed.italic());
        assertEquals(180, parsed.fadeMs());
        assertFalse(new SubtitleCue(0.0, 1.0, "plain").toJson().has("style"));
        assertThrows(IllegalArgumentException.class, () -> new SubtitleCue.SubtitleStyle("Arial", 9.0F, 0, false, false, 0));
    }

    @Test
    void frameExporterAppliesSupersampleRangeAndWritesSubtitles() throws IOException {
        CinematicProject project = exportProject();
        RenderSettings render = project.renderSettings();
        render.setSupersample(2);
        render.setRange(0.0, 0.5);
        project.addSubtitle(new SubtitleCue(0.1, 0.4, "Export caption"));
        FrameExporter exporter = FrameExporter.create(tempDir, project, 10.0);
        assertEquals(5, exporter.outputFrames());
        assertEquals(2, exporter.supersample());
        assertEquals(10, exporter.totalFrames());
        assertEquals(20.0, exporter.captureFps(), 0.0);
        assertEquals(0.5, exporter.rangeEnd(), 0.0);
        assertTrue(Files.isRegularFile(exporter.exportRoot().resolve("captions.ass")));
        String command = String.join(" ", exporter.encodeCommand());
        assertTrue(command.contains("tmix=frames=2"), command);
        assertTrue(command.contains("subtitles=captions.ass"), command);
        assertEquals(1, exporter.encodeCommand().stream().filter(argument -> argument.equals("-framerate")).count());
        exporter.cancel();
    }

    @Test
    void frameExporterRejectsEmptyOrOutOfBoundsRanges() {
        CinematicProject project = exportProject();
        project.renderSettings().setRange(10.5, 0.0);
        assertThrows(IOException.class, () -> FrameExporter.create(tempDir, project, 10.0));
        project.renderSettings().setRange(4.0, 0.0);
        try {
            FrameExporter exporter = FrameExporter.create(tempDir, project, 10.0);
            assertEquals(60, exporter.outputFrames());
            exporter.cancel();
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
        assertEquals(160, assertDoesNotThrowFrameCount(4.0, 10.0, 4));
        assertThrows(IOException.class, () -> FrameExporter.frameCount(1.0, 10.0, 9));
    }

    private static int assertDoesNotThrowFrameCount(double duration, double fps, int supersample) {
        try {
            return FrameExporter.frameCount(duration, fps, supersample);
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }

    @Test
    void timeScaleChangesExportFrameCountDurationAndAudioTempo() throws IOException {
        CinematicProject project = exportProject();
        project.setTimeScale(0.5);
        project.addCameraKey(new CameraKeyframe(2, 0, 64, 0, 0, 0, 0, 70, Easing.LINEAR));
        project.addCameraKey(new CameraKeyframe(4, 0, 64, 0, 0, 0, 0, 70, Easing.LINEAR));
        // Restore a clean two-second project (keys at 0 and 2) for the runtime calculation.
        CinematicProject slow = new CinematicProject("slowmo");
        slow.addCameraKey(new CameraKeyframe(0, 0, 64, 0, 0, 0, 0, 70, Easing.LINEAR));
        slow.addCameraKey(new CameraKeyframe(2, 4, 64, 0, 0, 0, 0, 70, Easing.LINEAR));
        slow.setTimeScale(0.5);
        slow.setAudioTrack(new AudioTrack("bgm.wav", 0.0, 0.5F, 10.0));
        Files.createDirectories(ProjectStore.audioDir(tempDir));
        Files.writeString(ProjectStore.audioDir(tempDir).resolve("bgm.wav"), "placeholder");
        FrameExporter exporter = FrameExporter.create(tempDir, slow, 10.0);
        assertEquals(40, exporter.outputFrames(), "2s timeline at 0.5x becomes a 4s clip at 10 fps");
        assertEquals(40, exporter.totalFrames());
        String command = String.join(" ", exporter.encodeCommand());
        assertTrue(command.contains("-af volume=0.500,atempo=0.500"), command);
        assertTrue(command.contains("-t 4.000"), command);
        exporter.cancel();

        slow.setTimeScale(4.0);
        FrameExporter fast = FrameExporter.create(tempDir, slow, 10.0);
        assertEquals(5, fast.outputFrames(), "2s timeline at 4x becomes a 0.5s clip at 10 fps");
        assertTrue(String.join(" ", fast.encodeCommand()).contains("atempo=2.000,atempo=2.000"), "4x tempo chains atempo");
        fast.cancel();
        assertEquals("atempo=0.500,atempo=0.500,atempo=0.500,atempo=0.800",
                FfmpegCommandBuilder.atempoChain(0.1));
    }

    @Test
    void audioFileResolutionRejectsTraversalAndFindsFiles() throws IOException {
        Path audioDir = ProjectStore.audioDir(tempDir);
        Files.createDirectories(audioDir.resolve("bgm"));
        Path file = audioDir.resolve("bgm").resolve("theme.wav");
        Files.writeString(file, "data");
        assertEquals("bgm/theme.wav", ProjectStore.relativizeAudioFile(tempDir, file));
        assertEquals(file.toAbsolutePath().normalize(),
                ProjectStore.resolveAudioPath(tempDir, "bgm/theme.wav").toAbsolutePath().normalize());
        assertEquals(file.toAbsolutePath().normalize(),
                ProjectStore.resolveAudioPath(tempDir, "bgm\\theme.wav").toAbsolutePath().normalize());
        assertThrows(IOException.class, () -> ProjectStore.resolveAudioPath(tempDir, "../escape.wav"));
        assertThrows(IOException.class, () -> ProjectStore.resolveAudioPath(tempDir, "/etc/passwd"));
        assertThrows(IOException.class, () -> ProjectStore.resolveAudioPath(tempDir, "C:/Windows/win.ini"));
        assertThrows(IOException.class, () -> ProjectStore.resolveAudioPath(tempDir, ""));
        assertThrows(IOException.class, () -> ProjectStore.relativizeAudioFile(tempDir, tempDir.resolve("outside.wav")));
    }

    @Test
    void wavReaderAndLipSyncGenerateDeterministicTimedKeys() throws IOException {
        Path wav = tempDir.resolve("voice.wav");
        writeMonoPcm16(wav, 16000, syntheticVoice(16000));
        WavAudio.Pcm pcm = WavAudio.read(wav);
        assertEquals(16000, pcm.sampleRate());
        assertEquals(1, pcm.channels());
        assertEquals(0.85, pcm.duration(), 1e-3);
        assertTrue(WavAudio.tryDuration(wav).isPresent());
        assertTrue(WavAudio.tryDuration(tempDir.resolve("missing.wav")).isEmpty());

        String[] visemes = LipSyncGenerator.visemesFor(List.of("happy"));
        assertArrayEquals(LipSyncGenerator.VRM1_VISEMES, visemes);
        String[] vrm0 = LipSyncGenerator.visemesFor(List.of("a", "i", "u", "e", "o"));
        assertArrayEquals(LipSyncGenerator.VRM0_VISEMES, vrm0);
        assertEquals(5, LipSyncGenerator.normalizeVisemes(new String[]{"x"}).length);

        List<ExpressionKeyframe> keys = LipSyncGenerator.generate(pcm, 0.5, 0.8F, LipSyncGenerator.VRM1_VISEMES);
        assertFalse(keys.isEmpty(), "voiced section must produce lip-sync keys");
        Set<String> validNames = Set.of(LipSyncGenerator.VRM1_VISEMES);
        for (ExpressionKeyframe key : keys) {
            assertTrue(validNames.contains(key.name()), "unexpected viseme " + key.name());
            assertTrue(key.timed());
            assertTrue(key.time() >= 0.5 + 0.2, "leading silence must not produce keys: " + key.time());
            assertTrue(key.time() <= 0.5 + 0.75);
            assertTrue(key.weight() > 0.0F && key.weight() <= 0.8F + 1e-6F);
            assertEquals(0.095, key.duration(), 1e-6);
            assertEquals(0.02, key.fadeIn(), 1e-6);
            assertEquals(0.045, key.fadeOut(), 1e-6);
        }
        List<ExpressionKeyframe> silent = LipSyncGenerator.generate(
                new WavAudio.Pcm(new float[1600], 16000, 1), 0.0, 1.0F, null);
        assertTrue(silent.isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> LipSyncGenerator.generate(pcm, -1.0, 1.0F, null));
        assertThrows(IllegalArgumentException.class,
                () -> LipSyncGenerator.generate(pcm, 0.0, 1.5F, null));
    }

    @Test
    void projectHistoryUndoesAndRedoesWithBoundedStack() {
        CinematicProject project = new CinematicProject("original");
        ProjectHistory history = new ProjectHistory(2);
        assertFalse(history.canUndo());
        history.push(project);
        project.addCameraKey(new CameraKeyframe(0, 1, 2, 3, 0, 0, 0, 70, Easing.LINEAR));
        project.setName("edited");
        history.push(project);
        project.addExpressionKey(new ExpressionKeyframe(0.5, "happy", 1.0F));

        CinematicProject undone = history.undo(project);
        assertNotNull(undone);
        assertEquals("edited", undone.name());
        assertEquals(1, undone.cameraKeys().size());
        assertEquals(0, undone.expressionKeys().size());
        assertTrue(history.canRedo());
        assertEquals(1, history.undoSize());

        CinematicProject redone = history.redo(undone);
        assertNotNull(redone);
        assertEquals(1, redone.expressionKeys().size());
        assertEquals("happy", redone.expressionKeys().get(0).name());
        assertFalse(history.canRedo());
        assertEquals(2, history.undoSize());

        history.push(redone);
        history.push(project);
        history.push(undone);
        assertEquals(2, history.undoSize());
        assertTrue(history.canUndo());
        history.clear();
        assertFalse(history.canUndo());
        assertFalse(history.canRedo());
    }

    private static float[] syntheticVoice(int sampleRate) {
        int total = (int) Math.round(sampleRate * 0.85);
        float[] samples = new float[total];
        int voiceStart = (int) Math.round(sampleRate * 0.25);
        int voiceEnd = (int) Math.round(sampleRate * 0.75);
        for (int i = voiceStart; i < voiceEnd; i++) {
            double t = (i - voiceStart) / (double) sampleRate;
            double envelope = 0.55 + 0.35 * Math.sin(2.0 * Math.PI * 3.0 * t);
            double freq = (i / (sampleRate / 20)) % 2 == 0 ? 220.0 : 660.0;
            samples[i] = (float) (Math.sin(2.0 * Math.PI * freq * t) * envelope * 0.8);
        }
        return samples;
    }

    private static void writeMonoPcm16(Path path, int sampleRate, float[] samples) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        ByteBuffer sampleBuffer = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN);
        for (float sample : samples) {
            short value = (short) Math.round(Math.max(-1.0F, Math.min(1.0F, sample)) * 32767.0F);
            sampleBuffer.clear();
            sampleBuffer.putShort(value);
            data.write(sampleBuffer.array());
        }
        byte[] pcm = data.toByteArray();
        ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        header.putInt(36 + pcm.length);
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
        header.putInt(pcm.length);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(header.array());
        out.write(pcm);
        Files.write(path, out.toByteArray());
    }
}
