package io.github.singlerr.boombox.fabric.gametest;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import io.github.singlerr.boombox.gametest.GameTestDriver;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionSet;

final class FabricGameTestDriver implements GameTestDriver {
    private final ClientGameTestContext context;

    FabricGameTestDriver(ClientGameTestContext context) {
        this.context = context;
    }

    @Override
    public <T> T computeOnClient(ClientFunction<T> action) throws Exception {
        return context.computeOnClient(client -> action.apply(client));
    }

    @Override
    public void waitForClient(String description, Predicate<Minecraft> condition, long timeoutMillis) {
        int timeoutTicks = (int) Math.max(1L, timeoutMillis / 50L);
        try {
            context.waitFor(condition, timeoutTicks);
        } catch (AssertionError error) {
            throw new AssertionError("Timed out waiting for " + description, error);
        }
    }

    @Override
    public void waitTicks(int ticks) {
        context.waitTicks(Math.max(0, ticks));
    }

    @Override
    public Path gameDirectory() throws Exception {
        return computeOnClient(client -> client.gameDirectory.toPath());
    }

    @Override
    public boolean isCelerantInstalled() {
        return FabricLoader.getInstance().isModLoaded("celerant");
    }

    @Override
    public boolean hasRegisteredClientCommand(String rootLiteral) throws Exception {
        return computeOnClient(client -> {
            var dispatcher = ClientCommands.getActiveDispatcher();
            return dispatcher != null && dispatcher.getRoot().getChild(rootLiteral) != null;
        });
    }

    @Override
    public int runLoaderClientCommand(String command) throws Exception {
        return computeOnClient(client -> {
            var dispatcher = ClientCommands.getActiveDispatcher();
            if (dispatcher == null) {
                throw new AssertionError("Fabric active client command dispatcher is not set");
            }
            SpySource source = new SpySource(client);
            int result = dispatcher.execute(command, source);
            if (!source.feedback.isEmpty() || !source.errors.isEmpty()) {
                System.out.println("[Boombox GameTest] /" + command + " -> feedback=" + source.feedback
                        + " errors=" + source.errors + " result=" + result);
            }
            return result;
        });
    }

    private static final class SpySource extends ClientSuggestionProvider implements FabricClientCommandSource {
        private final Minecraft client;
        private final List<String> feedback = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

        private SpySource(Minecraft client) {
            super(client.getConnection(), client, PermissionSet.ALL_PERMISSIONS);
            this.client = client;
        }

        @Override
        public void sendFeedback(Component message) {
            feedback.add(message.getString());
        }

        @Override
        public void sendError(Component message) {
            errors.add(message.getString());
        }

        @Override
        public Minecraft getClient() {
            return client;
        }

        @Override
        public LocalPlayer getPlayer() {
            return client.player;
        }

        @Override
        public ClientLevel getLevel() {
            return client.level;
        }

        @Override
        public boolean attended() {
            return true;
        }
    }
}
