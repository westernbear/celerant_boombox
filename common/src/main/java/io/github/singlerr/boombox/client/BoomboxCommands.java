package io.github.singlerr.boombox.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.PoseLibrary;
import io.github.singlerr.boombox.cinematic.ProjectStore;
import io.github.singlerr.boombox.cinematic.SpeedKeyframe;
import io.github.singlerr.boombox.cinematic.TakeStore;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;

/** Shared Brigadier command tree; loaders adapt their client command source to {@link Source}. */
public final class BoomboxCommands {
    public interface Source<S> {
        LiteralArgumentBuilder<S> literal(String name);

        <T> RequiredArgumentBuilder<S, T> argument(String name, ArgumentType<T> type);

        int feedback(S source, String message);

        int error(S source, String message);
    }

    private static CommandDispatcher<?> lastDispatcher;

    private BoomboxCommands() {
    }

    public static <S> void register(CommandDispatcher<S> dispatcher, Source<S> source) {
        if (dispatcher == lastDispatcher) {
            return;
        }
        lastDispatcher = dispatcher;
        SuggestionProvider<S> projectNames = (context, builder) ->
                SharedSuggestionProvider.suggest(ProjectStore.list(gameDir()), builder);
        SuggestionProvider<S> easingNames = (context, builder) ->
                SharedSuggestionProvider.suggest(easingNameList(), builder);
        SuggestionProvider<S> expressionNames = (context, builder) ->
                SharedSuggestionProvider.suggest(expressionNameList(), builder);
        SuggestionProvider<S> cameraNames = (context, builder) ->
                SharedSuggestionProvider.suggest(controller().project().cameraNames(), builder);
        SuggestionProvider<S> shotIndices = indexSuggestionProvider(() -> controller().project().shots().size());
        SuggestionProvider<S> poseIndices = indexSuggestionProvider(() -> controller().project().poseKeys().size());
        SuggestionProvider<S> hitIndices = indexSuggestionProvider(() -> controller().project().hits().size());
        SuggestionProvider<S> hitKinds = (context, builder) -> SharedSuggestionProvider.suggest(
                List.of("zoom", "split", "flash", "invert", "shake"), builder);
        SuggestionProvider<S> takeIndices = indexSuggestionProvider(() -> controller().project().takes().size());
        SuggestionProvider<S> takeNames = (context, builder) ->
                SharedSuggestionProvider.suggest(TakeStore.list(gameDir()), builder);
        SuggestionProvider<S> focusIndices = indexSuggestionProvider(() -> controller().project().focusKeys().size());
        SuggestionProvider<S> poseNames = (context, builder) ->
                SharedSuggestionProvider.suggest(PoseLibrary.presetNames(), builder);

        var camera = source.literal("camera")
                .then(source.literal("add")
                        .then(source.argument("name", StringArgumentType.word())
                                .executes(context -> run(source, context,
                                        () -> controller().addCamera(StringArgumentType.getString(context, "name"))))))
                .then(source.literal("use")
                        .then(source.argument("name", StringArgumentType.word())
                                .suggests(cameraNames)
                                .executes(context -> run(source, context,
                                        () -> controller().useCamera(StringArgumentType.getString(context, "name"))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listCameras())))
                .then(source.literal("remove")
                        .then(source.argument("name", StringArgumentType.word())
                                .suggests(cameraNames)
                                .executes(context -> run(source, context,
                                        () -> controller().removeCamera(StringArgumentType.getString(context, "name"))))))
                .then(source.literal("follow")
                        .then(source.argument("x", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                .then(source.argument("y", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                        .then(source.argument("z", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                                .executes(context -> run(source, context,
                                                        () -> controller().setCameraFollow(
                                                                FloatArgumentType.getFloat(context, "x"),
                                                                FloatArgumentType.getFloat(context, "y"),
                                                                FloatArgumentType.getFloat(context, "z"), 1.0F)))
                                                .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().setCameraFollow(
                                                                        FloatArgumentType.getFloat(context, "x"),
                                                                        FloatArgumentType.getFloat(context, "y"),
                                                                        FloatArgumentType.getFloat(context, "z"),
                                                                        FloatArgumentType.getFloat(context, "weight")))))))))
                .then(source.literal("lookat")
                        .then(source.argument("x", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                .then(source.argument("y", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                        .then(source.argument("z", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                                .executes(context -> run(source, context,
                                                        () -> controller().setCameraLookAt(
                                                                FloatArgumentType.getFloat(context, "x"),
                                                                FloatArgumentType.getFloat(context, "y"),
                                                                FloatArgumentType.getFloat(context, "z"), 1.0F)))
                                                .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().setCameraLookAt(
                                                                        FloatArgumentType.getFloat(context, "x"),
                                                                        FloatArgumentType.getFloat(context, "y"),
                                                                        FloatArgumentType.getFloat(context, "z"),
                                                                        FloatArgumentType.getFloat(context, "weight")))))))))
                .then(source.literal("lookatworld")
                        .then(source.argument("x", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                .then(source.argument("y", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                        .then(source.argument("z", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                                .executes(context -> run(source, context,
                                                        () -> controller().setCameraLookAtWorld(
                                                                FloatArgumentType.getFloat(context, "x"),
                                                                FloatArgumentType.getFloat(context, "y"),
                                                                FloatArgumentType.getFloat(context, "z"), 1.0F)))
                                                .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().setCameraLookAtWorld(
                                                                        FloatArgumentType.getFloat(context, "x"),
                                                                        FloatArgumentType.getFloat(context, "y"),
                                                                        FloatArgumentType.getFloat(context, "z"),
                                                                        FloatArgumentType.getFloat(context, "weight")))))))))
                .then(source.literal("shake")
                        .then(source.argument("mode", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        List.of("handheld", "impact", "none"), builder))
                                .executes(context -> run(source, context,
                                        () -> controller().setCameraShake(
                                                StringArgumentType.getString(context, "mode"), 0.15F, 2.0F, 1.2F, 1)))
                                .then(source.argument("positionAmplitude", FloatArgumentType.floatArg(0.0F, 10.0F))
                                        .then(source.argument("rotationDegrees", FloatArgumentType.floatArg(0.0F, 90.0F))
                                                .then(source.argument("frequency", FloatArgumentType.floatArg(0.05F, 20.0F))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().setCameraShake(
                                                                        StringArgumentType.getString(context, "mode"),
                                                                        FloatArgumentType.getFloat(context, "positionAmplitude"),
                                                                        FloatArgumentType.getFloat(context, "rotationDegrees"),
                                                                        FloatArgumentType.getFloat(context, "frequency"), 1)))
                                                        .then(source.argument("seed", IntegerArgumentType.integer(-1000000, 1000000))
                                                                .executes(context -> run(source, context,
                                                                        () -> controller().setCameraShake(
                                                                                StringArgumentType.getString(context, "mode"),
                                                                                FloatArgumentType.getFloat(context, "positionAmplitude"),
                                                                                FloatArgumentType.getFloat(context, "rotationDegrees"),
                                                                                FloatArgumentType.getFloat(context, "frequency"),
                                                                                IntegerArgumentType.getInteger(context, "seed"))))))))))
                .then(source.literal("target")
                        .then(source.literal("follow")
                                .then(source.argument("target", StringArgumentType.greedyString())
                                        .executes(context -> run(source, context,
                                                () -> controller().setCameraTarget("follow",
                                                        StringArgumentType.getString(context, "target"))))))
                        .then(source.literal("lookat")
                                .then(source.argument("target", StringArgumentType.greedyString())
                                        .executes(context -> run(source, context,
                                                () -> controller().setCameraTarget("lookat",
                                                        StringArgumentType.getString(context, "target")))))))
                .then(source.literal("damping")
                        .then(source.argument("modifier", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        List.of("follow", "lookat", "both"), builder))
                                .then(source.argument("seconds", DoubleArgumentType.doubleArg(0.0, 5.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().setCameraDamping(
                                                        StringArgumentType.getString(context, "modifier"),
                                                        DoubleArgumentType.getDouble(context, "seconds")))))))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearCameraRig())));

        var shot = source.literal("shot")
                .then(source.literal("add")
                        .then(source.argument("camera", StringArgumentType.word())
                                .suggests(cameraNames)
                                .then(source.argument("start", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                        .then(source.argument("end", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                                .executes(context -> run(source, context,
                                                        () -> controller().addShot(
                                                                StringArgumentType.getString(context, "camera"),
                                                                DoubleArgumentType.getDouble(context, "start"),
                                                                DoubleArgumentType.getDouble(context, "end"), 0.0)))
                                                .then(source.argument("blend", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().addShot(
                                                                        StringArgumentType.getString(context, "camera"),
                                                                        DoubleArgumentType.getDouble(context, "start"),
                                                                        DoubleArgumentType.getDouble(context, "end"),
                                                                        DoubleArgumentType.getDouble(context, "blend")))))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listShots())))
                .then(source.literal("remove")
                        .then(source.argument("index", IntegerArgumentType.integer(1, CinematicProject.MAX_SHOTS))
                                .suggests(shotIndices)
                                .executes(context -> run(source, context,
                                        () -> controller().removeShot(IntegerArgumentType.getInteger(context, "index") - 1)))))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearShots())));

        var titleText = source.argument("text", StringArgumentType.greedyString())
                .executes(context -> run(source, context, () -> controller().addTitle(
                        DoubleArgumentType.getDouble(context, "start"), DoubleArgumentType.getDouble(context, "end"),
                        DoubleArgumentType.getDouble(context, "x"), DoubleArgumentType.getDouble(context, "y"),
                        DoubleArgumentType.getDouble(context, "size"), DoubleArgumentType.getDouble(context, "tracking"),
                        StringArgumentType.getString(context, "face"), StringArgumentType.getString(context, "text"))));
        var face = source.argument("face", StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("plain", "italic"), builder))
                .then(titleText);
        var titleAdd = source.literal("add")
                .then(source.argument("start", DoubleArgumentType.doubleArg(0, 86400))
                .then(source.argument("end", DoubleArgumentType.doubleArg(0, 86400))
                .then(source.argument("x", DoubleArgumentType.doubleArg(0, 1))
                .then(source.argument("y", DoubleArgumentType.doubleArg(0, 1))
                .then(source.argument("size", DoubleArgumentType.doubleArg(0.005, 1))
                .then(source.argument("tracking", DoubleArgumentType.doubleArg(-0.1, 1)).then(face)))))));
        var title = source.literal("title").then(titleAdd);

        var subtitle = source.literal("subtitle")
                .then(source.literal("add")
                        .then(source.argument("start", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .then(source.argument("end", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                        .then(source.argument("text", StringArgumentType.greedyString())
                                                .executes(context -> run(source, context,
                                                        () -> controller().addSubtitle(
                                                                DoubleArgumentType.getDouble(context, "start"),
                                                                DoubleArgumentType.getDouble(context, "end"),
                                                                StringArgumentType.getString(context, "text"),
                                                                "bottom")))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listSubtitles())))
                .then(source.literal("remove")
                        .then(source.argument("index", IntegerArgumentType.integer(1))
                                .executes(context -> run(source, context, () -> controller().removeSubtitle(
                                        IntegerArgumentType.getInteger(context, "index") - 1)))))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearSubtitles())));

        var marker = source.literal("marker")
                .then(source.literal("add")
                        .then(source.argument("time", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .then(source.argument("label", StringArgumentType.word())
                                        .executes(context -> run(source, context,
                                                () -> controller().addMarker(
                                                        DoubleArgumentType.getDouble(context, "time"),
                                                        StringArgumentType.getString(context, "label"), "")))
                                        .then(source.argument("message", StringArgumentType.greedyString())
                                                .executes(context -> run(source, context,
                                                        () -> controller().addMarker(
                                                                DoubleArgumentType.getDouble(context, "time"),
                                                                StringArgumentType.getString(context, "label"),
                                                                StringArgumentType.getString(context, "message"))))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listMarkers())))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearMarkers())));

        var audio = source.literal("audio")
                .then(source.literal("set")
                        .then(source.argument("file", StringArgumentType.word())
                                .executes(context -> run(source, context,
                                        () -> controller().setAudio(
                                                StringArgumentType.getString(context, "file"), 0.0, 1.0F)))
                                .then(source.argument("offset", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().setAudio(
                                                        StringArgumentType.getString(context, "file"),
                                                        DoubleArgumentType.getDouble(context, "offset"), 1.0F)))
                                        .then(source.argument("volume", FloatArgumentType.floatArg(0.0F, 2.0F))
                                                .executes(context -> run(source, context,
                                                        () -> controller().setAudio(
                                                                StringArgumentType.getString(context, "file"),
                                                                DoubleArgumentType.getDouble(context, "offset"),
                                                                FloatArgumentType.getFloat(context, "volume"))))))))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearAudio())));

        var lipsync = source.literal("lipsync")
                .then(source.argument("file", StringArgumentType.word())
                        .executes(context -> run(source, context,
                                () -> controller().generateLipSync(
                                        StringArgumentType.getString(context, "file"), 1.0F)))
                        .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                .executes(context -> run(source, context,
                                        () -> controller().generateLipSync(
                                                StringArgumentType.getString(context, "file"),
                                                FloatArgumentType.getFloat(context, "weight"))))));

        var render = source.literal("render")
                .then(source.literal("aspect")
                        .then(source.argument("aspect", StringArgumentType.greedyString())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        List.of("source", "16:9", "9:16", "1:1", "4:3", "21:9"), builder))
                                .executes(context -> run(source, context,
                                        () -> controller().setRenderAspect(StringArgumentType.getString(context, "aspect"))))))
                .then(source.literal("size")
                        .then(source.argument("width", IntegerArgumentType.integer(0, 7680))
                                .then(source.argument("height", IntegerArgumentType.integer(0, 7680))
                                        .executes(context -> run(source, context,
                                                () -> controller().setRenderSize(
                                                        IntegerArgumentType.getInteger(context, "width"),
                                                        IntegerArgumentType.getInteger(context, "height")))))))
                .then(source.literal("fit")
                        .then(source.argument("fit", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("pad", "crop"), builder))
                                .executes(context -> run(source, context,
                                        () -> controller().setRenderFit(StringArgumentType.getString(context, "fit"))))))
                .then(source.literal("grade")
                        .then(source.argument("brightness", FloatArgumentType.floatArg(-1.0F, 1.0F))
                                .then(source.argument("contrast", FloatArgumentType.floatArg(0.0F, 2.0F))
                                        .then(source.argument("saturation", FloatArgumentType.floatArg(0.0F, 3.0F))
                                                .then(source.argument("gamma", FloatArgumentType.floatArg(0.1F, 10.0F))
                                                        .then(source.argument("vignette", FloatArgumentType.floatArg(0.0F, 1.0F))
                                                                .then(source.argument("grain", FloatArgumentType.floatArg(0.0F, 100.0F))
                                                                        .executes(context -> run(source, context,
                                                                                () -> controller().setRenderGrade(
                                                                                        FloatArgumentType.getFloat(context, "brightness"),
                                                                                        FloatArgumentType.getFloat(context, "contrast"),
                                                                                        FloatArgumentType.getFloat(context, "saturation"),
                                                                                        FloatArgumentType.getFloat(context, "gamma"),
                                                                                        FloatArgumentType.getFloat(context, "vignette"),
                                                                                        FloatArgumentType.getFloat(context, "grain")))))))))))
                .then(source.literal("fade")
                        .then(source.argument("in", DoubleArgumentType.doubleArg(0.0, 3600.0))
                                .then(source.argument("out", DoubleArgumentType.doubleArg(0.0, 3600.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().setRenderFade(
                                                        DoubleArgumentType.getDouble(context, "in"),
                                                        DoubleArgumentType.getDouble(context, "out")))))))
                .then(source.literal("supersample")
                        .then(source.argument("factor", IntegerArgumentType.integer(1, 8))
                                .executes(context -> run(source, context,
                                        () -> controller().setRenderSupersample(
                                                IntegerArgumentType.getInteger(context, "factor"))))))
                .then(source.literal("subtitles")
                        .then(source.argument("state", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("on", "off"), builder))
                                .executes(context -> run(source, context, () -> {
                                    String state = StringArgumentType.getString(context, "state").toLowerCase(Locale.ROOT);
                                    if (!state.equals("on") && !state.equals("off")) {
                                        throw new IllegalArgumentException("Subtitles state must be 'on' or 'off'");
                                    }
                                    return controller().setRenderSubtitles(state.equals("on"));
                                }))))
                .then(source.literal("crf")
                        .then(source.argument("crf", IntegerArgumentType.integer(0, 51))
                                .executes(context -> run(source, context,
                                        () -> controller().setRenderCrf(IntegerArgumentType.getInteger(context, "crf"))))))
                .then(source.literal("preset")
                        .then(source.argument("preset", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        List.of("ultrafast", "superfast", "veryfast", "faster", "fast", "medium",
                                                "slow", "slower", "veryslow"), builder))
                                .executes(context -> run(source, context,
                                        () -> controller().setRenderPreset(StringArgumentType.getString(context, "preset"))))))
                .then(source.literal("range")
                        .then(source.argument("start", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .then(source.argument("end", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().setRenderRange(
                                                        DoubleArgumentType.getDouble(context, "start"),
                                                        DoubleArgumentType.getDouble(context, "end")))))))
                .then(source.literal("aa")
                        .then(source.argument("state", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("on", "off"), builder))
                                .executes(context -> run(source, context, () -> {
                                    String state = StringArgumentType.getString(context, "state").toLowerCase(Locale.ROOT);
                                    if (!state.equals("on") && !state.equals("off")) {
                                        throw new IllegalArgumentException("AA state must be 'on' or 'off'");
                                    }
                                    return controller().setRenderAntiAliasing(state.equals("on"));
                                }))))
                .then(source.literal("ao")
                        .then(source.argument("strength", FloatArgumentType.floatArg(0.0F, 1.0F))
                                .executes(context -> run(source, context,
                                        () -> controller().setRenderAmbientOcclusion(
                                                FloatArgumentType.getFloat(context, "strength"))))))
                .then(source.literal("freeze")
                        .then(source.argument("state", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("on", "off"), builder))
                                .executes(context -> run(source, context, () -> {
                                    String state = StringArgumentType.getString(context, "state").toLowerCase(Locale.ROOT);
                                    if (!state.equals("on") && !state.equals("off")) {
                                        throw new IllegalArgumentException("Freeze state must be 'on' or 'off'");
                                    }
                                    return controller().setRenderFreezeWorld(state.equals("on"));
                                }))))
                .then(source.literal("frames")
                        .then(source.literal("keep")
                                .executes(context -> run(source, context, () -> controller().setRenderKeepFrames(true))))
                        .then(source.literal("delete")
                                .executes(context -> run(source, context, () -> controller().setRenderKeepFrames(false)))))
                .then(source.literal("rays")
                        .then(source.argument("strength", FloatArgumentType.floatArg(0.0F, 1.0F))
                                .executes(context -> run(source, context,
                                        () -> controller().setRenderRayTracing(
                                                FloatArgumentType.getFloat(context, "strength"))))))
                .then(source.literal("show")
                        .executes(context -> run(source, context, () -> controller().renderSummary())));

        var time = source.literal("time")
                .then(source.literal("scale")
                        .then(source.argument("value", DoubleArgumentType.doubleArg(
                                        CinematicProject.MIN_TIME_SCALE, CinematicProject.MAX_TIME_SCALE))
                                .executes(context -> run(source, context,
                                        () -> controller().setTimeScale(
                                                DoubleArgumentType.getDouble(context, "value"))))))
                .then(source.literal("speed")
                        .then(source.argument("time", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .then(source.argument("speed", DoubleArgumentType.doubleArg(0.0, SpeedKeyframe.MAX_SPEED))
                                        .executes(context -> run(source, context,
                                                () -> controller().addSpeedKey(
                                                        DoubleArgumentType.getDouble(context, "time"),
                                                        DoubleArgumentType.getDouble(context, "speed"))))))
                        .then(source.literal("clear")
                                .executes(context -> run(source, context, () -> controller().clearSpeedKeys()))))
                .then(source.literal("show")
                        .executes(context -> run(source, context, () -> controller().timeSummary())));

        var queue = source.literal("queue")
                .then(source.literal("add")
                        .then(source.argument("project", StringArgumentType.word())
                                .suggests(projectNames)
                                .executes(context -> run(source, context,
                                        () -> controller().queueAdd(StringArgumentType.getString(context, "project"))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().queueList())))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().queueClear())))
                .then(source.literal("start")
                        .executes(context -> run(source, context, () -> controller().queueStart(0.0)))
                        .then(source.argument("fps", FloatArgumentType.floatArg(1.0F, 240.0F))
                                .executes(context -> run(source, context,
                                        () -> controller().queueStart(FloatArgumentType.getFloat(context, "fps"))))));

        var pose = source.literal("pose")
                .then(source.literal("lookat")
                        .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                .executes(context -> run(source, context,
                                        () -> controller().setCameraGaze(
                                                FloatArgumentType.getFloat(context, "weight"))))))
                .then(source.literal("add")
                        .then(source.argument("time", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .then(source.argument("preset", StringArgumentType.word())
                                        .suggests(poseNames)
                                        .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                                .then(source.argument("duration", DoubleArgumentType.doubleArg(0.01, 3600.0))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().addPoseKey(
                                                                        DoubleArgumentType.getDouble(context, "time"),
                                                                        StringArgumentType.getString(context, "preset"),
                                                                        FloatArgumentType.getFloat(context, "weight"),
                                                                        DoubleArgumentType.getDouble(context, "duration"),
                                                                        0.0, 0.0)))
                                                        .then(source.argument("fadeIn", DoubleArgumentType.doubleArg(0.0, 3600.0))
                                                                .then(source.argument("fadeOut", DoubleArgumentType.doubleArg(0.0, 3600.0))
                                                                        .executes(context -> run(source, context,
                                                                                () -> controller().addPoseKey(
                                                                                        DoubleArgumentType.getDouble(context, "time"),
                                                                                        StringArgumentType.getString(context, "preset"),
                                                                                        FloatArgumentType.getFloat(context, "weight"),
                                                                                        DoubleArgumentType.getDouble(context, "duration"),
                                                                                        DoubleArgumentType.getDouble(context, "fadeIn"),
                                                                                        DoubleArgumentType.getDouble(context, "fadeOut")))))))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listPoseKeys())))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearPoseKeys())))
                .then(source.literal("remove")
                        .then(source.argument("index", IntegerArgumentType.integer(1, CinematicProject.MAX_KEYS))
                                .suggests(poseIndices)
                                .executes(context -> run(source, context,
                                        () -> controller().removePoseKey(IntegerArgumentType.getInteger(context, "index") - 1)))));

        var focus = source.literal("focus")
                .then(source.literal("add")
                        .then(source.argument("time", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .then(source.argument("distance", DoubleArgumentType.doubleArg(0.1, 1024.0))
                                        .then(source.argument("range", DoubleArgumentType.doubleArg(0.1, 1024.0))
                                                .then(source.argument("blur", FloatArgumentType.floatArg(0.0F, 16.0F))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().addFocusKey(
                                                                        DoubleArgumentType.getDouble(context, "time"),
                                                                        DoubleArgumentType.getDouble(context, "distance"),
                                                                        DoubleArgumentType.getDouble(context, "range"),
                                                                        FloatArgumentType.getFloat(context, "blur"),
                                                                        Easing.LINEAR)))
                                                        .then(source.argument("easing", StringArgumentType.word())
                                                                .suggests(easingNames)
                                                                .executes(context -> run(source, context,
                                                                        () -> controller().addFocusKey(
                                                                                DoubleArgumentType.getDouble(context, "time"),
                                                                                DoubleArgumentType.getDouble(context, "distance"),
                                                                                DoubleArgumentType.getDouble(context, "range"),
                                                                                FloatArgumentType.getFloat(context, "blur"),
                                                                                Easing.parse(StringArgumentType.getString(context, "easing"),
                                                                                        Easing.LINEAR))))))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listFocusKeys())))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearFocusKeys())))
                .then(source.literal("remove")
                        .then(source.argument("index", IntegerArgumentType.integer(1, CinematicProject.MAX_KEYS))
                                .suggests(focusIndices)
                                .executes(context -> run(source, context,
                                        () -> controller().removeFocusKey(IntegerArgumentType.getInteger(context, "index") - 1)))));

        var hit = source.literal("hit")
                .then(source.literal("add")
                        .then(source.argument("time", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .then(source.argument("kind", StringArgumentType.word())
                                        .suggests(hitKinds)
                                        .executes(context -> run(source, context,
                                                () -> controller().addHit(
                                                        DoubleArgumentType.getDouble(context, "time"),
                                                        StringArgumentType.getString(context, "kind"), 0.0F, 0.0)))
                                        .then(source.argument("strength", FloatArgumentType.floatArg(0.01F, 4.0F))
                                                .then(source.argument("decay", DoubleArgumentType.doubleArg(0.01, 10.0))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().addHit(
                                                                        DoubleArgumentType.getDouble(context, "time"),
                                                                        StringArgumentType.getString(context, "kind"),
                                                                        FloatArgumentType.getFloat(context, "strength"),
                                                                        DoubleArgumentType.getDouble(context, "decay")))))))))
                .then(source.literal("beat")
                        .then(source.argument("bpm", DoubleArgumentType.doubleArg(20.0, 400.0))
                                .then(source.argument("start", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                        .then(source.argument("end", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                                .then(source.argument("kind", StringArgumentType.word())
                                                        .suggests(hitKinds)
                                                        .executes(context -> run(source, context,
                                                                () -> controller().addHitsOnBeat(
                                                                        DoubleArgumentType.getDouble(context, "bpm"),
                                                                        DoubleArgumentType.getDouble(context, "start"),
                                                                        DoubleArgumentType.getDouble(context, "end"),
                                                                        StringArgumentType.getString(context, "kind"), 0.0F, 0.0)))
                                                        .then(source.argument("strength", FloatArgumentType.floatArg(0.01F, 4.0F))
                                                                .then(source.argument("decay", DoubleArgumentType.doubleArg(0.01, 10.0))
                                                                        .executes(context -> run(source, context,
                                                                                () -> controller().addHitsOnBeat(
                                                                                        DoubleArgumentType.getDouble(context, "bpm"),
                                                                                        DoubleArgumentType.getDouble(context, "start"),
                                                                                        DoubleArgumentType.getDouble(context, "end"),
                                                                                        StringArgumentType.getString(context, "kind"),
                                                                                        FloatArgumentType.getFloat(context, "strength"),
                                                                                        DoubleArgumentType.getDouble(context, "decay")))))))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listHits())))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearHits())))
                .then(source.literal("remove")
                        .then(source.argument("index", IntegerArgumentType.integer(1, CinematicProject.MAX_KEYS))
                                .suggests(hitIndices)
                                .executes(context -> run(source, context,
                                        () -> controller().removeHit(IntegerArgumentType.getInteger(context, "index") - 1)))));

        var world = source.literal("world")
                .then(source.literal("record")
                        .then(source.literal("start")
                                .then(source.argument("name", StringArgumentType.word())
                                        .executes(context -> run(source, context,
                                                () -> controller().worldRecordStart(
                                                        StringArgumentType.getString(context, "name"))))))
                        .then(source.literal("stop")
                                .executes(context -> run(source, context, () -> controller().worldRecordStop()))))
                .then(source.literal("use")
                        .then(source.argument("name", StringArgumentType.word())
                                .executes(context -> run(source, context,
                                        () -> controller().worldUse(
                                                StringArgumentType.getString(context, "name"))))))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().worldClear())))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().worldList())))
                .then(source.literal("status")
                        .executes(context -> run(source, context, () -> controller().worldStatus())));

        var take = source.literal("take")
                .then(source.literal("record")
                        .executes(context -> run(source, context,
                                () -> controller().recordTake("take", 0.0, CinematicController.COUNT_IN)))
                        .then(source.argument("name", StringArgumentType.word())
                                .executes(context -> run(source, context,
                                        () -> controller().recordTake(StringArgumentType.getString(context, "name"),
                                                0.0, CinematicController.COUNT_IN)))
                                .then(source.argument("start", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().recordTake(
                                                        StringArgumentType.getString(context, "name"),
                                                        DoubleArgumentType.getDouble(context, "start"),
                                                        CinematicController.COUNT_IN)))
                                        .then(source.argument("countIn", DoubleArgumentType.doubleArg(0.0, 60.0))
                                                .executes(context -> run(source, context,
                                                        () -> controller().recordTake(
                                                                StringArgumentType.getString(context, "name"),
                                                                DoubleArgumentType.getDouble(context, "start"),
                                                                DoubleArgumentType.getDouble(context, "countIn"))))))))
                .then(source.literal("camera")
                        .executes(context -> run(source, context,
                                () -> controller().recordCamera(0.0, CinematicController.COUNT_IN,
                                        CinematicController.SMOOTHING)))
                        .then(source.argument("start", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .executes(context -> run(source, context,
                                        () -> controller().recordCamera(DoubleArgumentType.getDouble(context, "start"),
                                                CinematicController.COUNT_IN, CinematicController.SMOOTHING)))
                                .then(source.argument("smoothing", DoubleArgumentType.doubleArg(0.0, 5.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().recordCamera(
                                                        DoubleArgumentType.getDouble(context, "start"),
                                                        CinematicController.COUNT_IN,
                                                        DoubleArgumentType.getDouble(context, "smoothing")))))))
                .then(source.literal("stop")
                        .executes(context -> run(source, context, () -> controller().stopTake())))
                .then(source.literal("use")
                        .then(source.argument("name", StringArgumentType.word())
                                .suggests(takeNames)
                                .executes(context -> run(source, context,
                                        () -> controller().takeUse(StringArgumentType.getString(context, "name"), 0.0)))
                                .then(source.argument("start", DoubleArgumentType.doubleArg(-600.0, 86400.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().takeUse(
                                                        StringArgumentType.getString(context, "name"),
                                                        DoubleArgumentType.getDouble(context, "start")))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().takeList())))
                .then(source.literal("remove")
                        .then(source.argument("index", IntegerArgumentType.integer(1, CinematicProject.MAX_TAKES))
                                .suggests(takeIndices)
                                .executes(context -> run(source, context,
                                        () -> controller().takeRemove(IntegerArgumentType.getInteger(context, "index") - 1)))))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().takeClear())));

        var ragdoll = source.literal("ragdoll")
                .then(source.literal("add")
                        .then(source.argument("time", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                .then(source.argument("duration", DoubleArgumentType.doubleArg(0.01, 3600.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().addRagdollKey(
                                                        DoubleArgumentType.getDouble(context, "time"),
                                                        DoubleArgumentType.getDouble(context, "duration"),
                                                        1.0F, 0.0F, 0.0F, -0.4F, 1)))
                                        .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                                .executes(context -> run(source, context,
                                                        () -> controller().addRagdollKey(
                                                                DoubleArgumentType.getDouble(context, "time"),
                                                                DoubleArgumentType.getDouble(context, "duration"),
                                                                FloatArgumentType.getFloat(context, "weight"),
                                                                0.0F, 0.0F, -0.4F, 1)))
                                                .then(source.argument("seed",
                                                                IntegerArgumentType.integer(-1000000, 1000000))
                                                        .executes(context -> run(source, context,
                                                                () -> controller().addRagdollKey(
                                                                        DoubleArgumentType.getDouble(context, "time"),
                                                                        DoubleArgumentType.getDouble(context, "duration"),
                                                                        FloatArgumentType.getFloat(context, "weight"),
                                                                        0.0F, 0.0F, -0.4F,
                                                                        IntegerArgumentType.getInteger(context, "seed")))))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listRagdollKeys())))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearRagdollKeys())))
                .then(source.literal("remove")
                        .then(source.argument("index", IntegerArgumentType.integer(1, 1000))
                                .executes(context -> run(source, context,
                                        () -> controller().removeRagdollKey(
                                                IntegerArgumentType.getInteger(context, "index") - 1)))));

        var ik = source.literal("ik")
                .then(source.literal("set")
                        .then(source.argument("limb", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        List.of("hand", "foot", "leftHand", "rightHand", "leftFoot", "rightFoot"),
                                        builder))
                                .then(source.argument("side", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                List.of("left", "right"), builder))
                                        .then(source.argument("x", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                                .then(source.argument("y", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                                        .then(source.argument("z", FloatArgumentType.floatArg(-30000000.0F, 30000000.0F))
                                                                .executes(context -> run(source, context,
                                                                        () -> controller().setIkTarget(
                                                                                StringArgumentType.getString(context, "limb"),
                                                                                StringArgumentType.getString(context, "side"),
                                                                                FloatArgumentType.getFloat(context, "x"),
                                                                                FloatArgumentType.getFloat(context, "y"),
                                                                                FloatArgumentType.getFloat(context, "z"),
                                                                                1.0F)))
                                                                .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                                                        .executes(context -> run(source, context,
                                                                                () -> controller().setIkTarget(
                                                                                        StringArgumentType.getString(context, "limb"),
                                                                                        StringArgumentType.getString(context, "side"),
                                                                                        FloatArgumentType.getFloat(context, "x"),
                                                                                        FloatArgumentType.getFloat(context, "y"),
                                                                                        FloatArgumentType.getFloat(context, "z"),
                                                                                        FloatArgumentType.getFloat(context, "weight")))))))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listIkTargets())))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearIkTargets())))
                .then(source.literal("remove")
                        .then(source.argument("chain", StringArgumentType.word())
                                .executes(context -> run(source, context,
                                        () -> controller().removeIkTarget(
                                                StringArgumentType.getString(context, "chain"))))));

        var importCmd = source.literal("import")
                .then(source.literal("vmd")
                        .then(source.argument("file", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        listVmdFiles(), builder))
                                .executes(context -> run(source, context,
                                        () -> controller().importVmdAll(
                                                StringArgumentType.getString(context, "file"))))
                                .then(source.argument("mode", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                List.of("all", "camera", "motion", "morph"), builder))
                                        .executes(context -> run(source, context, () -> {
                                            String mode = StringArgumentType.getString(context, "mode")
                                                    .toLowerCase(Locale.ROOT);
                                            String file = StringArgumentType.getString(context, "file");
                                            return switch (mode) {
                                                case "camera" -> controller().importVmd(file, true, false, false);
                                                case "motion" -> controller().importVmd(file, false, true, false);
                                                case "morph" -> controller().importVmd(file, false, false, true);
                                                default -> controller().importVmdAll(file);
                                            };
                                        })))));

        var sequence = source.literal("sequence")
                .then(source.literal("add")
                        .then(source.argument("project", StringArgumentType.word())
                                .suggests(projectNames)
                                .then(source.argument("start", DoubleArgumentType.doubleArg(0.0, 86400.0))
                                        .executes(context -> run(source, context,
                                                () -> controller().addSubsequence(
                                                        StringArgumentType.getString(context, "project"),
                                                        StringArgumentType.getString(context, "project"),
                                                        DoubleArgumentType.getDouble(context, "start"),
                                                        1.0, true)))
                                        .then(source.argument("speed", DoubleArgumentType.doubleArg(0.1, 4.0))
                                                .executes(context -> run(source, context,
                                                        () -> controller().addSubsequence(
                                                                StringArgumentType.getString(context, "project"),
                                                                StringArgumentType.getString(context, "project"),
                                                                DoubleArgumentType.getDouble(context, "start"),
                                                                DoubleArgumentType.getDouble(context, "speed"),
                                                                true)))
                                                .then(source.argument("camera", StringArgumentType.word())
                                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                                List.of("on", "off"), builder))
                                                        .executes(context -> run(source, context, () -> {
                                                            String state = StringArgumentType.getString(context, "camera")
                                                                    .toLowerCase(Locale.ROOT);
                                                            if (!state.equals("on") && !state.equals("off")) {
                                                                throw new IllegalArgumentException(
                                                                        "Camera override must be 'on' or 'off'");
                                                            }
                                                            return controller().addSubsequence(
                                                                    StringArgumentType.getString(context, "project"),
                                                                    StringArgumentType.getString(context, "project"),
                                                                    DoubleArgumentType.getDouble(context, "start"),
                                                                    DoubleArgumentType.getDouble(context, "speed"),
                                                                    state.equals("on"));
                                                        })))))))
                .then(source.literal("list")
                        .executes(context -> run(source, context, () -> controller().listSubsequences())))
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().clearSubsequences())))
                .then(source.literal("remove")
                        .then(source.argument("index", IntegerArgumentType.integer(1, CinematicProject.MAX_SEQUENCES))
                                .executes(context -> run(source, context,
                                        () -> controller().removeSubsequence(
                                                IntegerArgumentType.getInteger(context, "index") - 1)))));

        var expr = source.literal("expr")
                .then(source.literal("clear")
                        .executes(context -> run(source, context, () -> controller().addClearExpressionKey())))
                .then(source.literal("timed")
                        .then(source.argument("name", StringArgumentType.word())
                                .suggests(expressionNames)
                                .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                        .then(source.argument("duration", DoubleArgumentType.doubleArg(0.01, 3600.0))
                                                .executes(context -> run(source, context,
                                                        () -> controller().addTimedExpressionKey(
                                                                StringArgumentType.getString(context, "name"),
                                                                FloatArgumentType.getFloat(context, "weight"),
                                                                DoubleArgumentType.getDouble(context, "duration"),
                                                                0.0, 0.0)))
                                                .then(source.argument("fadeIn", DoubleArgumentType.doubleArg(0.0, 3600.0))
                                                        .then(source.argument("fadeOut", DoubleArgumentType.doubleArg(0.0, 3600.0))
                                                                .executes(context -> run(source, context,
                                                                        () -> controller().addTimedExpressionKey(
                                                                                StringArgumentType.getString(context, "name"),
                                                                                FloatArgumentType.getFloat(context, "weight"),
                                                                                DoubleArgumentType.getDouble(context, "duration"),
                                                                                DoubleArgumentType.getDouble(context, "fadeIn"),
                                                                                DoubleArgumentType.getDouble(context, "fadeOut"))))))))))
                .then(source.argument("name", StringArgumentType.word())
                        .suggests(expressionNames)
                        .executes(context -> run(source, context,
                                () -> controller().addExpressionKey(
                                        StringArgumentType.getString(context, "name"), 1.0F)))
                        .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                .executes(context -> run(source, context,
                                        () -> controller().addExpressionKey(
                                                StringArgumentType.getString(context, "name"),
                                                FloatArgumentType.getFloat(context, "weight"))))));

        dispatcher.register(source.literal("boombox")
                .then(source.literal("project")
                        .then(source.literal("new")
                                .then(source.argument("name", StringArgumentType.word())
                                        .executes(context -> run(source, context,
                                                () -> controller().newProject(StringArgumentType.getString(context, "name"))))))
                        .then(source.literal("save")
                                .executes(context -> run(source, context, () -> controller().saveProject()))
                                .then(source.argument("name", StringArgumentType.word())
                                        .executes(context -> run(source, context,
                                                () -> controller().saveProjectAs(StringArgumentType.getString(context, "name"))))))
                        .then(source.literal("load")
                                .then(source.argument("name", StringArgumentType.word())
                                        .suggests(projectNames)
                                        .executes(context -> run(source, context,
                                                () -> controller().loadProject(StringArgumentType.getString(context, "name"))))))
                        .then(source.literal("list")
                                .executes(context -> run(source, context, () -> controller().listProjects()))))
                .then(source.literal("record")
                        .then(source.literal("start")
                                .then(source.argument("name", StringArgumentType.word())
                                        .executes(context -> run(source, context,
                                                () -> controller().startRecording(StringArgumentType.getString(context, "name"))))))
                        .then(source.literal("stop")
                                .executes(context -> run(source, context, () -> controller().stopRecording()))))
                .then(source.literal("key")
                        .executes(context -> run(source, context, () -> controller().addCameraKey(Easing.LINEAR, 0.0F)))
                        .then(source.argument("easing", StringArgumentType.word())
                                .suggests(easingNames)
                                .executes(context -> run(source, context,
                                        () -> controller().addCameraKey(
                                                Easing.parse(StringArgumentType.getString(context, "easing"), Easing.LINEAR),
                                                0.0F)))
                                .then(source.argument("roll", FloatArgumentType.floatArg(-180.0F, 180.0F))
                                        .executes(context -> run(source, context,
                                                () -> controller().addCameraKey(
                                                        Easing.parse(StringArgumentType.getString(context, "easing"), Easing.LINEAR),
                                                        FloatArgumentType.getFloat(context, "roll")))))))
                .then(expr)
                .then(pose)
                .then(ragdoll)
                .then(ik)
                .then(importCmd)
                .then(sequence)
                .then(world)
                .then(take)
                .then(focus)
                .then(hit)
                .then(camera)
                .then(shot)
                .then(subtitle)
                .then(title)
                .then(marker)
                .then(audio)
                .then(lipsync)
                .then(render)
                .then(time)
                .then(queue)
                .then(source.literal("play")
                        .executes(context -> run(source, context, () -> controller().startPlayback())))
                .then(source.literal("export")
                        .executes(context -> run(source, context, () -> controller().startExport(0.0)))
                        .then(source.argument("fps", FloatArgumentType.floatArg(1.0F, 240.0F))
                                .executes(context -> run(source, context,
                                        () -> controller().startExport(FloatArgumentType.getFloat(context, "fps"))))))
                .then(source.literal("stop")
                        .executes(context -> run(source, context,
                                () -> controller().stopAnything(Minecraft.getInstance()))))
                .then(source.literal("editor")
                        .executes(context -> run(source, context, BoomboxClient::openEditor)))
                .then(source.literal("status")
                        .executes(context -> run(source, context, () -> controller().status()))));
    }

    private static CinematicController controller() {
        return BoomboxClient.controller();
    }

    private static java.nio.file.Path gameDir() {
        Minecraft client = Minecraft.getInstance();
        return client == null ? java.nio.file.Path.of(".") : client.gameDirectory.toPath();
    }

    private static <S> SuggestionProvider<S> indexSuggestionProvider(java.util.function.IntSupplier countSupplier) {
        return (context, builder) -> {
            int count = countSupplier.getAsInt();
            List<String> indices = new ArrayList<>();
            for (int i = 1; i <= count; i++) {
                indices.add(Integer.toString(i));
            }
            return SharedSuggestionProvider.suggest(indices, builder);
        };
    }

    private static List<String> easingNameList() {
        List<String> names = new ArrayList<>();
        for (Easing easing : Easing.values()) {
            names.add(easing.name().toLowerCase(Locale.ROOT));
        }
        return names;
    }

    private static List<String> expressionNameList() {
        List<String> names = new ArrayList<>(CelerantBridge.expressionNames());
        names.add("clear");
        return names;
    }

    private static List<String> listVmdFiles() {
        java.nio.file.Path dir = gameDir().resolve("boombox").resolve("vmd");
        if (!java.nio.file.Files.isDirectory(dir)) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        try (var stream = java.nio.file.Files.list(dir)) {
            stream.forEach(path -> {
                String file = path.getFileName().toString();
                if (file.toLowerCase(Locale.ROOT).endsWith(".vmd")) {
                    names.add(file);
                }
            });
        } catch (java.io.IOException ignored) {
            return List.of();
        }
        java.util.Collections.sort(names);
        return names;
    }

    private static <S> int run(Source<S> source, CommandContext<S> context, Supplier<String> action) {
        try {
            return source.feedback(context.getSource(), action.get());
        } catch (RuntimeException exception) {
            String message = exception.getMessage() == null ? exception.toString() : exception.getMessage();
            return source.error(context.getSource(), message);
        }
    }
}
