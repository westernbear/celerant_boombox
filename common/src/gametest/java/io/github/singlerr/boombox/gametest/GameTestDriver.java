package io.github.singlerr.boombox.gametest;

import java.nio.file.Path;
import java.util.function.Predicate;

import net.minecraft.client.Minecraft;

/** Small loader-neutral bridge between the shared client GameTest scenarios and each loader harness. */
public interface GameTestDriver {
    @FunctionalInterface
    interface ClientAction {
        void accept(Minecraft client) throws Exception;
    }

    @FunctionalInterface
    interface ClientFunction<T> {
        T apply(Minecraft client) throws Exception;
    }

    /** Runs a function on the client thread and returns its result to the test thread. */
    <T> T computeOnClient(ClientFunction<T> action) throws Exception;

    default void runOnClient(ClientAction action) throws Exception {
        computeOnClient(client -> {
            action.accept(client);
            return null;
        });
    }

    default void waitForClient(String description, Predicate<Minecraft> condition, long timeoutMillis)
            throws Exception {
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        Throwable lastError = null;
        while (System.nanoTime() < deadline) {
            try {
                if (Boolean.TRUE.equals(computeOnClient(condition::test))) {
                    return;
                }
                lastError = null;
            } catch (Throwable throwable) {
                lastError = throwable;
            }
            Thread.sleep(25L);
        }
        String suffix = lastError == null ? "" : " (last error: " + lastError + ")";
        throw new AssertionError("Timed out after " + timeoutMillis + "ms waiting for " + description + suffix);
    }

    /** Advances the client by roughly the requested number of ticks (or frames if ticks are paused). */
    default void waitTicks(int ticks) throws Exception {
        for (int index = 0; index < ticks; index++) {
            computeOnClient(client -> null);
            Thread.sleep(50L);
        }
    }

    Path gameDirectory() throws Exception;

    boolean isCelerantInstalled();

    boolean hasRegisteredClientCommand(String rootLiteral) throws Exception;

    /** Executes a client command through the loader's own command dispatcher and returns its Brigadier result. */
    int runLoaderClientCommand(String command) throws Exception;
}
