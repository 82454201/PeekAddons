package org.peekaddons.skyblock.client.config

import com.google.gson.ExclusionStrategy
import com.google.gson.FieldAttributes
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.util.EnvPaths
import org.peekaddons.skyblock.client.util.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.EnumMap
import java.util.Locale

/*
 * Config from the dashboard, and how this handles the config data. Global settings persist in
 * `config/peekaddons.json`; each class's dashboard state (every toggle + customization) persists as its own
 * file next to the data files — `config/peekaddons/config/<class>_config.json`, e.g. `mage_config.json`.
 */
class PeekConfig {

    // --- persisted fields ---

    /* Master switch for the whole mod. */
    @JvmField var modEnabled = true

    /* Tracer lines (waypoint-to-waypoint chains + crosshair tracers): master switch. */
    @JvmField var tracersEnabled = true

    /* Tracer (waypoint-to-waypoint chain) line thickness, in gizmo stroke units. */
    @JvmField var tracerThickness = 1.5f

    /* Tracer line opacity, 0..1. */
    @JvmField var tracerAlpha = 1.0f

    /* Master switch for the flowing path ribbons (the chevron trails). */
    @JvmField var pathsEnabled = true

    /* Path chevron size (half-length in blocks). */
    @JvmField var arrowSize = 1.0f

    /* Path chevron flow speed, in blocks per second. */
    @JvmField var arrowSpeed = 2.0f

    /* Path chevron opacity, 0..1. */
    @JvmField var arrowAlpha = 1.0f

    /* Path chevron line thickness. */
    @JvmField var arrowThickness = 8.0f

    /* Path chevron spacing as a multiple of arrow size. */
    @JvmField var arrowSpacing = 1.6f

    /* Color of the Dungeon Breaker block highlights. */
    @JvmField var dbBlockColor: WaypointColor = WaypointColor.ORANGE

    /* Dungeon Breaker block highlights: master switch, box glow (fill opacity, 0..1), outline thickness. */
    @JvmField var dbBlocksEnabled = true
    @JvmField var dbBlockGlow = 0.20f
    @JvmField var dbBlockThickness = 2.0f

    /* Waypoint spot boxes: master switch, glow (fill opacity, 0..1), outline thickness. */
    @JvmField var spotsEnabled = true
    @JvmField var spotGlow = 0.20f
    @JvmField var spotThickness = 2.0f

    /* The Goldor death-barrier alert (HUD widget + screen vignette), under "Settings" → Death Barrier. */
    @JvmField var deathBarrier: DeathBarrierConfig = DeathBarrierConfig()

    /* Auto party-chat callout settings, shown under the "Callouts" dashboard category. */
    @JvmField var callouts: CalloutConfig = CalloutConfig()

    /* Positions of the movable HUD widgets, edited via `/pa hud`. */
    @JvmField var hud: HudConfig = HudConfig()

    /**
     * Per-class settings, keyed by [DungeonClass]. Persisted to the per-class files, NOT into
     * `peekaddons.json` ([MAIN_GSON] skips the field on write) — though an old single-file config still
     * deserializes its inline `classes` map, which is how it migrates to the per-class files on first save.
     */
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
            Files.newBufferedWriter(PATH).use { writer -> MAIN_GSON.toJson(this, writer) }
        } catch (e: Exception) {
            LOGGER.warn("Failed to write {}", PATH, e)
        }
        // Every class's dashboard state in its own file, e.g. config/peekaddons/config/mage_config.json.
        try {
            Files.createDirectories(CLASS_DIR)
            for ((dungeonClass, classConfig) in classes) {
                Files.newBufferedWriter(classFile(dungeonClass)).use { writer -> Json.PRETTY.toJson(classConfig, writer) }
            }
        } catch (e: Exception) {
            LOGGER.warn("Failed to write per-class configs to {}", CLASS_DIR, e)
        }
    }

    companion object {
        private val LOGGER = LoggerFactory.getLogger("skyblock/config")

        /** Writes `peekaddons.json` WITHOUT the per-class map — that lives in the per-class files. */
        private val MAIN_GSON: Gson = GsonBuilder().setPrettyPrinting()
            .addSerializationExclusionStrategy(object : ExclusionStrategy {
                override fun shouldSkipField(f: FieldAttributes): Boolean =
                    f.declaringClass == PeekConfig::class.java && f.name == "classes"

                override fun shouldSkipClass(clazz: Class<*>): Boolean = false
            })
            .create()

        // Lazy so loading this class never touches the Fabric loader (headless dashboard preview).
        private val PATH: Path by lazy { EnvPaths.configDir().resolve("peekaddons.json") }

        /** The per-class dashboard config folder, next to the data files: `config/peekaddons/config/`. */
        private val CLASS_DIR: Path by lazy { EnvPaths.configDir().resolve("peekaddons").resolve("config") }

        private fun classFile(dungeonClass: DungeonClass): Path =
            CLASS_DIR.resolve(dungeonClass.name.lowercase(Locale.ROOT) + "_config.json")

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
            val config = readMain()
            // Per-class dashboard state: each class's own file wins over anything the main file carried.
            for (dungeonClass in DungeonClass.entries) {
                if (!dungeonClass.isKnown()) continue
                val file = classFile(dungeonClass)
                if (Files.exists(file)) {
                    try {
                        Files.newBufferedReader(file).use { reader ->
                            val loaded = Json.PRETTY.fromJson(reader, ClassConfig::class.java)
                            if (loaded != null) config.classes[dungeonClass] = loaded
                        }
                    } catch (e: Exception) {
                        LOGGER.warn("Failed to read {}, keeping defaults", file, e)
                    }
                } else {
                    // First time this class gets a file: pre-enable the default-on routes, once. From then
                    // on the file lists exactly what's enabled — future routes start off until toggled.
                    val fresh = config.forClass(dungeonClass)
                    for (route in RouteData.routes()) {
                        if (route.defaultOn) fresh.setRouteEnabled(route.id, true)
                    }
                }
            }
            // Seeds any missing per-class file (creating the config/ folder on first run) and migrates an
            // old single-file config's inline classes out of peekaddons.json.
            config.save()
            return config
        }

        /* The global settings from `peekaddons.json`, or fresh defaults. */
        private fun readMain(): PeekConfig {
            if (Files.exists(PATH)) {
                try {
                    Files.newBufferedReader(PATH).use { reader ->
                        val loaded = Json.PRETTY.fromJson(reader, PeekConfig::class.java)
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
            return PeekConfig()
        }
    }
}
