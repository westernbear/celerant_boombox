package io.github.singlerr.boombox.fabric.gametest;

import io.github.singlerr.boombox.gametest.BoomboxGameTestSuite;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

public final class CelerantBoomboxFabricClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        FabricGameTestDriver driver = new FabricGameTestDriver(context);
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(true).create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender(true, 1200);
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("time set 6000");
            connection.waitForClientboundPackets();
            context.waitFor(client -> client.player != null && client.level != null, 400);
            driver.waitTicks(10);
            BoomboxGameTestSuite.runAll(driver);
        } catch (Exception exception) {
            if (exception instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new RuntimeException("Celerant Boombox Fabric client GameTest failed", exception);
        }
        System.out.println("[Boombox GameTest] Fabric client GameTest passed");
        // Architectury's dev transformer leaves non-daemon worker pools alive; halt cleanly instead of
        // tripping Minecraft's 15s client shutdown watchdog after the world is already closed.
        Runtime.getRuntime().halt(0);
    }
}
