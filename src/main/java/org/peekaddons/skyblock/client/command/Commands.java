package org.peekaddons.skyblock.client.command;

import com.mojang.brigadier.Command;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;

import net.minecraft.client.Minecraft;

import org.peekaddons.skyblock.client.gui.DashboardScreen;

/**
 * Client-side chat commands. {@code /peekaddons} (alias {@code /pa}) opens the dashboard — the same
 * screen as the {@code P} keybind, for when the key is unbound or conflicts with another mod.
 */
public final class Commands {

    private Commands() {
    }

    /** Registers the commands. Call once from the client initializer. */
    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommands.literal("peekaddons").executes(Commands::openDashboard));
            dispatcher.register(ClientCommands.literal("pa").executes(Commands::openDashboard));
        });
    }

    private static int openDashboard(com.mojang.brigadier.context.CommandContext<?> context) {
        Minecraft client = Minecraft.getInstance();
        // Defer to the next tick: the command runs while the chat screen is still closing, so setting
        // the screen now would be clobbered. By next tick client.screen is null and ours sticks.
        client.execute(() -> client.setScreen(new DashboardScreen()));
        return Command.SINGLE_SUCCESS;
    }
}
