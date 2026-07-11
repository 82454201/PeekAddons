package org.peekaddons.skyblock.client.config

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.util.EnvPaths
import org.peekaddons.skyblock.client.util.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

/**
 * Shareable dashboard presets — what the dashboard's "Presets" category lists. A preset is one JSON file in
 * `config/peekaddons/presets/` capturing the whole Classes category (each class's enable, waypoint color,
 * per-boss toggles, and route toggles) plus a `title` and `author`, so a player's full setup can be passed
 * around as a single file. Each class block has exactly the shape of a persisted
 * `config/peekaddons/config/<class>_config.json`, so a preset can be assembled by pasting those files under
 * `classes` — or written in one go with `/pa preset export <title>`:
 *
 * ```jsonc
 * {
 *   "title": "EE2 speedrun",
 *   "author": "Steve",
 *   "classes": {
 *     "MAGE": { "enabled": true, "color": "AQUA", "hiddenPhases": [], "enabledRoutes": ["earlyEnter2"] }
 *   },
 *   "goldor": { "1": { "Terminal 3": "Healer", "Right lever": ["Archer"] } }
 * }
 * ```
 *
 * The optional `goldor` block (section order → objective label → class name or list) reassigns Goldor
 * terminal-phase objectives: applying rewrites the matching `classes` lists in goldor.json. Exports include
 * the current assignments automatically.
 *
 * Parsing is lenient because these files come from other players: names resolve case-insensitively through
 * the usual aliases, and anything unknown is skipped with a log warning rather than dropping the file.
 */
object Presets {

    private val LOGGER = LoggerFactory.getLogger("skyblock/presets")

    private val GSON = Gson()

    // Lazy so loading this class never touches the Fabric loader (headless dashboard preview).
    private val DIR: Path by lazy { EnvPaths.configDir().resolve("peekaddons").resolve("presets") }

    @Volatile private var presets: List<Preset>? = null

    /** One parsed preset file: a row in the dashboard list, applied onto the live config via [apply]. */
    class Preset {
        @JvmField var title: String? = null
        @JvmField var author: String? = null
        @JvmField var classes: Map<String, ClassEntry?> = emptyMap()

        /** Optional Goldor reassignments: section order → objective label → class name(s) (string or list). */
        @JvmField var goldor: Map<String, Map<String, JsonElement?>?>? = null

        /** The file this was read from — the list identity and the fallback title. Not part of the JSON. */
        @Transient @JvmField var fileName: String = ""

        /** The row title: the file's `title`, falling back to its file name. */
        fun displayTitle(): String {
            val t = title
            return if (t.isNullOrBlank()) fileName.removeSuffix(".json") else t.trim()
        }
    }

    /** One class's block inside a preset — [ClassConfig]'s persisted shape, but string-typed for leniency. */
    class ClassEntry {
        @JvmField var enabled = true
        @JvmField var color: String? = null
        @JvmField var hiddenPhases: List<String?>? = null

        @SerializedName(value = "enabledRoutes", alternate = ["enabledMechanics"])
        @JvmField var enabledRoutes: List<String?>? = null
    }

    /** The parsed presets, sorted by title. The first access scans the folder; [reload] re-scans. */
    @JvmStatic
    fun list(): List<Preset> = presets ?: reload()

    /** Re-scans the preset folder (creating it on first run), replacing [list]'s contents. */
    @JvmStatic
    fun reload(): List<Preset> {
        val loaded = ArrayList<Preset>()
        try {
            Files.createDirectories(DIR)
            val files = Files.list(DIR).use { stream ->
                stream.filter { it.fileName.toString().lowercase(Locale.ROOT).endsWith(".json") }.sorted().toList()
            }
            for (file in files) {
                val preset = read(file) ?: continue
                loaded.add(preset)
            }
        } catch (e: Exception) {
            LOGGER.warn("Failed to scan preset folder {}", DIR, e)
        }
        loaded.sortBy { it.displayTitle().lowercase(Locale.ROOT) }
        presets = loaded
        return loaded
    }

    /**
     * Applies `preset` onto the live config and saves: each class block replaces that class's dashboard
     * state wholesale. Classes the preset doesn't mention keep theirs, as does a color the block omits (or
     * misspells) — every other omitted field falls back to the preset defaults (all bosses shown, no routes).
     */
    @JvmStatic
    fun apply(preset: Preset) {
        val config = PeekConfig.get()
        for ((name, entry) in preset.classes) {
            if (entry == null) continue
            val dungeonClass = DungeonClass.fromText(name)
            if (!dungeonClass.isKnown()) {
                LOGGER.warn("Preset {}: unknown class '{}' skipped", preset.fileName, name)
                continue
            }
            val cfg = config.forClass(dungeonClass)
            cfg.enabled = entry.enabled
            val colorName = entry.color
            if (colorName != null) {
                val color = colorOf(colorName)
                if (color != null) cfg.color = color
                else LOGGER.warn("Preset {}: unknown color '{}' for {}, keeping the current one", preset.fileName, colorName, name)
            }
            cfg.hiddenPhases.clear()
            for (phaseName in entry.hiddenPhases.orEmpty()) {
                val phase = DungeonPhase.fromBossName(phaseName)
                if (phase != DungeonPhase.NONE) cfg.hiddenPhases.add(phase)
                else LOGGER.warn("Preset {}: unknown phase '{}' skipped", preset.fileName, phaseName)
            }
            val routes = ArrayList<String>()
            for (routeName in entry.enabledRoutes.orEmpty()) {
                val route = RouteData.resolveRoute(routeName)
                if (route != null) routes.add(route)
                else LOGGER.warn("Preset {}: unknown route '{}' skipped", preset.fileName, routeName)
            }
            cfg.replaceRoutes(routes)
        }
        applyGoldor(preset)
        config.save()
    }

    /** Applies a preset's optional `goldor` block by rewriting goldor.json's `classes` assignments. */
    private fun applyGoldor(preset: Preset) {
        val goldor = preset.goldor ?: return
        val changes = ArrayList<JSONDataLoader.GoldorAssignment>()
        for ((sectionKey, labels) in goldor) {
            val section = sectionKey.trim().toIntOrNull()
            if (section == null) {
                LOGGER.warn("Preset {}: non-numeric goldor section '{}' skipped", preset.fileName, sectionKey)
                continue
            }
            for ((label, value) in labels.orEmpty()) {
                val requested = classNames(value)
                val resolved = ArrayList<String>(requested.size)
                for (name in requested) {
                    val cls = DungeonClass.fromText(name)
                    if (cls.isKnown()) resolved.add(cls.displayName())
                    else LOGGER.warn("Preset {}: unknown class '{}' on goldor '{}'", preset.fileName, name, label)
                }
                // All names bogus: keep the file's assignment. An explicitly empty list still unassigns.
                if (requested.isNotEmpty() && resolved.isEmpty()) continue
                changes.add(JSONDataLoader.GoldorAssignment(section, null, label, resolved))
            }
        }
        if (changes.isNotEmpty()) JSONDataLoader.updateGoldorAssignments(changes)
    }

    /** The class names in a preset goldor value: a JSON array of strings, or a single string. */
    private fun classNames(value: JsonElement?): List<String> = when {
        value == null || value.isJsonNull -> emptyList()
        value.isJsonArray -> value.asJsonArray.mapNotNull { if (it.isJsonPrimitive) it.asString else null }
        value.isJsonPrimitive -> listOf(value.asString)
        else -> emptyList()
    }

    /**
     * Writes the current per-class dashboard state as a preset file `presets/<slug-of-title>.json` (a repeat
     * of the same title overwrites it) and re-scans. Returns the file written, or `null` on failure.
     */
    @JvmStatic
    fun export(title: String, author: String): Path? {
        val out = LinkedHashMap<String, Any>()
        out["title"] = title
        out["author"] = author
        val classes = LinkedHashMap<String, ClassConfig>()
        val config = PeekConfig.get()
        for (dungeonClass in DungeonClass.entries) {
            if (dungeonClass.isKnown()) classes[dungeonClass.name] = config.forClass(dungeonClass)
        }
        out["classes"] = classes
        val goldor = LinkedHashMap<String, LinkedHashMap<String, List<String>>>()
        for (objective in RouteData.goldorObjectives()) {
            val label = objective.label ?: continue
            goldor.getOrPut(objective.sectionOrder.toString()) { LinkedHashMap() }[label] =
                objective.classes.map { it.displayName() }
        }
        if (goldor.isNotEmpty()) out["goldor"] = goldor
        val file = DIR.resolve(slug(title) + ".json")
        try {
            Files.createDirectories(DIR)
            Files.newBufferedWriter(file).use { writer -> Json.PRETTY.toJson(out, writer) }
        } catch (e: Exception) {
            LOGGER.warn("Failed to write preset {}", file, e)
            return null
        }
        reload()
        return file
    }

    /** Parses one preset file, or `null` (with a log warning) when it's unreadable or malformed. */
    private fun read(file: Path): Preset? {
        try {
            Files.newBufferedReader(file).use { reader ->
                val preset = GSON.fromJson(reader, Preset::class.java)
                if (preset == null) {
                    LOGGER.warn("Preset {} is empty; skipped", file.fileName)
                    return null
                }
                preset.fileName = file.fileName.toString()
                return preset
            }
        } catch (e: Exception) {
            LOGGER.warn("Failed to parse preset {}; skipped", file.fileName, e)
            return null
        }
    }

    /** A [WaypointColor] by enum name or dashboard label, case-insensitive; `null` if unknown. */
    private fun colorOf(name: String): WaypointColor? {
        val norm = name.trim()
        return WaypointColor.entries.firstOrNull {
            it.name.equals(norm, ignoreCase = true) || it.label().equals(norm, ignoreCase = true)
        }
    }

    /** A filesystem-safe file stem from a preset title (`"EE2 Speedrun!"` → `"ee2-speedrun"`). */
    private fun slug(title: String): String {
        val s = title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')
        return s.ifEmpty { "preset" }
    }
}
