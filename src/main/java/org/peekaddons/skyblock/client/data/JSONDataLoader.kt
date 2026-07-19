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
import org.peekaddons.skyblock.client.config.Presets
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.gui.dashboard.Theme
import org.peekaddons.skyblock.client.util.EnvPaths
import org.peekaddons.skyblock.client.util.Json
import org.peekaddons.skyblock.client.waypoint.marker.Marker
import org.slf4j.LoggerFactory
import java.lang.reflect.Type
import java.nio.file.FileSystem
import java.nio.file.FileSystemAlreadyExistsException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.EnumMap

private val LOGGER = LoggerFactory.getLogger("skyblock/data")

private const val RESOURCE_BASE = "/assets/skyblock/data/"

// Live project-tree location of the bundled defaults (dev only — resolved relative to the game dir).
private const val SOURCE_BASE = "src/main/resources/assets/skyblock/data/"

/**
 * Loads the F7 boss data files: seeds missing ones from the bundled defaults, parses them into the
 * [JSONData] POJOs (via the custom deserializers below), and hands them to [RouteData] to be converted
 * into render-ready runtime types. Everything placeable lives in the `routes/` folder (one file per
 * route) plus `goldor.json`; this also owns the guide/partychat message files and their lookups
 * (trigger/timed messages as styled [Component]s). [reload] re-reads everything live (wired to
 * `/pa reload`).
 */
object JSONDataLoader {

    private val GSON: Gson = GsonBuilder()
        .registerTypeAdapter(JSONData.PhaseData::class.java, PhaseDataDeserializer())
        .registerTypeAdapter(RoutesData.RouteDef::class.java, RouteDefDeserializer())
        .create()

    // Lazy so loading this class never touches the Fabric loader (headless dashboard preview).
    private val DIR: Path by lazy { EnvPaths.configDir().resolve("peekaddons") }

    private const val GUIDE_FILE = "guide.json"
    @Volatile private var guideData = GuideData()

    private const val PARTYCHAT_FILE = "partychat.json"
    @Volatile private var partyChat = PartyChatCallouts()

    private const val THEME_FILE = "theme.json"

    /** The route roster folder: one file per route, the filename (minus `.json`) being the route key. */
    private const val ROUTES_DIR = "routes"

    /** The bundled default presets folder, seeded copy-if-missing into `config/peekaddons/presets/`. */
    private const val PRESETS_DIR = "presets"

    /** The pre-folder single-file roster; still recognized and migrated into [ROUTES_DIR] once. */
    private const val LEGACY_ROUTES_FILE = "routes.json"

    private const val NICKS_FILE = "nicks.json"

    private const val GOLDOR_FILE = "goldor.json"

    private var seededThisReload = 0

    /** Seeds (first run) and loads every data file. Call once at startup. */
    @JvmStatic
    fun init() = reload()

    /** Re-reads every data file, auto-seeding any that's missing from its bundled default. */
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
        // The route roster: one file per route in config/peekaddons/routes/ (a legacy single routes.json
        // is split into the folder once, preserving edits). Route-declared countdowns register during this
        // compile, so the classes below resolve followsCountdown names against them.
        RouteData.compileRoutes(loadRoutes())
        // Goldor terminal-phase objectives: terminals/devices/levers assigned to classes per section.
        RouteData.compileGoldor(load(GOLDOR_FILE, GoldorData::class.java) { GoldorData() })
        RouteData.compile()
        // Bundled default presets: copy any missing ones into presets/, then refresh the dashboard list.
        seedPresets()
        Presets.reload()
        LOGGER.info("Loaded F7 data + guide texts from {} ({} file(s) auto-seeded)", DIR, seededThisReload)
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
        val files = arrayListOf(GUIDE_FILE, PARTYCHAT_FILE, THEME_FILE, GOLDOR_FILE)
        var copied = 0
        for (fileName in files) {
            if (forceReseed(fileName)) copied++
        }
        copied += forceReseedDir(ROUTES_DIR, "route")
        copied += forceReseedDir(PRESETS_DIR, "preset")
        reload()
        return copied
    }

    /**
     * Loads the route roster from `config/peekaddons/routes/` — one file per route, the filename (minus
     * `.json`) being the route key, read in filename order (which is the dashboard order). A missing folder
     * is seeded from the bundled defaults; a legacy single `routes.json` is migrated into it first. A file
     * that fails to parse skips only that route, never the whole roster.
     */
    private fun loadRoutes(): RoutesData {
        val data = RoutesData()
        val failed = ArrayList<String>()
        try {
            Files.createDirectories(DIR)
            val dir = DIR.resolve(ROUTES_DIR)
            migrateLegacyRoutes(dir)
            if (!Files.isDirectory(dir)) seedRoutesDir(dir)
            if (!Files.isDirectory(dir)) return data
            for (file in listJsonFiles(dir)) {
                val key = file.fileName.toString().removeSuffix(".json")
                try {
                    Files.newBufferedReader(file).use { reader ->
                        val def = GSON.fromJson(reader, RoutesData.RouteDef::class.java)
                        if (def != null) data[key] = def
                    }
                } catch (e: Exception) {
                    LOGGER.warn("Failed to parse route file {}; that route is skipped", file.fileName, e)
                    failed.add(file.fileName.toString())
                }
            }
        } catch (e: Exception) {
            LOGGER.warn("Failed to load the routes folder; no routes", e)
        } finally {
            routeParseFailures = failed
        }
        return data
    }

    @Volatile private var routeParseFailures: List<String> = emptyList()

    /**
     * File names in `routes/` that failed to parse on the last (re)load and were skipped — surfaced as a
     * dashboard note so a malformed route can't silently vanish from the roster.
     */
    @JvmStatic
    fun routeParseFailures(): List<String> = routeParseFailures

    /**
     * Splits a pre-folder `config/peekaddons/routes.json` into `routes/` — one file per route, the user's
     * edits preserved verbatim — then keeps the original as `routes.json.old`. Runs once: skipped as soon
     * as the folder exists.
     */
    private fun migrateLegacyRoutes(dir: Path) {
        val legacy = DIR.resolve(LEGACY_ROUTES_FILE)
        if (Files.isDirectory(dir) || !Files.exists(legacy)) return
        try {
            val root = Files.newBufferedReader(legacy).use { reader -> JsonParser.parseReader(reader) }
            if (root !is JsonObject) return
            Files.createDirectories(dir)
            var count = 0
            for ((rawKey, value) in root.entrySet()) {
                val key = rawKey.trim()
                if (key.isEmpty() || key.contains('/') || key.contains('\\')) {
                    LOGGER.warn("routes.json migration: route key '{}' is not a valid file name; skipped", rawKey)
                    continue
                }
                Files.newBufferedWriter(dir.resolve("$key.json")).use { writer -> Json.PRETTY.toJson(value, writer) }
                count++
            }
            Files.move(legacy, DIR.resolve("$LEGACY_ROUTES_FILE.old"), StandardCopyOption.REPLACE_EXISTING)
            LOGGER.info("Migrated {} route(s) from routes.json into routes/ (original kept as routes.json.old)", count)
        } catch (e: Exception) {
            LOGGER.warn("Failed to migrate routes.json into the routes folder", e)
        }
    }

    /** Seeds the whole routes folder from the bundled defaults (copy-if-missing, like [seed]). */
    private fun seedRoutesDir(dest: Path) {
        try {
            Files.createDirectories(dest)
            withBundledDirResource(ROUTES_DIR) { bundled ->
                var copied = 0
                for (file in listJsonFiles(bundled)) {
                    val target = dest.resolve(file.fileName.toString())
                    if (!Files.exists(target)) {
                        Files.copy(file, target)
                        copied++
                    }
                }
                seededThisReload += copied
                LOGGER.info("Auto-seeded {} route file(s) into routes/ from the bundled defaults", copied)
            }
        } catch (e: Exception) {
            LOGGER.warn("Failed to seed the routes folder from the bundled defaults", e)
        }
    }

    /**
     * Seeds any missing bundled default preset into `presets/` — per file on EVERY reload, unlike the
     * routes folder's seed-once-when-missing: the presets folder always exists (the dashboard creates
     * it), so a folder-level check would never fire and new bundled defaults would never arrive.
     */
    private fun seedPresets() {
        try {
            val dest = DIR.resolve(PRESETS_DIR)
            Files.createDirectories(dest)
            withBundledDirResource(PRESETS_DIR) { bundled ->
                var copied = 0
                for (file in listJsonFiles(bundled)) {
                    val target = dest.resolve(file.fileName.toString())
                    if (!Files.exists(target)) {
                        Files.copy(file, target)
                        copied++
                    }
                }
                if (copied > 0) {
                    seededThisReload += copied
                    LOGGER.info("Auto-seeded {} preset file(s) into presets/ from the bundled defaults", copied)
                }
            }
        } catch (e: Exception) {
            LOGGER.warn("Failed to seed the presets folder from the bundled defaults", e)
        }
    }

    /** fullreload for a bundled data folder: overwrites every bundled file in it; extra user files stay. */
    private fun forceReseedDir(subdir: String, what: String): Int {
        var copied = 0
        try {
            val dest = DIR.resolve(subdir)
            Files.createDirectories(dest)
            val sourceTree = FabricLoader.getInstance().gameDir.resolve("../$SOURCE_BASE$subdir").normalize()
            if (Files.isDirectory(sourceTree)) {
                for (file in listJsonFiles(sourceTree)) {
                    Files.copy(file, dest.resolve(file.fileName.toString()), StandardCopyOption.REPLACE_EXISTING)
                    copied++
                }
                LOGGER.info("fullreload: overwrote {} {} file(s) from source tree {}", copied, what, sourceTree)
            } else {
                withBundledDirResource(subdir) { bundled ->
                    for (file in listJsonFiles(bundled)) {
                        Files.copy(file, dest.resolve(file.fileName.toString()), StandardCopyOption.REPLACE_EXISTING)
                        copied++
                    }
                    LOGGER.info("fullreload: overwrote {} {} file(s) from the bundled resources", copied, what)
                }
            }
        } catch (e: Exception) {
            LOGGER.warn("fullreload: failed to overwrite the {} folder", what, e)
        }
        return copied
    }

    /** The `.json` files of a data folder, in filename order (= route/list order everywhere). */
    private fun listJsonFiles(dir: Path): List<Path> =
        Files.list(dir).use { stream ->
            stream.filter { it.fileName.toString().endsWith(".json") }.sorted().toList()
        }

    /**
     * Invokes [action] with a bundled defaults folder (`routes/`, `presets/`) from the classpath. In a dev
     * run that is a plain directory; in a real install it lives inside the mod jar, so the jar filesystem
     * is opened (and closed again only if this call created it — never a shared one).
     */
    private fun withBundledDirResource(subdir: String, action: (Path) -> Unit) {
        val url = JSONDataLoader::class.java.getResource(RESOURCE_BASE + subdir)
        if (url == null) {
            LOGGER.warn("No bundled default resources for the {} folder", subdir)
            return
        }
        val uri = url.toURI()
        if ("jar" == uri.scheme) {
            var created: FileSystem? = null
            val fs = try {
                FileSystems.newFileSystem(uri, emptyMap<String, Any>()).also { created = it }
            } catch (e: FileSystemAlreadyExistsException) {
                FileSystems.getFileSystem(uri)
            }
            try {
                action(fs.getPath(RESOURCE_BASE + subdir))
            } finally {
                created?.close()
            }
        } else {
            action(Paths.get(uri))
        }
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
        if (parts == null) {
            // Resolved once per reload (at compile), so this warns once — not per on-screen flash.
            LOGGER.warn(
                "guide.json has no entry '{}' (check the section: trigger guides read triggerMessages, " +
                    "callout guides timedMessages); showing '{}' literally", key, fallback,
            )
            return Component.literal(fallback)
        }
        return component(parts)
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
        return Marker.Trigger(message, calloutKey(data))
    }

    /**
     * The trigger's validated `partyChat` key, or `null`. A key with no `partychat.json` entry is dropped
     * (warned once per reload), so a callout fires only when the key is BOTH defined there AND referenced
     * by a trigger. The `/pc` text is resolved at fire time: the dashboard override stored under the key,
     * else the [partyChatText] template.
     */
    @JvmStatic
    fun calloutKey(data: JSONData.TriggerData?): String? {
        val key = data?.partyChat ?: return null
        if (partyChat[key] == null) {
            LOGGER.warn("Trigger references partyChat key '{}' with no partychat.json entry; callout dropped", key)
            return null
        }
        return key
    }

    /** The `partychat.json` templates, key → default `/pc` text, in file order. */
    @JvmStatic
    fun partyChatTemplates(): Map<String, String> = partyChat

    /** The `partychat.json` template text for a key, or `null`. */
    @JvmStatic
    fun partyChatText(key: String): String? = partyChat[key]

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
     * Deserializes one route file (`routes/<key>.json`): the `bosses`/`name`/`defaultOn`/`guide` metadata, plus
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
            val blockTriggers = mutable(
                context.deserialize<List<JSONData.BlockTriggerData>>(obj.get("blockTriggers"), BLOCK_TRIGGERS),
            )
            data.callouts = context.deserialize<List<JSONData.CalloutData>>(obj.get("callouts"), CALLOUTS) ?: emptyList()

            // Nested Goldor sections: a map keyed by section order ("0" = always). A section may also hold a
            // "mechanics" map (keyed by mechanic): those children are gated by the section AND that mechanic.
            if (obj.has("sections") && obj.get("sections").isJsonObject) {
                for ((key, value) in obj.getAsJsonObject("sections").entrySet()) {
                    val order = parseOrder(key) ?: continue
                    val section = value.asJsonObject
                    collect(context, section, order, null, spots, paths, dbBlocks, labels, blockTriggers)
                    if (section.has("mechanics") && section.get("mechanics").isJsonObject) {
                        for ((mechKey, mechVal) in section.getAsJsonObject("mechanics").entrySet()) {
                            collect(context, mechVal.asJsonObject, order, mechKey, spots, paths, dbBlocks, labels,
                                blockTriggers)
                        }
                    }
                }
            }
            data.spots = spots
            data.paths = paths
            data.dbBlocks = dbBlocks
            data.labels = labels
            data.blockTriggers = blockTriggers
            return data
        }

        /** Deserializes a container's element lists and stamps each with `order` (and `mechanic`), then appends. */
        private fun collect(
            context: JsonDeserializationContext, src: JsonObject, order: Int, mechanic: String?,
            spots: MutableList<JSONData.SpotData>, paths: MutableList<JSONData.PathData>,
            dbBlocks: MutableList<JSONData.BoxData>, labels: MutableList<JSONData.LabelData>,
            blockTriggers: MutableList<JSONData.BlockTriggerData>,
        ) {
            stampSection(context.deserialize(src.get("spots"), SPOTS), order, mechanic, spots)
            stampSection(context.deserialize(src.get("paths"), PATHS), order, mechanic, paths)
            stampSection(context.deserialize(src.get("dbBlocks"), BOXES), order, mechanic, dbBlocks)
            stampSection(context.deserialize(src.get("labels"), LABELS), order, mechanic, labels)
            stampSection(context.deserialize(src.get("blockTriggers"), BLOCK_TRIGGERS), order, mechanic, blockTriggers)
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
            private val BLOCK_TRIGGERS: Type = object : TypeToken<List<JSONData.BlockTriggerData>>() {}.type
        }
    }
}
