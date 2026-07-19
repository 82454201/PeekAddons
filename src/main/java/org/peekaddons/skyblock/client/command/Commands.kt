package org.peekaddons.skyblock.client.command

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionProvider
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.fabricmc.fabric.api.event.Event
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.config.Presets
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.peekaddons.skyblock.client.dungeon.Countdowns
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.gui.dashboard.DashboardScreen
import org.peekaddons.skyblock.client.gui.hud.HudEditorScreen
import org.peekaddons.skyblock.client.gui.hud.widgets.GuideWidget
import org.peekaddons.skyblock.client.parser.ScoreboardParser
import org.peekaddons.skyblock.client.parser.TabListParser
import org.peekaddons.skyblock.client.util.TextUtil
import org.peekaddons.skyblock.client.waypoint.build.DeathBarriers
import org.peekaddons.skyblock.client.waypoint.render.WaypointRenderer

/* Client-side chat commands */

object Commands {

    /* Autocompletes the `class` argument with the five dungeon class names. */
    private val CLASS_SUGGESTIONS = SuggestionProvider<FabricClientCommandSource> { _, builder ->
        for (dungeonClass in DungeonClass.entries) {
            if (dungeonClass.isKnown()) builder.suggest(dungeonClass.displayName())
        }
        builder.buildFuture()
    }

    /**
     * The registration phase for our commands, ordered AFTER the default phase. Brigadier merges
     * same-name literals and the LAST `.executes` set on a node wins, so registering after every
     * default-phase mod makes bare `/pa` ours even when another mod (e.g. SkyHanni) also registers
     * it. The other mod's own `/pa <sub>` children survive the merge, except those sharing our
     * subcommand names — ours win the same way.
     */
    private val LATE_PHASE = Identifier.parse("skyblock:late")

    /* Registers the commands. Call once from the client initializer. */
    @JvmStatic
    fun register() {
        ClientCommandRegistrationCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE_PHASE)
        ClientCommandRegistrationCallback.EVENT.register(
            LATE_PHASE,
            ClientCommandRegistrationCallback { dispatcher, _ ->
                dispatcher.register(root("peekaddons"))
                dispatcher.register(root("pa"))
            },
        )
    }

    private fun root(name: String): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommands.literal(name)
            .executes(::openDashboard)
            .then(ClientCommands.literal("hud").executes(::openHudEditor))
            .then(ClientCommands.literal("reload").executes(::reload))
            .then(ClientCommands.literal("fullreload").executes(::fullReload))
            .then(ClientCommands.literal("dump").executes(::dump))
            .then(
                ClientCommands.literal("preset")
                    .then(
                        ClientCommands.literal("export")
                            .then(
                                ClientCommands.argument("title", StringArgumentType.greedyString())
                                    .executes { ctx -> exportPreset(ctx, StringArgumentType.getString(ctx, "title")) },
                            ),
                    ),
            )
            .then(
                ClientCommands.literal("dev")
                    .executes(::toggleDev)
                    .then(ClientCommands.literal("countdown").executes(::devCountdown))
                    .then(ClientCommands.literal("guide").executes(::devGuide))
                    .then(ClientCommands.literal("deathbarrier").executes(::toggleDeathBarrier))
                    .then(
                        ClientCommands.argument("class", StringArgumentType.word())
                            .suggests(CLASS_SUGGESTIONS)
                            .executes { ctx -> toggleDevClass(ctx, StringArgumentType.getString(ctx, "class")) },
                    ),
            )

    private fun reload(context: CommandContext<FabricClientCommandSource>): Int {
        PeekConfig.reload()
        JSONDataLoader.reload()
        val seeded = JSONDataLoader.lastSeededCount()
        val message = "peekaddons: reloaded settings + F7 data." +
            if (seeded > 0) " Auto-seeded $seeded missing file(s)." else ""
        context.source.sendFeedback(Component.literal(message))
        return Command.SINGLE_SUCCESS
    }

    private fun fullReload(context: CommandContext<FabricClientCommandSource>): Int {
        val copied = JSONDataLoader.forceReseedAll()
        PeekConfig.reload()
        context.source.sendFeedback(
            Component.literal("peekaddons: full reload — overwrote $copied data file(s) from defaults + reloaded."),
        )
        return Command.SINGLE_SUCCESS
    }

    private fun exportPreset(context: CommandContext<FabricClientCommandSource>, title: String): Int {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            context.source.sendError(Component.literal("Give the preset a title: /pa preset export <title>"))
            return 0
        }
        val author = context.source.player?.gameProfile?.name() ?: "unknown"
        val file = Presets.export(trimmed, author)
        if (file == null) {
            context.source.sendError(Component.literal("Failed to write the preset (see the log)."))
            return 0
        }
        context.source.sendFeedback(
            Component.literal("Exported preset '$trimmed' to $file — share the file; others drop it into their presets folder."),
        )
        return Command.SINGLE_SUCCESS
    }
    /* DEV COMMANDS, NOT TO BE USED ON HYPIXEL! */
    private fun toggleDeathBarrier(context: CommandContext<FabricClientCommandSource>): Int {
        val shown = DeathBarriers.toggle()
        context.source.sendFeedback(
            Component.literal("peekaddons: death barrier boxes " + if (shown) "shown" else "hidden"),
        )
        return Command.SINGLE_SUCCESS
    }

    private fun devCountdown(context: CommandContext<FabricClientCommandSource>): Int {
        val started = Countdowns.startTest()
        context.source.sendFeedback(
            Component.literal("Started $started test countdown(s) from the route files."),
        )
        return Command.SINGLE_SUCCESS
    }
    private fun devGuide(context: CommandContext<FabricClientCommandSource>): Int {
        GuideWidget.showTest()
        context.source.sendFeedback(Component.literal("Showing a test Guide message (run again to cycle)."))
        return Command.SINGLE_SUCCESS
    }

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

    private fun openHudEditor(context: CommandContext<FabricClientCommandSource>): Int {
        val client = context.source.client
        client.execute { client.setScreen(HudEditorScreen()) }
        return Command.SINGLE_SUCCESS
    }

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
}
