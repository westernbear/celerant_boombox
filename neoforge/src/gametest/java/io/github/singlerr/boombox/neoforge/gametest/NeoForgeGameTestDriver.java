package io.github.singlerr.boombox.neoforge.gametest;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import io.github.singlerr.boombox.gametest.GameTestDriver;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.ClientCommandHandler;

final class NeoForgeGameTestDriver implements GameTestDriver {
    private final Minecraft client;

    NeoForgeGameTestDriver(Minecraft client) {
        this.client = client;
    }

    @Override
    public <T> T computeOnClient(ClientFunction<T> action) throws Exception {
        if (client.isSameThread()) {
            return action.apply(client);
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        client.execute(() -> {
            try {
                future.complete(action.apply(client));
            } catch (Throwable throwable) {
                future.completeExceptionally(throwable);
            }
        });
        try {
            return future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof Exception checked) {
                throw checked;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new RuntimeException(cause);
        } catch (TimeoutException exception) {
            throw new AssertionError("Timed out waiting for a client-thread task", exception);
        }
    }

    @Override
    public Path gameDirectory() throws Exception {
        return computeOnClient(client -> client.gameDirectory.toPath());
    }

    @Override
    public boolean isCelerantInstalled() {
        return ModList.get().isLoaded("celerant");
    }

    @Override
    public boolean hasRegisteredClientCommand(String rootLiteral) throws Exception {
        return computeOnClient(client -> {
            var dispatcher = ClientCommandHandler.getDispatcher();
            return dispatcher != null && dispatcher.getRoot().getChild(rootLiteral) != null;
        });
    }

    @Override
    public int runLoaderClientCommand(String command) throws Exception {
        return computeOnClient(client -> {
            var dispatcher = ClientCommandHandler.getDispatcher();
            if (dispatcher == null) {
                throw new AssertionError("NeoForge client command dispatcher is not initialized");
            }
            var source = ClientCommandHandler.getSource();
            int result = dispatcher.execute(command, source);
            System.out.println("[Boombox GameTest] /" + command + " -> result=" + result);
            return result;
        });
    }
}
