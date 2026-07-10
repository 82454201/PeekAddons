package org.peekaddons.skyblock.client.command

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionProvider
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.gui.dashboard.DashboardScreen
import org.peekaddons.skyblock.client.gui.hud.HudEditorScreen
import org.peekaddons.skyblock.client.gui.hud.widgets.GuideWidget
import org.peekaddons.skyblock.client.gui.hud.widgets.TimerWidget
import org.peekaddons.skyblock.client.parser.ScoreboardParser
import org.peekaddons.skyblock.client.parser.TabListParser
import org.peekaddons.skyblock.client.util.TextUtil
import org.peekaddons.skyblock.client.waypoint.render.WaypointRenderer
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.Locale

/**
 * Client-side chat commands, registered under both `/peekaddons` and the short alias `/pa`: bare opens the
 * dashboard; `savepos`, `reload`, `fullreload`, `hud`, `dump`, and `dev` (+ `dev countdown`/`guide`/`<class>`).
 */
object Commands {

    /** Where saved coordinates are appended. Lives next to `peekaddons.json` in the config dir. */
    private val COORDS_FILE: Path = FabricLoader.getInstance().configDir.resolve("coordinates.txt")

    /** Autocompletes the `class` argument with the five dungeon class names. */
    private val CLASS_SUGGESTIONS = SuggestionProvider<FabricClientCommandSource> { _, builder ->
        for (dungeonClass in DungeonClass.entries) {
            if (dungeonClass.isKnown()) builder.suggest(dungeonClass.displayName())
        }
        builder.buildFuture()
    }

    /** Registers the commands. Call once from the client initializer. */
    @JvmStatic
    fun register() {
        ClientCommandRegistrationCallback.EVENT.register(
            ClientCommandRegistrationCallback { dispatcher, _ ->
                dispatcher.register(root("peekaddons"))
                dispatcher.register(root("pa"))
            },
        )
    }

    /** Builds a fresh command tree for the given root name (brigadier builders aren't reusable). */
    private fun root(name: String): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommands.literal(name)
            .executes(::openDashboard)
            .then(
                ClientCommands.literal("savepos")
                    .executes { ctx -> savePos(ctx, "waypoint", "") }
                    .then(
                        ClientCommands.argument("name", StringArgumentType.word())
                            .executes { ctx -> savePos(ctx, StringArgumentType.getString(ctx, "name"), "") }
                            .then(
                                ClientCommands.argument("class", StringArgumentType.word())
                                    .suggests(CLASS_SUGGESTIONS)
                                    .executes { ctx ->
                                        savePos(
                                            ctx,
                                            StringArgumentType.getString(ctx, "name"),
                                            StringArgumentType.getString(ctx, "class"),
                                        )
                                    },
                            ),
                    ),
            )
            .then(ClientCommands.literal("hud").executes(::openHudEditor))
            .then(ClientCommands.literal("reload").executes(::reload))
            .then(ClientCommands.literal("fullreload").executes(::fullReload))
            .then(ClientCommands.literal("dump").executes(::dump))
            .then(
                ClientCommands.literal("dev")
                    .executes(::toggleDev)
                    .then(ClientCommands.literal("countdown").executes(::devCountdown))
                    .then(ClientCommands.literal("guide").executes(::devGuide))
                    .then(
                        ClientCommands.argument("class", StringArgumentType.word())
                            .suggests(CLASS_SUGGESTIONS)
                            .executes { ctx -> toggleDevClass(ctx, StringArgumentType.getString(ctx, "class")) },
                    ),
            )

    /** `/pa reload`: re-reads settings + the F7 data JSON files (auto-seeding any missing ones). */
    private fun reload(context: CommandContext<FabricClientCommandSource>): Int {
        PeekConfig.reload()
        JSONDataLoader.reload()
        val seeded = JSONDataLoader.lastSeededCount()
        val message = "peekaddons: reloaded settings + F7 data." +
            if (seeded > 0) " Auto-seeded $seeded missing file(s)." else ""
        context.source.sendFeedback(Component.literal(message))
        return Command.SINGLE_SUCCESS
    }

    /**
     * `/pa fullreload`: overwrites the runtime data copies from the defaults and reloads — unlike `/pa reload`,
     * which keeps your runtime edits.
     */
    private fun fullReload(context: CommandContext<FabricClientCommandSource>): Int {
        val copied = JSONDataLoader.forceReseedAll()
        PeekConfig.reload()
        context.source.sendFeedback(
            Component.literal("peekaddons: full reload — overwrote $copied data file(s) from defaults + reloaded."),
        )
        return Command.SINGLE_SUCCESS
    }

    /** `/pa dev countdown`: fires the "EARLY ENTER 2" Goldor countdown for testing in singleplayer. */
    private fun devCountdown(context: CommandContext<FabricClientCommandSource>): Int {
        TimerWidget.startTest()
        context.source.sendFeedback(Component.literal("Showing a 10s 'EARLY ENTER 2' test countdown."))
        return Command.SINGLE_SUCCESS
    }

    /** `/pa dev guide`: shows a test message on the Guide widget (cycles samples each run). */
    private fun devGuide(context: CommandContext<FabricClientCommandSource>): Int {
        GuideWidget.showTest()
        context.source.sendFeedback(Component.literal("Showing a test Guide message (run again to cycle)."))
        return Command.SINGLE_SUCCESS
    }

    /**
     * Dev/testing toggle: shows every waypoint (all classes/phases, time windows ignored) anywhere, bypassing
     * the dungeon/floor gating. Run again to turn off.
     */
    private fun toggleDev(context: CommandContext<FabricClientCommandSource>): Int {
        val on = WaypointRenderer.toggleDevPreview()
        context.source.sendFeedback(
            Component.literal(
                if (on) "Dev waypoint preview ON — showing every waypoint (singleplayer testing)."
                else "Dev waypoint preview OFF.",
            ),
        )
        return Command.SINGLE_SUCCESS
    }

    /** `/pa dev <class>`: previews just one class's waypoints (or toggles it off if already shown). */
    private fun toggleDevClass(context: CommandContext<FabricClientCommandSource>, className: String): Int {
        val resolved = DungeonClass.fromText(className)
        if (!resolved.isKnown()) {
            context.source.sendError(
                Component.literal("Unknown class '$className'. Try: Archer, Berserker, Healer, Mage, Tank."),
            )
            return 0
        }
        val on = WaypointRenderer.toggleDevPreview(resolved)
        context.source.sendFeedback(
            Component.literal(
                if (on) "Dev waypoint preview ON — showing ${resolved.displayName()} waypoints only."
                else "Dev waypoint preview OFF.",
            ),
        )
        return Command.SINGLE_SUCCESS
    }

    private fun openDashboard(context: CommandContext<FabricClientCommandSource>): Int {
        val client = context.source.client
        // Defer to the next tick: the command runs while the chat screen is still closing, so setting the
        // screen now would be clobbered. By next tick client.screen is null and ours sticks.
        client.execute { client.setScreen(DashboardScreen()) }
        return Command.SINGLE_SUCCESS
    }

    /** `/pa hud`: opens the HUD editor to drag widgets (e.g. the Early Enter 2 countdown). */
    private fun openHudEditor(context: CommandContext<FabricClientCommandSource>): Int {
        val client = context.source.client
        client.execute { client.setScreen(HudEditorScreen()) }
        return Command.SINGLE_SUCCESS
    }

    /** Logs the raw scoreboard sidebar and tab-list entries to the console, for checking the parsers. */
    private fun dump(context: CommandContext<FabricClientCommandSource>): Int {
        val source = context.source

        SkyblockClient.LOGGER.info("===== /pa dump =====")
        SkyblockClient.LOGGER.info(
            "[scoreboard] title='{}'  onSkyblock={}  floor={}",
            ScoreboardParser.title(), ScoreboardParser.onSkyblock(), ScoreboardParser.currentFloor(),
        )
        var i = 0
        for (line in ScoreboardParser.lines()) {
            SkyblockClient.LOGGER.info("[scoreboard] line[{}]='{}'", i++, line)
        }

        val connection = source.client.connection
        if (connection != null) {
            for (info in connection.onlinePlayers) {
                val display = info.tabListDisplayName
                val shown = if (display != null) TextUtil.clean(display) else "(no display name)"
                SkyblockClient.LOGGER.info("[tab] name='{}' display='{}'", info.profile.name(), shown)
            }
        }
        SkyblockClient.LOGGER.info("[parsed] localClass={}", TabListParser.localClass())

        source.sendFeedback(Component.literal("Dumped scoreboard + tab list to the game log/console."))
        return Command.SINGLE_SUCCESS
    }

    private fun savePos(context: CommandContext<FabricClientCommandSource>, name: String, className: String): Int {
        val source = context.source
        val player = source.player
        if (player == null) {
            source.sendError(Component.literal("No player — join a world first."))
            return 0
        }

        // Normalize the class to its canonical name when it matches one of the five (e.g. "mage" -> "Mage").
        var classTag = ""
        if (className.isNotBlank()) {
            val resolved = DungeonClass.fromText(className)
            classTag = "  class=" + if (resolved.isKnown()) resolved.displayName() else className
        }

        val block = player.blockPosition()
        val pos = player.position()
        // Directly pasteable into the WaypointBuilder coordinate tables, with the class tag plus exact pos +
        // facing as a comment for disambiguation when several blocks are close together.
        val line = String.format(
            Locale.ROOT,
            "new BlockPos(%d, %d, %d),   // %s%s  exact=(%.2f, %.2f, %.2f)  facing yaw=%.1f pitch=%.1f%n",
            block.x, block.y, block.z, name, classTag,
            pos.x, pos.y, pos.z, player.yRot, player.xRot,
        )

        try {
            Files.writeString(COORDS_FILE, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
        } catch (e: java.io.IOException) {
            SkyblockClient.LOGGER.warn("Failed to write {}", COORDS_FILE, e)
            source.sendError(Component.literal("Failed to save: ${e.message}"))
            return 0
        }

        source.sendFeedback(
            Component.literal(
                String.format(
                    Locale.ROOT, "Saved '%s'%s at (%d, %d, %d) -> %s",
                    name, classTag, block.x, block.y, block.z, COORDS_FILE,
                ),
            ),
        )
        return Command.SINGLE_SUCCESS
    }
}
