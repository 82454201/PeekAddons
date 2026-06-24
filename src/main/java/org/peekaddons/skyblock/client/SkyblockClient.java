package org.peekaddons.skyblock.client;

import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;

import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.gui.Keybinds;
import org.peekaddons.skyblock.client.gui.render.NVGPIPRenderer;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonManager;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;
import org.peekaddons.skyblock.client.dungeon.DungeonPlayer;
import org.peekaddons.skyblock.client.dungeon.DungeonState;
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
        PeekConfig.get();   // load config from disk (or create defaults)

        // Register the NanoVG picture-in-picture renderer so the dashboard can draw, then the keybind.
        PictureInPictureRendererRegistry.register(context -> new NVGPIPRenderer(context.bufferSource()));
        Keybinds.register();

        DUNGEON.register();

        // Debug listener — proves the state machine works and marks where the F7 waypoint
        // engine will hook in. Replace these log lines with waypoint set swaps later.
        DUNGEON.state().addListener(new DungeonState.Listener() {
            @Override
            public void onPhaseChanged(DungeonPhase previous, DungeonPhase current) {
                LOGGER.info("[phase] {} -> {}", previous, current);
                if (current == DungeonPhase.BOSS_ENTERED || current == DungeonPhase.BOSS_MAXOR) {
                    // TODO: entered F7 boss room — show the waypoint guide for the player's class.
                    LOGGER.info("[guide] boss room entered as {} — render waypoints here",
                            DUNGEON.state().localClass());
                }
                if (current.isTerminalPhase()) {
                    // TODO: Goldor terminal phase — show per-class terminal/device/lever waypoints.
                    LOGGER.info("[guide] terminal phase — render terminal waypoints for {}",
                            DUNGEON.state().localClass());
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
