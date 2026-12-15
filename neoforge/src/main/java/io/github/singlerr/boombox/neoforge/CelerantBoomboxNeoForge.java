package io.github.singlerr.boombox.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;


import io.github.singlerr.boombox.CelerantBoombox;
import io.github.singlerr.boombox.client.BoomboxClient;
import io.github.singlerr.boombox.client.BoomboxCommands;
import net.minecraft.client.KeyMapping;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(CelerantBoombox.MOD_ID)
public final class CelerantBoomboxNeoForge {
    public CelerantBoomboxNeoForge(IEventBus modEventBus) {
        if (!FMLEnvironment.getDist().isClient()) {
            return;
        }
        CelerantBoombox.init();
        BoomboxClient.init(ModList.get().isLoaded("celerant"));
        modEventBus.addListener(CelerantBoomboxNeoForge::onRegisterKeyMappings);
        NeoForge.EVENT_BUS.addListener(CelerantBoomboxNeoForge::onClientTick);
        NeoForge.EVENT_BUS.addListener(CelerantBoomboxNeoForge::onRegisterCommands);
    }

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        KeyMapping editorKey = new KeyMapping(
                "key.celerant_boombox.editor",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_F6,
                KeyMapping.Category.MISC);
        event.register(editorKey);
        BoomboxClient.setEditorKey(editorKey);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        BoomboxClient.tick();
    }

    private static void onRegisterCommands(RegisterClientCommandsEvent event) {
        BoomboxCommands.register(event.getDispatcher(), new BoomboxCommands.Source<CommandSourceStack>() {
            @Override
            public LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
                return Commands.literal(name);
            }

            @Override
            public <T> RequiredArgumentBuilder<CommandSourceStack, T> argument(String name, ArgumentType<T> type) {
                return Commands.argument(name, type);
            }

            @Override
            public int feedback(CommandSourceStack source, String message) {
                source.sendSuccess(() -> Component.literal("[Boombox] " + message), false);
                return 1;
            }

            @Override
            public int error(CommandSourceStack source, String message) {
                source.sendFailure(Component.literal("[Boombox] " + message));
                return 0;
            }
        });
    }
}
