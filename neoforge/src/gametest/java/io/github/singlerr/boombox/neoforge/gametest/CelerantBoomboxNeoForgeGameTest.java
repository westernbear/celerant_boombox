package io.github.singlerr.boombox.neoforge.gametest;

import io.github.singlerr.boombox.gametest.BoomboxGameTestSuite;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod("celerant_boombox_gametest")
public final class CelerantBoomboxNeoForgeGameTest {
    private enum Phase {
        WAIT_WORLD,
        WAIT_READY,
        RUNNING,
        DONE
    }

    private static final int WORLD_TIMEOUT_TICKS = 4000;
    private static final int READY_TICKS = 40;

    private static Phase phase = Phase.WAIT_WORLD;
    private static int ticks;
    private static int phaseTicks;
    private static boolean worldRequested;
    private static volatile boolean testDone;
    private static volatile Throwable failure;
    private static volatile boolean finished;

    public CelerantBoomboxNeoForgeGameTest(IEventBus modEventBus) {
        if (!FMLEnvironment.getDist().isClient()) {
            return;
        }
        if (!Boolean.getBoolean("celerant_boombox.gametest")) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(CelerantBoomboxNeoForgeGameTest::onClientTick);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (finished) {
            return;
        }
        try {
            tick();
        } catch (Throwable throwable) {
            fail(throwable);
        }
    }

    private static void tick() {
        ticks++;
        phaseTicks++;
        Minecraft client = Minecraft.getInstance();
        switch (phase) {
            case WAIT_WORLD -> {
                if (client.level != null && client.player != null && client.getConnection() != null) {
                    next(Phase.WAIT_READY);
                    System.out.println("[Boombox GameTest] NeoForge world joined");
                } else if (!worldRequested && client.gui.overlay() == null) {
                    worldRequested = true;
                    System.out.println("[Boombox GameTest] creating NeoForge test world");
                    client.createWorldOpenFlows().createFreshLevel("boombox-gametest-" + System.currentTimeMillis(),
                            new LevelSettings("Boombox GameTest", GameType.CREATIVE,
                                    LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                            WorldOptions.testWorldWithRandomSeed(), WorldPresets::createTestWorldDimensions,
                            client.gui.screen());
                } else if (ticks > WORLD_TIMEOUT_TICKS) {
                    fail(new IllegalStateException("NeoForge client never joined a world (worldRequested="
                            + worldRequested + ")"));
                }
            }
            case WAIT_READY -> {
                if (client.level == null || client.player == null) {
                    fail(new IllegalStateException("Lost the world while preparing the NeoForge GameTest"));
                }
                if (phaseTicks == 1) {
                    client.getConnection().sendCommand("weather clear");
                    client.getConnection().sendCommand("gamerule advance_time false");
                    client.getConnection().sendCommand("time set 6000");
                } else if (phaseTicks >= READY_TICKS) {
                    next(Phase.RUNNING);
                    startSuite(client);
                }
            }
            case RUNNING -> {
                if (testDone) {
                    if (failure != null) {
                        fail(failure);
                    }
                    phase = Phase.DONE;
                    finished = true;
                    System.out.println("[Boombox GameTest] NeoForge harness passed");
                    // Architectury's dev transformer leaves non-daemon worker pools alive; halt cleanly
                    // instead of waiting for Minecraft's client shutdown watchdog.
                    Runtime.getRuntime().halt(0);
                } else if (phaseTicks > 6000) {
                    fail(new Exception("NeoForge GameTest suite timed out after " + phaseTicks + " ticks"));
                }
            }
            case DONE -> {
            }
        }
    }

    private static void startSuite(Minecraft client) {
        Thread worker = new Thread(() -> {
            try {
                NeoForgeGameTestDriver driver = new NeoForgeGameTestDriver(client);
                driver.waitTicks(10);
                BoomboxGameTestSuite.runAll(driver);
            } catch (Throwable throwable) {
                failure = throwable;
            } finally {
                testDone = true;
            }
        }, "Boombox GameTest");
        worker.setDaemon(true);
        worker.start();
    }

    private static void next(Phase target) {
        phase = target;
        phaseTicks = 0;
    }

    private static void fail(Throwable throwable) {
        if (finished) {
            return;
        }
        finished = true;
        failure = throwable;
        System.err.println("[Boombox GameTest] FAILED");
        throwable.printStackTrace(System.err);
        Runtime.getRuntime().halt(1);
    }
}
