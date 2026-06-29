package org.peekaddons.skyblock.client;

import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;

import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.command.Commands;
import org.peekaddons.skyblock.client.data.F7DataLoader;
import org.peekaddons.skyblock.client.gui.Keybinds;
import org.peekaddons.skyblock.client.gui.hud.Hud;
import org.peekaddons.skyblock.client.gui.hud.WaypointIconOverlay;
import org.peekaddons.skyblock.client.gui.render.NVGPIPRenderer;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonManager;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;
import org.peekaddons.skyblock.client.dungeon.DungeonPlayer;
import org.peekaddons.skyblock.client.dungeon.DungeonState;
import org.peekaddons.skyblock.client.waypoint.WaypointRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyblockClient implements ClientModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger("skyblock");

    private static final DungeonManager DUNGEON = new DungeonManager();

    /** Global access point for the live dungeon state (read by the future waypoint/HUD layer). */
    public static DungeonState dungeon() {
        return DUNGEON.state();
    }

    @Override
    public void onInitializeClient() {
        PeekConfig.get();       // load settings from disk (or create defaults)
        F7DataLoader.init();    // seed + load the per-class F7 data JSON files

        // Register the NanoVG picture-in-picture renderer so the dashboard can draw, then the keybind.
        PictureInPictureRendererRegistry.register(context -> new NVGPIPRenderer(context.bufferSource()));
        Keybinds.register();
        Commands.register();

        DUNGEON.register();

        // The F7 waypoint engine: reads the live dungeon state and draws in-world boss-room waypoints
        // (boxes, beams, distance labels) via the vanilla gizmo system each tick.
        new WaypointRenderer(DUNGEON.state()).register();

        // The HUD layer (e.g. the "EARLY ENTER 2" Goldor countdown), positioned via /pa hud.
        Hud.register();

        // World-anchored sprite icons for waypoints (e.g. the lava pools' "double jump" effect), drawn
        // as a 2D HUD overlay because the gizmo engine can't render textures.
        WaypointIconOverlay.register();

        // Debug listener — logs state transitions alongside the waypoint engine for troubleshooting.
        DUNGEON.state().addListener(new DungeonState.Listener() {
            @Override
            public void onPhaseChanged(DungeonPhase previous, DungeonPhase current) {
                LOGGER.info("[phase] {} -> {}", previous, current);
                if (current.isInBoss()) {
                    LOGGER.info("[guide] boss phase {} as {} — waypoints active",
                            current, DUNGEON.state().localClass());
                }
            }

            @Override
            public void onLocalClassResolved(DungeonClass dungeonClass) {
                LOGGER.info("[class] you are playing {}", dungeonClass.displayName());
            }

            @Override
            public void onPartyUpdated(List<DungeonPlayer> party) {
                LOGGER.info("[party] {}", party);
            }
        });

        LOGGER.info("peekaddons client initialized");
    }
}
