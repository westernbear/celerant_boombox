package io.github.singlerr.boombox.fabric;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;

import com.mojang.blaze3d.platform.InputConstants;


import io.github.singlerr.boombox.CelerantBoombox;
import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.BoomboxCommands;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

public final class CelerantBoomboxFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CelerantBoombox.init();
        BoomboxClient.init(FabricLoader.getInstance().isModLoaded("celerant"));
        KeyMapping editorKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.celerant_boombox.editor",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_F6,
                KeyMapping.Category.MISC));
        BoomboxClient.setEditorKey(editorKey);
        ClientTickEvents.END_CLIENT_TICK.register(client -> BoomboxClient.tick());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                BoomboxCommands.register(dispatcher, new BoomboxCommands.Source<FabricClientCommandSource>() {
                    @Override
                    public LiteralArgumentBuilder<FabricClientCommandSource> literal(String name) {
                        return ClientCommands.literal(name);
                    }

                    @Override
                    public <T> RequiredArgumentBuilder<FabricClientCommandSource, T> argument(
                            String name, ArgumentType<T> type) {
                        return ClientCommands.argument(name, type);
                    }

                    @Override
                    public int feedback(FabricClientCommandSource source, String message) {
                        source.sendFeedback(Component.literal("[Boombox] " + message));
                        return 1;
                    }

                    @Override
                    public int error(FabricClientCommandSource source, String message) {
                        source.sendError(Component.literal("[Boombox] " + message));
                        return 0;
                    }
                }));
    }
}
