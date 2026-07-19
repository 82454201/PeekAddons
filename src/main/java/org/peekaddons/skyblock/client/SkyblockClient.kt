package org.peekaddons.skyblock.client

import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry
import org.peekaddons.skyblock.client.chat.ChatDispatcher
import org.peekaddons.skyblock.client.command.Commands
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.peekaddons.skyblock.client.dungeon.Countdowns
import org.peekaddons.skyblock.client.dungeon.TickTimers
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonManager
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.dungeon.DungeonPlayer
import org.peekaddons.skyblock.client.dungeon.DungeonState
import org.peekaddons.skyblock.client.gui.dashboard.Keybinds
import org.peekaddons.skyblock.client.gui.hud.DeathZoneVignette
import org.peekaddons.skyblock.client.gui.hud.Hud
import org.peekaddons.skyblock.client.gui.render.NVGPIPRenderer
import org.peekaddons.skyblock.client.waypoint.render.WaypointIconOverlay
import org.peekaddons.skyblock.client.waypoint.render.WaypointRenderer
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object SkyblockClient : ClientModInitializer {

    @JvmField
    val LOGGER: Logger = LoggerFactory.getLogger("skyblock")

    private val DUNGEON = DungeonManager()

    /** Global access point for the live dungeon state (read by the waypoint/HUD layer). */
    @JvmStatic
    fun dungeon(): DungeonState = DUNGEON.state()

    override fun onInitializeClient() {
        // Data first: a brand-new class config seeds its enabled routes from the roster's defaultOn flags,
        // so the routes must be compiled before the config loads.
        JSONDataLoader.init() // seed + load the per-class F7 data JSON files
        PeekConfig.get() // load settings from disk (or create defaults)

        // Register the NanoVG picture-in-picture renderer so the dashboard can draw, then the keybind.
        PictureInPictureRendererRegistry.register { context -> NVGPIPRenderer(context.bufferSource()) }
        Keybinds.register()
        Commands.register()

        // Single chat pipeline: cleans each message once and fans it out in subscription order. The dungeon
        // state machine MUST subscribe first — the Goldor section tracker (subscribed by the waypoint
        // renderer below) keys off the phase the state machine sets from the very same chat line.
        ChatDispatcher.register()
        DUNGEON.register()

        // The F7 waypoint engine: reads the live dungeon state and draws in-world boss-room waypoints
        // (boxes, beams, distance labels) via the vanilla gizmo system each tick.
        WaypointRenderer(DUNGEON.state()).register()

        // Backend boss-ability tick timers (Odin's model) — chat-armed, per-server-tick, no widget.
        TickTimers.register()

        // Route-declared countdown widgets — started by run phases or watched blocks.
        Countdowns.register()

        // The HUD layer (e.g. the "EARLY ENTER 2" Goldor countdown), positioned via /pa hud.
        Hud.register()

        // Vanilla's world-border red vignette while inside a Goldor death barrier, layered like the real one.
        DeathZoneVignette.register()

        // World-anchored sprite icons for waypoints, drawn as a 2D HUD overlay (the gizmo engine can't
        // render textures).
        WaypointIconOverlay.register()

        // Debug listener — logs state transitions alongside the waypoint engine for troubleshooting.
        DUNGEON.state().addListener(object : DungeonState.Listener {
            override fun onPhaseChanged(previous: DungeonPhase, current: DungeonPhase) {
                LOGGER.info("[phase] {} -> {}", previous, current)
                if (current.isInBoss()) {
                    LOGGER.info("[guide] boss phase {} as {} — waypoints active", current, DUNGEON.state().localClass())
                }
            }

            override fun onLocalClassResolved(dungeonClass: DungeonClass) {
                LOGGER.info("[class] you are playing {}", dungeonClass.displayName())
            }

            override fun onPartyUpdated(party: List<DungeonPlayer>) {
                LOGGER.info("[party] {}", party)
            }
        })

        LOGGER.info("peekaddons client initialized")
    }
}
