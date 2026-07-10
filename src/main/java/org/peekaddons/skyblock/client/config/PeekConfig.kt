package org.peekaddons.skyblock.client.config

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.util.EnvPaths
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.EnumMap

/** Config from the dashboard, and how this handles the config data. */
class PeekConfig {

    // --- persisted fields ---

    /** Master switch for the whole mod. */
    @JvmField var modEnabled = true

    /** Tracer (waypoint-to-waypoint chain) line thickness, in gizmo stroke units. */
    @JvmField var tracerThickness = 1.5f

    /** Tracer line opacity, 0..1. */
    @JvmField var tracerAlpha = 1.0f

    /** Path chevron size (half-length in blocks). */
    @JvmField var arrowSize = 1.0f

    /** Path chevron flow speed, in blocks per second. */
    @JvmField var arrowSpeed = 2.0f

    /** Path chevron opacity, 0..1. */
    @JvmField var arrowAlpha = 1.0f

    /** Path chevron line thickness. */
    @JvmField var arrowThickness = 8.0f

    /** Path chevron spacing as a multiple of arrow size. */
    @JvmField var arrowSpacing = 1.6f

    /** Color of the Dungeon Breaker block highlights. */
    @JvmField var dbBlockColor: WaypointColor = WaypointColor.ORANGE

    /** Auto party-chat callout settings, shown under the "Callouts" dashboard category. */
    @JvmField var callouts: CalloutConfig = CalloutConfig()

    /** Positions of the movable HUD widgets, edited via `/pa hud`. */
    @JvmField var hud: HudConfig = HudConfig()

    /** Per-class settings, keyed by [DungeonClass]. */
    @JvmField var classes: MutableMap<DungeonClass, ClassConfig> = EnumMap(DungeonClass::class.java)

    /**
     * Shared fallback returned for [DungeonClass.UNKNOWN] (class not resolved yet), so querying it never
     * seeds a bogus persisted entry. Transient: Gson skips it.
     */
    @Transient
    private val unknownClass = ClassConfig(WaypointColor.WHITE)

    /** Returns the config for a class, creating a sensible default the first time it's accessed. */
    fun forClass(dungeonClass: DungeonClass): ClassConfig =
        if (dungeonClass == DungeonClass.UNKNOWN) unknownClass
        else classes.getOrPut(dungeonClass) { ClassConfig(defaultColor(dungeonClass)) }

    fun save() {
        try {
            Files.createDirectories(PATH.parent)
            Files.newBufferedWriter(PATH).use { writer -> GSON.toJson(this, writer) }
        } catch (e: Exception) {
            LOGGER.warn("Failed to write {}", PATH, e)
        }
    }

    companion object {
        private val LOGGER = LoggerFactory.getLogger("skyblock/config")
        private val GSON: Gson = GsonBuilder().setPrettyPrinting().create()

        // Lazy so loading this class never touches the Fabric loader (headless dashboard preview).
        private val PATH: Path by lazy { EnvPaths.configDir().resolve("peekaddons.json") }

        private var instance: PeekConfig? = null

        @JvmStatic
        fun get(): PeekConfig = instance ?: load().also { instance = it }

        /** Reloads settings from disk, replacing the in-memory instance (used by `/pa reload`). */
        @JvmStatic
        fun reload() {
            instance = load()
        }

        private fun defaultColor(dungeonClass: DungeonClass): WaypointColor = when (dungeonClass) {
            DungeonClass.ARCHER -> WaypointColor.GREEN
            DungeonClass.BERSERKER -> WaypointColor.RED
            DungeonClass.HEALER -> WaypointColor.YELLOW
            DungeonClass.MAGE -> WaypointColor.AQUA
            DungeonClass.TANK -> WaypointColor.PURPLE
            else -> WaypointColor.WHITE
        }

        private fun load(): PeekConfig {
            if (Files.exists(PATH)) {
                try {
                    Files.newBufferedReader(PATH).use { reader ->
                        val loaded = GSON.fromJson(reader, PeekConfig::class.java)
                        if (loaded != null) {
                            // Drop the UNKNOWN entry older builds persisted (forClass used to seed it).
                            loaded.classes.remove(DungeonClass.UNKNOWN)
                            return loaded
                        }
                    }
                } catch (e: Exception) {
                    LOGGER.warn("Failed to read {}, using defaults", PATH, e)
                }
            }
            val fresh = PeekConfig()
            fresh.save()
            return fresh
        }
    }
}
