package org.peekaddons.skyblock.client.data

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import org.peekaddons.skyblock.client.dungeon.Countdowns
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.gui.dashboard.Theme
import org.peekaddons.skyblock.client.util.EnvPaths
import org.peekaddons.skyblock.client.util.Json
import org.peekaddons.skyblock.client.waypoint.marker.Marker
import org.slf4j.LoggerFactory
import java.lang.reflect.Type
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.EnumMap

private val LOGGER = LoggerFactory.getLogger("skyblock/data")

private const val RESOURCE_BASE = "/assets/skyblock/data/"

// Live project-tree location of the bundled defaults (dev only — resolved relative to the game dir).
private const val SOURCE_BASE = "src/main/resources/assets/skyblock/data/"

/**
 * Loads the F7 boss data from per-class JSON files: seeds missing files from the bundled defaults, parses
 * them into the [JSONData] POJOs (via the custom deserializers below), and hands them to [RouteData.compile]
 * to be converted into render-ready runtime types. Also owns the guide/partychat message files and their
 * lookups (trigger/timed messages as styled [Component]s).
 *
 * Each class's file lives in `config/peekaddons/<class>.json`, seeded on first run from the bundled default at
 * `assets/skyblock/data/<class>.json`. [reload] re-reads them live (wired to `/pa reload`).
 */
object JSONDataLoader {

    private val GSON: Gson = GsonBuilder()
        .registerTypeAdapter(JSONData.ClassData::class.java, ClassDataDeserializer())
        .registerTypeAdapter(JSONData.PhaseData::class.java, PhaseDataDeserializer())
        .registerTypeAdapter(RoutesData.RouteDef::class.java, RouteDefDeserializer())
        .create()

    // Lazy so loading this class never touches the Fabric loader (headless dashboard preview).
    private val DIR: Path by lazy { EnvPaths.configDir().resolve("peekaddons") }

    /** The per-class data files (filename = lowercased class name). */
    private val FILES: Map<DungeonClass, String> = mapOf(
        DungeonClass.ARCHER to "archer.json",
        DungeonClass.BERSERKER to "berserker.json",
        DungeonClass.HEALER to "healer.json",
        DungeonClass.MAGE to "mage.json",
        DungeonClass.TANK to "tank.json",
    )

    private const val GUIDE_FILE = "guide.json"
    @Volatile private var guideData = GuideData()

    private const val PARTYCHAT_FILE = "partychat.json"
    @Volatile private var partyChat = PartyChatCallouts()

    private const val THEME_FILE = "theme.json"

    private const val ROUTES_FILE = "routes.json"

    private const val NICKS_FILE = "nicks.json"

    private const val COUNTDOWNS_FILE = "countdowns.json"

    private const val GOLDOR_FILE = "goldor.json"

    private var seededThisReload = 0

    /** Seeds (first run) and loads every class file. Call once at startup. */
    @JvmStatic
    fun init() = reload()

    /** Re-reads every class + guide + partychat file, auto-seeding any that's missing from its bundled default. */
    @JvmStatic
    fun reload() {
        seededThisReload = 0
        // Guide + partychat first: compiling the class routes resolves trigger/callout messages through them.
        guideData = load(GUIDE_FILE, GuideData::class.java) { GuideData() }
        partyChat = load(PARTYCHAT_FILE, PartyChatCallouts::class.java) { PartyChatCallouts() }
        // Decorated player nicks (name tag + tab list), independent of the route data below.
        Nicks.compile(load(NICKS_FILE, NicksData::class.java) { NicksData() })
        // Dashboard skin: colors + layout metrics, applied onto the built-in defaults.
        Theme.apply(load(THEME_FILE, ThemeData::class.java) { ThemeData() })
        // HUD countdown widgets — before the routes/classes below, whose db-blocks resolve countdown names.
        Countdowns.compile(load(COUNTDOWNS_FILE, CountdownsData::class.java) { CountdownsData() })
        // Route assignments: which classes run each route, and in which boss phases it shows.
        RouteData.compileRoutes(load(ROUTES_FILE, RoutesData::class.java) { RoutesData() })
        // Goldor terminal-phase objectives: terminals/devices/levers assigned to classes per section.
        RouteData.compileGoldor(load(GOLDOR_FILE, GoldorData::class.java) { GoldorData() })
        val loaded = EnumMap<DungeonClass, JSONData.ClassData>(DungeonClass::class.java)
        for ((cls, file) in FILES) {
            loaded[cls] = load(file, JSONData.ClassData::class.java) { JSONData.ClassData() }
        }
        RouteData.compile(loaded)
        LOGGER.info(
            "Loaded F7 data ({} classes) + guide texts from {} ({} file(s) auto-seeded)",
            loaded.size, DIR, seededThisReload,
        )
    }

    /** How many config files were auto-seeded from defaults during the most recent [reload]. */
    @JvmStatic
    fun lastSeededCount(): Int = seededThisReload

    /**
     * Dev: force-overwrites every runtime config copy from the defaults, then [reload]s. Source is the live
     * project tree (so un-built source edits land in a dev run), falling back to the jar-bundled resource on a
     * real install. Wired to `/pa fullreload`. Returns the number of files overwritten.
     */
    @JvmStatic
    fun forceReseedAll(): Int {
        val files = ArrayList(FILES.values)
        files.add(GUIDE_FILE)
        files.add(PARTYCHAT_FILE)
        files.add(THEME_FILE)
        files.add(ROUTES_FILE)
        files.add(COUNTDOWNS_FILE)
        files.add(GOLDOR_FILE)
        var copied = 0
        for (fileName in files) {
            if (forceReseed(fileName)) copied++
        }
        reload()
        return copied
    }

    private fun forceReseed(fileName: String): Boolean {
        try {
            Files.createDirectories(DIR)
            val dest = DIR.resolve(fileName)
            val source = FabricLoader.getInstance().gameDir.resolve("../$SOURCE_BASE$fileName").normalize()
            if (Files.exists(source)) {
                Files.copy(source, dest, StandardCopyOption.REPLACE_EXISTING)
                LOGGER.info("fullreload: overwrote {} from source tree {}", fileName, source)
                return true
            }
            JSONDataLoader::class.java.getResourceAsStream("$RESOURCE_BASE$fileName").use { stream ->
                if (stream != null) {
                    Files.copy(stream, dest, StandardCopyOption.REPLACE_EXISTING)
                    LOGGER.info("fullreload: overwrote {} from bundled resource", fileName)
                    return true
                }
                LOGGER.warn("fullreload: no source-tree or bundled resource for {}", fileName)
            }
        } catch (e: Exception) {
            LOGGER.warn("fullreload: failed to overwrite {}", fileName, e)
        }
        return false
    }

    /** One goldor.json reassignment: the objective to match and the new `classes` list to write. */
    class GoldorAssignment(
        @JvmField val section: Int,
        /** Which objective list to search — `"terminals"`/`"devices"`/`"levers"` — or `null` for all three. */
        @JvmField val kind: String?,
        @JvmField val label: String,
        @JvmField val classes: List<String>,
    )

    private val OBJECTIVE_KEYS = arrayOf("terminals", "devices", "levers")

    /**
     * Rewrites `classes` lists inside the runtime goldor.json — surgically: every other field and the key
     * order survive (the file is re-pretty-printed) — then [reload]s so the new assignments take effect
     * everywhere. Used by the dashboard Goldor panel's edit mode and by presets' `goldor` blocks. Objectives
     * match by section + label, case-insensitive (`kind` narrows the search to one list); an unmatched
     * change warns and is skipped. Returns how many objectives were rewritten.
     */
    @JvmStatic
    fun updateGoldorAssignments(changes: List<GoldorAssignment>): Int {
        if (changes.isEmpty()) return 0
        var applied = 0
        try {
            Files.createDirectories(DIR)
            val file = DIR.resolve(GOLDOR_FILE)
            if (!Files.exists(file)) seed(GOLDOR_FILE, file)
            if (!Files.exists(file)) return 0
            val root = Files.newBufferedReader(file).use { reader -> JsonParser.parseReader(reader) }
            val sections = (root as? JsonObject)?.getAsJsonObject("sections")
            if (sections == null) {
                LOGGER.warn("goldor.json has no sections object; nothing reassigned")
                return 0
            }
            for (change in changes) {
                if (rewriteAssignment(sections, change)) applied++
                else LOGGER.warn("goldor.json: no objective '{}' in section {} to reassign", change.label, change.section)
            }
            if (applied > 0) {
                Files.newBufferedWriter(file).use { writer -> Json.PRETTY.toJson(root, writer) }
                reload()
            }
        } catch (e: Exception) {
            LOGGER.warn("Failed to update goldor.json assignments", e)
        }
        return applied
    }

    /** Writes one [GoldorAssignment] into the parsed `sections` tree. Returns whether anything matched. */
    private fun rewriteAssignment(sections: JsonObject, change: GoldorAssignment): Boolean {
        var matched = false
        for ((sectionKey, sectionValue) in sections.entrySet()) {
            if (sectionKey.trim().toIntOrNull() != change.section || sectionValue !is JsonObject) continue
            for (listKey in OBJECTIVE_KEYS) {
                if (change.kind != null && change.kind != listKey) continue
                val list = sectionValue.getAsJsonArray(listKey) ?: continue
                for (element in list) {
                    val objective = element as? JsonObject ?: continue
                    val label = objective.get("label")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
                    if (!label.trim().equals(change.label.trim(), ignoreCase = true)) continue
                    val names = JsonArray()
                    for (name in change.classes) names.add(name)
                    objective.add("classes", names)
                    matched = true
                }
            }
        }
        return matched
    }

    /** The loaded Guide widget text content. */
    @JvmStatic
    fun guide(): GuideData = guideData

    /** A trigger message (`guide.json` `triggerMessages`) as a Component, or `fallback`. */
    @JvmStatic
    fun triggerMessage(key: String, fallback: String): Component = lookup(guideData.triggerMessages, key, fallback)

    /** A timed message (`guide.json` `timedMessages`) as a Component, or `fallback`. */
    @JvmStatic
    fun timedMessage(key: String, fallback: String): Component = lookup(guideData.timedMessages, key, fallback)

    private fun lookup(messages: Map<String, List<JSONData.PartData>>, key: String, fallback: String): Component {
        val parts = messages[key]
        return if (parts != null) component(parts) else Component.literal(fallback)
    }

    /** Loads `fileName` (seeding it from the bundled default if missing), or returns `fallback`. */
    private fun <T> load(fileName: String, type: Class<T>, fallback: () -> T): T {
        try {
            Files.createDirectories(DIR)
            val file = DIR.resolve(fileName)
            if (!Files.exists(file)) {
                seed(fileName, file)
            }
            if (Files.exists(file)) {
                Files.newBufferedReader(file).use { reader ->
                    val data = GSON.fromJson(reader, type)
                    if (data != null) return data
                }
            }
        } catch (e: Exception) {
            LOGGER.warn("Failed to load data file {}, using default", fileName, e)
        }
        return fallback()
    }

    /** Copies the bundled default for `fileName` to `dest` (no-op if the resource is missing). */
    private fun seed(fileName: String, dest: Path) {
        JSONDataLoader::class.java.getResourceAsStream("$RESOURCE_BASE$fileName").use { stream ->
            if (stream != null) {
                Files.copy(stream, dest)
                seededThisReload++
                LOGGER.info("Auto-seeded {} from its bundled default", fileName)
            } else {
                LOGGER.warn("No bundled default resource for {}", fileName)
            }
        }
    }

    // --- message converters (used by RouteData at compile time) ---------------------------------

    /** A [Marker.Trigger] from its POJO, or `null`. The message comes from the `guide` key, else inline `parts`. */
    @JvmStatic
    fun trigger(data: JSONData.TriggerData?): Marker.Trigger? {
        if (data == null) return null
        val guide = data.guide
        val message = if (guide != null) triggerMessage(guide, guide) else component(data.parts)
        return Marker.Trigger(message, calloutText(data))
    }

    /**
     * The default `/pc` text a trigger sends, or `null` — the trigger's `partyChat` key resolved via
     * `partychat.json`. A key with no `partychat.json` entry is dropped (warned once per reload), so a
     * callout exists only when the key is BOTH defined there AND referenced by a trigger. The per-spot
     * dashboard override still applies on top.
     */
    @JvmStatic
    fun calloutText(data: JSONData.TriggerData?): String? {
        val key = data?.partyChat ?: return null
        val text = partyChat[key]
        if (text == null) {
            LOGGER.warn("Trigger references partyChat key '{}' with no partychat.json entry; callout dropped", key)
        }
        return text
    }

    /** Builds a styled [Component] from a list of [JSONData.PartData] runs. */
    @JvmStatic
    fun component(parts: List<JSONData.PartData>?): Component {
        val message: MutableComponent = Component.empty()
        if (parts == null) return message
        for (part in parts) {
            val run = Component.literal(part.text ?: "")
            val styles = ArrayList<ChatFormatting>(2)
            val color = part.color
            if (color != null) {
                val formatting = ChatFormatting.getByName(color)
                if (formatting != null) styles.add(formatting)
                else LOGGER.warn("Unknown color '{}' in F7 guide data", color)
            }
            if (part.bold) styles.add(ChatFormatting.BOLD)
            if (styles.isNotEmpty()) run.withStyle(*styles.toTypedArray())
            message.append(run)
        }
        return message
    }

    /**
     * Deserializes a class file's `phases`, allowing one key to list several comma-separated boss phases
     * (e.g. `"BOSS_MAXOR,BOSS_STORM"`) that share a single [JSONData.PhaseData]. Combined keys are applied
     * first as a shared base; a dedicated single-phase key then wins per field ("specific-key-wins").
     */
    private class ClassDataDeserializer : JsonDeserializer<JSONData.ClassData> {
        override fun deserialize(json: JsonElement, type: Type, context: JsonDeserializationContext): JSONData.ClassData {
            val data = JSONData.ClassData()
            if (!json.isJsonObject) return data
            val phasesElement = json.asJsonObject.get("phases")
            if (phasesElement == null || !phasesElement.isJsonObject) return data
            val phases = phasesElement.asJsonObject
            val fromCombined = HashSet<DungeonPhase>()

            // Pass 1: combined (comma-listed) keys — the shared base for each listed phase, deserialized
            // fresh per phase so no PhaseData instance is aliased across phases.
            for ((key, value) in phases.entrySet()) {
                if (!key.contains(",")) continue
                for (part in key.split(",")) {
                    val phase = phaseOf(part, key) ?: continue
                    data.phases[phase] = context.deserialize(value, JSONData.PhaseData::class.java)
                    fromCombined.add(phase)
                }
            }

            // Pass 2: single keys — specific wins, merged field-by-field onto any combined base.
            for ((key, value) in phases.entrySet()) {
                if (key.contains(",")) continue
                val phase = phaseOf(key, key) ?: continue
                val specific = context.deserialize<JSONData.PhaseData>(value, JSONData.PhaseData::class.java)
                data.phases[phase] = if (fromCombined.contains(phase)) {
                    merge(data.phases[phase]!!, specific, value.asJsonObject)
                } else {
                    specific
                }
            }
            return data
        }

        private fun phaseOf(part: String, key: String): DungeonPhase? {
            val phase = DungeonPhase.fromBossName(part.trim())
            if (phase == DungeonPhase.NONE) {
                LOGGER.warn("Unknown phase '{}' in F7 data key '{}'", part.trim(), key)
                return null
            }
            return phase
        }

        /** Starts from the combined `base` and overrides only the fields the single key's JSON sets. */
        private fun merge(base: JSONData.PhaseData, specific: JSONData.PhaseData, json: JsonObject): JSONData.PhaseData {
            val result = JSONData.PhaseData()
            result.spots = if (json.has("spots")) specific.spots else base.spots
            result.paths = if (json.has("paths")) specific.paths else base.paths
            result.callouts = if (json.has("callouts")) specific.callouts else base.callouts
            result.dbBlocks = if (json.has("dbBlocks")) specific.dbBlocks else base.dbBlocks
            result.labels = if (json.has("labels")) specific.labels else base.labels
            return result
        }
    }

    /**
     * Deserializes a `routes.json` route: the `bosses`/`name`/`aliases`/`defaultOn`/`guide` metadata, plus
     * the route's own placed elements read from the same object by the [PhaseDataDeserializer] (which
     * ignores the metadata keys).
     */
    private class RouteDefDeserializer : JsonDeserializer<RoutesData.RouteDef> {
        override fun deserialize(json: JsonElement, type: Type, context: JsonDeserializationContext): RoutesData.RouteDef {
            val def = RoutesData.RouteDef()
            if (!json.isJsonObject) return def
            val obj = json.asJsonObject
            def.bosses = context.deserialize(obj.get("bosses"), STRINGS) ?: emptyList()
            def.name = obj.get("name")?.takeIf { it.isJsonPrimitive }?.asString
            def.guide = obj.get("guide")?.takeIf { it.isJsonPrimitive }?.asString
            def.aliases = context.deserialize(obj.get("aliases"), STRINGS) ?: emptyList()
            def.defaultOn = obj.get("defaultOn")?.asBoolean ?: true
            def.elements = context.deserialize(json, JSONData.PhaseData::class.java)
            return def
        }

        companion object {
            private val STRINGS: Type = object : TypeToken<List<String>>() {}.type
        }
    }

    /**
     * Deserializes a [JSONData.PhaseData]. Flat phases map their spots/paths/callouts/dbBlocks/labels directly.
     * BOSS_GOLDOR instead nests spots/paths/dbBlocks/labels inside a `sections` map (key = section order,
     * `"0"` = always), optionally with a per-section `mechanics` map. We flatten those into the same flat
     * lists, stamping each element's [JSONData.Element.sectionOrder] and [JSONData.Element.mechanic].
     */
    private class PhaseDataDeserializer : JsonDeserializer<JSONData.PhaseData> {
        override fun deserialize(json: JsonElement, type: Type, context: JsonDeserializationContext): JSONData.PhaseData {
            val data = JSONData.PhaseData()
            if (!json.isJsonObject) return data
            val obj = json.asJsonObject
            // Flat, top-level elements (present on non-sectioned phases; empty for Goldor).
            val spots = mutable(context.deserialize<List<JSONData.SpotData>>(obj.get("spots"), SPOTS))
            val paths = mutable(context.deserialize<List<JSONData.PathData>>(obj.get("paths"), PATHS))
            val dbBlocks = mutable(context.deserialize<List<JSONData.BoxData>>(obj.get("dbBlocks"), BOXES))
            val labels = mutable(context.deserialize<List<JSONData.LabelData>>(obj.get("labels"), LABELS))
            data.callouts = context.deserialize<List<JSONData.CalloutData>>(obj.get("callouts"), CALLOUTS) ?: emptyList()

            // Nested Goldor sections: a map keyed by section order ("0" = always). A section may also hold a
            // "mechanics" map (keyed by mechanic): those children are gated by the section AND that mechanic.
            if (obj.has("sections") && obj.get("sections").isJsonObject) {
                for ((key, value) in obj.getAsJsonObject("sections").entrySet()) {
                    val order = parseOrder(key) ?: continue
                    val section = value.asJsonObject
                    collect(context, section, order, null, spots, paths, dbBlocks, labels)
                    if (section.has("mechanics") && section.get("mechanics").isJsonObject) {
                        for ((mechKey, mechVal) in section.getAsJsonObject("mechanics").entrySet()) {
                            collect(context, mechVal.asJsonObject, order, mechKey, spots, paths, dbBlocks, labels)
                        }
                    }
                }
            }
            data.spots = spots
            data.paths = paths
            data.dbBlocks = dbBlocks
            data.labels = labels
            return data
        }

        /** Deserializes a container's element lists and stamps each with `order` (and `mechanic`), then appends. */
        private fun collect(
            context: JsonDeserializationContext, src: JsonObject, order: Int, mechanic: String?,
            spots: MutableList<JSONData.SpotData>, paths: MutableList<JSONData.PathData>,
            dbBlocks: MutableList<JSONData.BoxData>, labels: MutableList<JSONData.LabelData>,
        ) {
            stampSection(context.deserialize(src.get("spots"), SPOTS), order, mechanic, spots)
            stampSection(context.deserialize(src.get("paths"), PATHS), order, mechanic, paths)
            stampSection(context.deserialize(src.get("dbBlocks"), BOXES), order, mechanic, dbBlocks)
            stampSection(context.deserialize(src.get("labels"), LABELS), order, mechanic, labels)
        }

        private fun parseOrder(key: String): Int? = try {
            key.trim().toInt()
        } catch (e: NumberFormatException) {
            LOGGER.warn("Ignoring non-numeric section key '{}'", key)
            null
        }

        private fun <T : JSONData.Element> stampSection(elements: List<T>?, order: Int, mechanic: String?, into: MutableList<T>) {
            if (elements == null) return
            for (element in elements) {
                element.sectionOrder = order
                if (mechanic != null) element.mechanic = mechanic
                into.add(element)
            }
        }

        private fun <T> mutable(list: List<T>?): MutableList<T> = if (list == null) ArrayList() else ArrayList(list)

        companion object {
            private val SPOTS: Type = object : TypeToken<List<JSONData.SpotData>>() {}.type
            private val PATHS: Type = object : TypeToken<List<JSONData.PathData>>() {}.type
            private val BOXES: Type = object : TypeToken<List<JSONData.BoxData>>() {}.type
            private val LABELS: Type = object : TypeToken<List<JSONData.LabelData>>() {}.type
            private val CALLOUTS: Type = object : TypeToken<List<JSONData.CalloutData>>() {}.type
        }
    }
}
