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
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.SkyblockClient;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.data.F7DataLoader;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.gui.DashboardScreen;
import org.peekaddons.skyblock.client.gui.HudEditorScreen;
import org.peekaddons.skyblock.client.gui.hud.GuideWidget;
import org.peekaddons.skyblock.client.gui.hud.TimerWidget;
import org.peekaddons.skyblock.client.parser.ScoreboardParser;
import org.peekaddons.skyblock.client.parser.TabListParser;
import org.peekaddons.skyblock.client.util.TextUtil;
import org.peekaddons.skyblock.client.waypoint.WaypointRenderer;

/**
 * Client-side chat commands, registered under both {@code /peekaddons} and the short alias {@code /pa}:
 * <ul>
 *   <li>bare — opens the dashboard (same as the {@code P} keybind);</li>
 *   <li>{@code savepos [name] [class]} — appends the player's current position to {@code coordinates.txt},
 *       in a form that pastes straight into {@link org.peekaddons.skyblock.client.waypoint.F7Waypoints}.
 *       The optional class tags which dungeon class the spot belongs to (e.g. a per-class terminal). This
 *       is how we collect the real F7 boss-room coordinates in-game to replace the placeholders.</li>
 *   <li>{@code hud} — opens the HUD editor to drag on-screen widgets (e.g. the Early Enter 2 countdown);</li>
 *   <li>{@code dump} — logs the raw scoreboard + tab list to the console for parser debugging;</li>
 *   <li>{@code dev} — testing toggle that draws every waypoint at once, anywhere (singleplayer preview).</li>
 * </ul>
 */
public final class Commands {

    /** Where saved coordinates are appended. Lives next to {@code peekaddons.json} in the config dir. */
    private static final Path COORDS_FILE =
            FabricLoader.getInstance().getConfigDir().resolve("coordinates.txt");

    /** Autocompletes the {@code class} argument with the five dungeon class names. */
    private static final SuggestionProvider<FabricClientCommandSource> CLASS_SUGGESTIONS = (ctx, builder) -> {
        for (DungeonClass dungeonClass : DungeonClass.values()) {
            if (dungeonClass.isKnown()) {
                builder.suggest(dungeonClass.displayName());
            }
        }
        return builder.buildFuture();
    };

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
                        .executes(ctx -> savePos(ctx, "waypoint", ""))
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .executes(ctx -> savePos(ctx, StringArgumentType.getString(ctx, "name"), ""))
                                .then(ClientCommands.argument("class", StringArgumentType.word())
                                        .suggests(CLASS_SUGGESTIONS)
                                        .executes(ctx -> savePos(ctx,
                                                StringArgumentType.getString(ctx, "name"),
                                                StringArgumentType.getString(ctx, "class"))))))
                .then(ClientCommands.literal("hud").executes(Commands::openHudEditor))
                .then(ClientCommands.literal("reload").executes(Commands::reload))
                .then(ClientCommands.literal("dump").executes(Commands::dump))
                .then(ClientCommands.literal("dev")
                        .executes(Commands::toggleDev)
                        .then(ClientCommands.literal("countdown").executes(Commands::devCountdown))
                        .then(ClientCommands.literal("guide").executes(Commands::devGuide))
                        .then(ClientCommands.argument("class", StringArgumentType.word())
                                .suggests(CLASS_SUGGESTIONS)
                                .executes(ctx -> toggleDevClass(ctx,
                                        StringArgumentType.getString(ctx, "class")))));
    }

    /** {@code /pa reload}: re-reads settings + the F7 data JSON files (auto-seeding any missing ones). */
    private static int reload(CommandContext<FabricClientCommandSource> context) {
        PeekConfig.reload();
        F7DataLoader.reload();
        int seeded = F7DataLoader.lastSeededCount();
        String message = "peekaddons: reloaded settings + F7 data."
                + (seeded > 0 ? " Auto-seeded " + seeded + " missing file(s)." : "");
        context.getSource().sendFeedback(Component.literal(message));
        return Command.SINGLE_SUCCESS;
    }

    /** {@code /pa dev countdown}: fires the "EARLY ENTER 2" Goldor countdown for testing in singleplayer. */
    private static int devCountdown(CommandContext<FabricClientCommandSource> context) {
        TimerWidget.startTest();
        context.getSource().sendFeedback(Component.literal("Showing a 10s 'EARLY ENTER 2' test countdown."));
        return Command.SINGLE_SUCCESS;
    }

    /** {@code /pa dev guide}: shows a test message on the Guide widget (cycles samples each run). */
    private static int devGuide(CommandContext<FabricClientCommandSource> context) {
        GuideWidget.showTest();
        context.getSource().sendFeedback(Component.literal("Showing a test Guide message (run again to cycle)."));
        return Command.SINGLE_SUCCESS;
    }

    /**
     * Dev/testing toggle: shows every waypoint (all classes, all phases, time windows ignored) anywhere,
     * bypassing the dungeon/floor gating, so the routes can be eyeballed in singleplayer. Pass a class
     * name ({@code /pa dev <class>}) to show just that class's routes, {@code /pa dev countdown} to fire
     * the Goldor "EARLY ENTER 2" countdown, or {@code /pa dev guide} to flash a sample Guide message.
     * Not meant for live runs — run it again to turn off.
     */
    private static int toggleDev(CommandContext<FabricClientCommandSource> context) {
        boolean on = WaypointRenderer.toggleDevPreview();
        context.getSource().sendFeedback(Component.literal(on
                ? "Dev waypoint preview ON — showing every waypoint (singleplayer testing)."
                : "Dev waypoint preview OFF."));
        return Command.SINGLE_SUCCESS;
    }

    /** {@code /pa dev <class>}: previews just one class's waypoints (or toggles it off if already shown). */
    private static int toggleDevClass(CommandContext<FabricClientCommandSource> context, String className) {
        DungeonClass resolved = DungeonClass.fromText(className);
        if (!resolved.isKnown()) {
            context.getSource().sendError(Component.literal(
                    "Unknown class '" + className + "'. Try: Archer, Berserk, Healer, Mage, Tank."));
            return 0;
        }
        boolean on = WaypointRenderer.toggleDevPreview(resolved);
        context.getSource().sendFeedback(Component.literal(on
                ? "Dev waypoint preview ON — showing " + resolved.displayName() + " waypoints only."
                : "Dev waypoint preview OFF."));
        return Command.SINGLE_SUCCESS;
    }

    private static int openDashboard(CommandContext<FabricClientCommandSource> context) {
        Minecraft client = context.getSource().getClient();
        // Defer to the next tick: the command runs while the chat screen is still closing, so setting
        // the screen now would be clobbered. By next tick client.screen is null and ours sticks.
        client.execute(() -> client.setScreen(new DashboardScreen()));
        return Command.SINGLE_SUCCESS;
    }

    /** {@code /pa hud}: opens the HUD editor to drag widgets (e.g. the Early Enter 2 countdown). */
    private static int openHudEditor(CommandContext<FabricClientCommandSource> context) {
        Minecraft client = context.getSource().getClient();
        client.execute(() -> client.setScreen(new HudEditorScreen()));
        return Command.SINGLE_SUCCESS;
    }

    /**
     * Logs the raw scoreboard sidebar and tab-list entries to the console, so the live Hypixel formats
     * can be checked against the parsers ({@code onSkyblock}/floor detection and the class regex).
     */
    private static int dump(CommandContext<FabricClientCommandSource> context) {
        FabricClientCommandSource source = context.getSource();

        SkyblockClient.LOGGER.info("===== /pa dump =====");
        SkyblockClient.LOGGER.info("[scoreboard] title='{}'  onSkyblock={}  floor={}",
                ScoreboardParser.title(), ScoreboardParser.onSkyblock(), ScoreboardParser.currentFloor());
        int i = 0;
        for (String line : ScoreboardParser.lines()) {
            SkyblockClient.LOGGER.info("[scoreboard] line[{}]='{}'", i++, line);
        }

        ClientPacketListener connection = source.getClient().getConnection();
        if (connection != null) {
            for (PlayerInfo info : connection.getOnlinePlayers()) {
                Component display = info.getTabListDisplayName();
                String shown = display != null ? TextUtil.clean(display) : "(no display name)";
                SkyblockClient.LOGGER.info("[tab] name='{}' display='{}'", info.getProfile().name(), shown);
            }
        }
        SkyblockClient.LOGGER.info("[parsed] localClass={}", TabListParser.localClass());

        source.sendFeedback(Component.literal("Dumped scoreboard + tab list to the game log/console."));
        return Command.SINGLE_SUCCESS;
    }

    private static int savePos(CommandContext<FabricClientCommandSource> context, String name, String className) {
        FabricClientCommandSource source = context.getSource();
        LocalPlayer player = source.getPlayer();
        if (player == null) {
            source.sendError(Component.literal("No player — join a world first."));
            return 0;
        }

        // Normalize the class to its canonical name when it matches one of the five (e.g. "mage" -> "Mage").
        String classTag = "";
        if (!className.isBlank()) {
            DungeonClass resolved = DungeonClass.fromText(className);
            classTag = "  class=" + (resolved.isKnown() ? resolved.displayName() : className);
        }

        BlockPos block = player.blockPosition();
        var pos = player.position();
        // Directly pasteable into the F7Waypoints coordinate tables, with the class tag plus exact pos +
        // facing as a comment for disambiguation when several blocks are close together.
        String line = String.format(
                "new BlockPos(%d, %d, %d),   // %s%s  exact=(%.2f, %.2f, %.2f)  facing yaw=%.1f pitch=%.1f%n",
                block.getX(), block.getY(), block.getZ(), name, classTag,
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
                "Saved '%s'%s at (%d, %d, %d) -> %s",
                name, classTag, block.getX(), block.getY(), block.getZ(), COORDS_FILE)));
        return Command.SINGLE_SUCCESS;
    }
}
