package org.peekaddons.skyblock.client.command;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.SkyblockClient;
import org.peekaddons.skyblock.client.gui.DashboardScreen;

/**
 * Client-side chat commands, registered under both {@code /peekaddons} and the short alias {@code /pa}:
 * <ul>
 *   <li>bare — opens the dashboard (same as the {@code P} keybind);</li>
 *   <li>{@code savepos [name]} — appends the player's current position to {@code coordinates.txt}, in a
 *       form that pastes straight into {@link org.peekaddons.skyblock.client.waypoint.F7Waypoints}. This
 *       is how we collect the real F7 boss-room coordinates in-game to replace the placeholders.</li>
 * </ul>
 */
public final class Commands {

    /** Where saved coordinates are appended. Lives next to {@code peekaddons.json} in the config dir. */
    private static final Path COORDS_FILE =
            FabricLoader.getInstance().getConfigDir().resolve("coordinates.txt");

    private Commands() {
    }

    /** Registers the commands. Call once from the client initializer. */
    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(root("peekaddons"));
            dispatcher.register(root("pa"));
        });
    }

    /** Builds a fresh command tree for the given root name (brigadier builders aren't reusable). */
    private static LiteralArgumentBuilder<FabricClientCommandSource> root(String name) {
        return ClientCommands.literal(name)
                .executes(Commands::openDashboard)
                .then(ClientCommands.literal("savepos")
                        .executes(ctx -> savePos(ctx, "waypoint"))
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                .executes(ctx -> savePos(ctx, StringArgumentType.getString(ctx, "name")))));
    }

    private static int openDashboard(CommandContext<FabricClientCommandSource> context) {
        Minecraft client = context.getSource().getClient();
        // Defer to the next tick: the command runs while the chat screen is still closing, so setting
        // the screen now would be clobbered. By next tick client.screen is null and ours sticks.
        client.execute(() -> client.setScreen(new DashboardScreen()));
        return Command.SINGLE_SUCCESS;
    }

    private static int savePos(CommandContext<FabricClientCommandSource> context, String name) {
        FabricClientCommandSource source = context.getSource();
        LocalPlayer player = source.getPlayer();
        if (player == null) {
            source.sendError(Component.literal("No player — join a world first."));
            return 0;
        }

        BlockPos block = player.blockPosition();
        var pos = player.position();
        // Directly pasteable into the F7Waypoints coordinate tables, with the exact pos + facing as a
        // comment for disambiguation when several blocks are close together.
        String line = String.format(
                "new BlockPos(%d, %d, %d),   // %s  exact=(%.2f, %.2f, %.2f)  facing yaw=%.1f pitch=%.1f%n",
                block.getX(), block.getY(), block.getZ(), name,
                pos.x, pos.y, pos.z, player.getYRot(), player.getXRot());

        try {
            Files.writeString(COORDS_FILE, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            SkyblockClient.LOGGER.warn("Failed to write {}", COORDS_FILE, e);
            source.sendError(Component.literal("Failed to save: " + e.getMessage()));
            return 0;
        }

        source.sendFeedback(Component.literal(String.format(
                "Saved '%s' at (%d, %d, %d) -> %s",
                name, block.getX(), block.getY(), block.getZ(), COORDS_FILE)));
        return Command.SINGLE_SUCCESS;
    }
}
