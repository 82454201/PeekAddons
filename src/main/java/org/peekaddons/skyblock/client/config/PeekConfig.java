package org.peekaddons.skyblock.client.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;

import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Root configuration, persisted as {@code config/peekaddons.json}. Holds global options plus a
 * per-class {@link ClassConfig}. A single instance is kept in memory ({@link #get()}); call
 * {@link #save()} after any mutation from the dashboard.
 */
public final class PeekConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger("skyblock/config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH =
            FabricLoader.getInstance().getConfigDir().resolve("peekaddons.json");

    private static PeekConfig instance;

    // --- persisted fields ---

    /** Master switch for the whole mod. */
    public boolean modEnabled = true;

    /** Tracer (waypoint-to-waypoint chain) line thickness, in gizmo stroke units. Set under "Settings". */
    public float tracerThickness = 1.5f;

    /** Tracer line opacity, 0..1. Set under "Settings". */
    public float tracerAlpha = 1.0f;

    /** Path chevron size (half-length in blocks). Set under "Settings". */
    public float arrowSize = 1.0f;

    /** Path chevron flow speed, in blocks per second. Set under "Settings". */
    public float arrowSpeed = 2.0f;

    /** Path chevron opacity, 0..1. Set under "Settings" (the "Visibility" slider). */
    public float arrowAlpha = 1.0f;

    /** Path chevron line thickness. Set under "Settings". */
    public float arrowThickness = 8.0f;

    /** Path chevron spacing as a multiple of arrow size — larger spreads arrows out so they don't stack. Set under "Settings". */
    public float arrowSpacing = 1.6f;

    /** Color of the Dungeon Breaker block highlights. Set under "Settings". */
    public WaypointColor dbBlockColor = WaypointColor.ORANGE;

    /** Party-wide settings (how shared work is divided), shown under the "Party" dashboard category. */
    public PartyConfig party = new PartyConfig();

    /** Positions of the movable HUD widgets, edited via {@code /pa hud}. */
    public HudConfig hud = new HudConfig();

    /** Per-class settings, keyed by {@link DungeonClass}. */
    public Map<DungeonClass, ClassConfig> classes = new EnumMap<>(DungeonClass.class);

    public static PeekConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    /** Reloads settings from disk, replacing the in-memory instance (used by {@code /pa reload}). */
    public static void reload() {
        instance = load();
    }

    /** Returns the config for a class, creating a sensible default the first time it's accessed. */
    public ClassConfig forClass(DungeonClass dungeonClass) {
        return classes.computeIfAbsent(dungeonClass,
                cls -> new ClassConfig(defaultColor(cls)));
    }

    private static WaypointColor defaultColor(DungeonClass dungeonClass) {
        return switch (dungeonClass) {
            case ARCHER -> WaypointColor.GREEN;
            case BERSERK -> WaypointColor.RED;
            case HEALER -> WaypointColor.YELLOW;
            case MAGE -> WaypointColor.AQUA;
            case TANK -> WaypointColor.PURPLE;
            default -> WaypointColor.WHITE;
        };
    }

    // --- persistence ---

    private static PeekConfig load() {
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                PeekConfig loaded = GSON.fromJson(reader, PeekConfig.class);
                if (loaded != null) {
                    if (loaded.classes == null) {
                        loaded.classes = new EnumMap<>(DungeonClass.class);
                    }
                    if (loaded.party == null) {
                        loaded.party = new PartyConfig();
                    }
                    if (loaded.hud == null) {
                        loaded.hud = new HudConfig();
                    }
                    if (loaded.dbBlockColor == null) {
                        loaded.dbBlockColor = WaypointColor.ORANGE;
                    }
                    return loaded;
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Failed to read {}, using defaults", PATH, e);
            }
        }
        PeekConfig fresh = new PeekConfig();
        fresh.save();
        return fresh;
    }

    public void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to write {}", PATH, e);
        }
    }
}
