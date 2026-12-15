package io.github.singlerr.boombox.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.Easing;
import io.github.singlerr.boombox.cinematic.ProjectStore;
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
                .then(source.literal("expr")
                        .then(source.literal("clear")
                                .executes(context -> run(source, context, () -> controller().addClearExpressionKey())))
                        .then(source.argument("name", StringArgumentType.word())
                                .suggests(expressionNames)
                                .executes(context -> run(source, context,
                                        () -> controller().addExpressionKey(
                                                StringArgumentType.getString(context, "name"), 1.0F)))
                                .then(source.argument("weight", FloatArgumentType.floatArg(0.0F, 1.0F))
                                        .executes(context -> run(source, context,
                                                () -> controller().addExpressionKey(
                                                        StringArgumentType.getString(context, "name"),
                                                        FloatArgumentType.getFloat(context, "weight")))))))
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

    private static List<String> easingNameList() {
        List<String> names = new ArrayList<>();
        for (Easing easing : Easing.values()) {
            names.add(easing.name().toLowerCase(java.util.Locale.ROOT));
        }
        return names;
    }

    private static List<String> expressionNameList() {
        List<String> names = new ArrayList<>(CelerantBridge.expressionNames());
        names.add("clear");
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
