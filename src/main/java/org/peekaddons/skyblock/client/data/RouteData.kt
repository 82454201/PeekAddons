package org.peekaddons.skyblock.client.data

import com.google.gson.JsonArray
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.peekaddons.skyblock.client.dungeon.CountdownStart
import org.peekaddons.skyblock.client.dungeon.Countdowns
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.TickTimers
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.dungeon.RouteKey
import org.peekaddons.skyblock.client.waypoint.marker.Marker
import org.peekaddons.skyblock.client.waypoint.marker.Waypoint
import org.slf4j.LoggerFactory
import java.util.EnumMap
import java.util.EnumSet

/**
 * The compiled, render-ready form of the F7 data. [JSONDataLoader] parses the per-class files into [JSONData]
 * POJOs and hands them to [compile], which converts everything heavy exactly once per (re)load — positions to
 * [AABB]s/[Vec3]s, `parts`/`guide` keys to [Component]s, route tags to canonical route ids, db-block
 * boxes to per-block [AABB] lists. The per-tick builders then only gate-filter and tint, instead of
 * re-walking Gson trees and rebuilding components 20×/second.
 *
 * Routes are dynamic: the `routes/` folder is the sole roster — one file per route (see
 * [compileRoutes]/[routes]); nothing about a route's identity lives in code.
 */
object RouteData {

    private val LOGGER = LoggerFactory.getLogger("skyblock/data")

    /** Named sprite registry referenced by `"icon"` in the JSON (raw texture paths stay here). */
    private val ICONS: Map<String, Marker.Icon> = mapOf(
        "JUMP_BOOST" to Marker.Icon(Identifier.parse("minecraft:textures/mob_effect/jump_boost.png"), 18),
        "BLAZE_ROD" to Marker.Icon(Identifier.parse("minecraft:textures/item/blaze_rod.png"), 16),
        "HASTE" to Marker.Icon(Identifier.parse("minecraft:textures/mob_effect/haste.png"), 18),
        "SPEED" to Marker.Icon(Identifier.parse("minecraft:textures/mob_effect/speed.png"), 18),
        "GOLDEN_HORSE_ARMOR" to Marker.Icon(Identifier.parse("minecraft:textures/item/golden_horse_armor.png"), 16),
    )

    @Volatile
    private var classes: Map<DungeonClass, ClassRoutes> = emptyMap()

    // --- compiled types --------------------------------------------------------------------------

    /**
     * The gates shared by every placed element (spot, path, db-block group, label): the Goldor section it
     * belongs to (`0` = always) and the route it's tagged with — the canonical route id, or `null`
     * for an untagged element (never route-gated).
     */
    open class Gated internal constructor(
        @JvmField val sectionOrder: Int,
        @JvmField val route: String?,
    )

    /** A compiled route waypoint spot; [toWaypoint] wraps it in the class color for one tick's draw list. */
    class Spot internal constructor(
        sectionOrder: Int, route: String?,
        @JvmField val label: String?,
        @JvmField val box: AABB,
        /** True for a two-vertex region (drawn beamless); false for a single-block spot (with beam). */
        @JvmField val isRegion: Boolean,
        @JvmField val fromSec: Int,
        @JvmField val untilSec: Int,
        @JvmField val icon: Marker.Icon?,
        @JvmField val trigger: Marker.Trigger?,
        @JvmField val tracer: Boolean,
    ) : Gated(sectionOrder, route) {

        /** Whether the spot's time window covers `elapsedSec` seconds into its phase. */
        fun visibleAt(elapsedSec: Int): Boolean = elapsedSec in fromSec until untilSec

        fun toWaypoint(color: Int): Waypoint = toWaypoint(color, label)

        /** As [toWaypoint], with the label overridden (the `/pa dev` preview prefixes the class name). */
        fun toWaypoint(color: Int, label: String?): Waypoint =
            Waypoint(label, box, color, !isRegion, icon, trigger, tracer, route)
    }

    /** A compiled chevron-ribbon route: the polyline points, ready to draw. */
    class PathRoute internal constructor(
        sectionOrder: Int, route: String?,
        @JvmField val points: List<Vec3>,
    ) : Gated(sectionOrder, route)

    /**
     * A timed callout: [message] shows on the Guide widget [atSec] seconds into the phase, once per [key]
     * per phase — whatever the anchor, a callout never fires twice in one phase attempt.
     * [route] is the canonical route id gating it (checked against the class's dashboard toggle at fire
     * time) for a callout carried by a route; `null` for a class file's own, never gated.
     * A non-null [countdown] re-anchors [atSec] to that countdown's latest (re)start instead of the phase
     * start; a non-null [timer] instead anchors [atSec] to the tick timer RUNNING OUT (the ability
     * landing). A restarted countdown/timer does not re-cue a callout that already fired.
     */
    class TimedCallout internal constructor(
        @JvmField val key: String,
        @JvmField val atSec: Int,
        @JvmField val message: Component,
        @JvmField val route: String? = null,
        @JvmField val countdown: Countdowns.Def? = null,
        @JvmField val timer: TickTimers.Timer? = null,
    )

    /** One JSON db-block box, expanded to its per-block highlight [boxes]. */
    class DbBlocks internal constructor(
        sectionOrder: Int, route: String?,
        /** The countdown `followsCountdown` named: drawn red while it runs, green once ended. Null = plain. */
        @JvmField val countdown: Countdowns.Def?,
        @JvmField val boxes: List<AABB>,
    ) : Gated(sectionOrder, route)

    /** An in-world text label, anchored at the [center] of its block. */
    class TextLabel internal constructor(
        sectionOrder: Int, route: String?,
        @JvmField val text: String?,
        @JvmField val center: Vec3,
    ) : Gated(sectionOrder, route)

    /**
     * A compiled block-watch trigger: when the block at [pos] turns to air, [trigger] fires like a spot's
     * containment trigger (Guide message + optional party-chat callout) — ONCE per phase entry; a block
     * that re-forms does not re-trigger. [label] names it in the dashboard Callouts tab. Watched per tick
     * by the renderer.
     */
    class BlockTrigger internal constructor(
        sectionOrder: Int, route: String?,
        @JvmField val pos: BlockPos,
        @JvmField val label: String?,
        @JvmField val trigger: Marker.Trigger,
    ) : Gated(sectionOrder, route)

    /** One phase's compiled route data for a class. */
    class PhaseRoutes internal constructor(
        @JvmField val spots: List<Spot>,
        @JvmField val paths: List<PathRoute>,
        @JvmField val callouts: List<TimedCallout>,
        @JvmField val dbBlocks: List<DbBlocks>,
        @JvmField val labels: List<TextLabel>,
        @JvmField val blockTriggers: List<BlockTrigger>,
    )

    /** One class's compiled routes. */
    class ClassRoutes internal constructor(
        @JvmField val phases: MutableMap<DungeonPhase, PhaseRoutes>,
    )

    // --- queries ---------------------------------------------------------------------------------

    /** Every loaded class's compiled routes. */
    @JvmStatic
    fun all(): Map<DungeonClass, ClassRoutes> = classes

    /** The compiled routes for a class + phase, or `null` if there are none. */
    @JvmStatic
    fun phase(dungeonClass: DungeonClass, phase: DungeonPhase): PhaseRoutes? =
        classes[dungeonClass]?.phases?.get(phase)

    // --- routes (the routes/ folder) -----------------------------------------------------------------

    /**
     * One dashboard route as the rest of the mod sees it: [id] is the canonical token everything is gated
     * by — the route's file name, or the shared display name once several keys carry that name (same-named
     * routes are ONE route: a single toggle covering every member) — and [displayName] its dashboard label.
     */
    class RouteInfo internal constructor(
        @JvmField val id: String,
        @JvmField val displayName: String,
        @JvmField val defaultOn: Boolean,
    )

    /** One same-named member's contribution to a route: its own phases, carrying its own elements. */
    private class RoutePart(val phases: Set<DungeonPhase>, val elements: PhaseRoutes)

    /** A compiled route: its metadata, the union of its members' phases, and each member's elements. */
    private class CompiledRoute(val info: RouteInfo, val phases: Set<DungeonPhase>, val parts: List<RoutePart>)

    @Volatile
    private var routeDefs: Map<String, CompiledRoute> = emptyMap()

    /** Normalized token (route key or display name) → canonical route id, for [resolveRoute]. */
    @Volatile
    private var routeLookup: Map<String, String> = emptyMap()

    @Volatile
    private var routeInfos: List<RouteInfo> = emptyList()

    /**
     * Every dashboard route in route-file order — the "Routes" toggle roster for every class.
     * Same-named keys appear once, at the first member's position.
     */
    @JvmStatic
    fun routes(): List<RouteInfo> = routeInfos

    /** The canonical route id for any route token (key, name, or an older saved form), or `null`. */
    @JvmStatic
    fun resolveRoute(token: String?): String? {
        val norm = RouteKey.normalize(token)
        return if (norm.isEmpty()) null else routeLookup[norm]
    }

    /**
     * Compiles the route roster (`routes/`, assembled by the loader), each route's phases AND its own elements. Called by
     * [JSONDataLoader] on init/reload, before [compile] (which overlays the elements). Every key defines a
     * route; there is no fixed list in code — but keys sharing a display name merge into ONE route (one
     * dashboard toggle labeled with the shared name, gating every member's elements; each member still
     * shows its own elements only in its own `bosses` phases). Routes carry no class assignment: every
     * class gets a dashboard toggle for every route and opts in itself.
     */
    @JvmStatic
    fun compileRoutes(data: RoutesData) {
        // Pass 1: canonical keys, clash-checked.
        val defs = LinkedHashMap<String, RoutesData.RouteDef>()
        val keyNorms = HashMap<String, String>()
        for ((rawKey, def) in data) {
            val id = rawKey.trim()
            val norm = RouteKey.normalize(id)
            if (norm.isEmpty()) {
                LOGGER.warn("routes: blank route key skipped")
                continue
            }
            val clash = keyNorms[norm]
            if (clash != null) {
                LOGGER.warn("routes: route '{}' collides with '{}'; skipped", id, clash)
                continue
            }
            keyNorms[norm] = id
            defs[id] = def
        }

        // Pass 2: group by display name (normalized like any route token). A lone key keeps itself as the
        // canonical id; once a name is shared, the name becomes the id, so the toggle is one saved token.
        class Group(val displayName: String) {
            val members = LinkedHashMap<String, RoutesData.RouteDef>()
            var id: String = displayName
        }
        val groups = LinkedHashMap<String, Group>()
        for ((id, def) in defs) {
            val displayName = displayNameOf(id, def.name)
            groups.getOrPut(RouteKey.normalize(displayName)) { Group(displayName) }.members[id] = def
        }
        for (group in groups.values) {
            if (group.members.size == 1) group.id = group.members.keys.first()
        }

        // Pass 3: the token lookup — every display name and member key resolves to its group's canonical
        // id, so element tags, presets, and countdown gates accept either form.
        val lookup = HashMap<String, String>()
        fun register(token: String, id: String, what: String) {
            val norm = RouteKey.normalize(token)
            if (norm.isEmpty()) return
            val taken = lookup[norm]
            if (taken != null && taken != id) {
                LOGGER.warn("routes: {} '{}' of '{}' collides with '{}'; ignored", what, token, id, taken)
            } else {
                lookup[norm] = id
            }
        }
        for (group in groups.values) {
            register(group.displayName, group.id, "name")
            for (key in group.members.keys) register(key, group.id, "route")
        }
        routeLookup = lookup

        // Pass 4: compile each route — the union of its members' phases gates tagged class-file elements;
        // each member's own elements keep the member's phases (overlaid per part).
        Countdowns.clearRouteCountdowns() // re-registered below from the fresh files
        val compiled = LinkedHashMap<String, CompiledRoute>()
        for (group in groups.values) {
            val allPhases = EnumSet.noneOf(DungeonPhase::class.java)
            var defaultOn = true
            val parts = ArrayList<RoutePart>(group.members.size)
            for ((key, def) in group.members) {
                val memberPhases = EnumSet.noneOf(DungeonPhase::class.java)
                for (name in def.bosses) {
                    val phase = DungeonPhase.fromBossName(name)
                    if (phase != DungeonPhase.NONE) memberPhases.add(phase)
                    else LOGGER.warn("routes: unknown boss '{}' in route '{}'", name, key)
                }
                allPhases.addAll(memberPhases)
                // One member opting out (`"defaultOn": false`) keeps the whole shared toggle off.
                defaultOn = defaultOn && def.defaultOn
                // Route-declared countdowns register before this member's elements compile, so its own
                // followsCountdown references resolve against them.
                registerRouteCountdowns(group.id, group.displayName, memberPhases, def.elements)
                // Whatever the elements were tagged with, a route's own elements carry the route itself.
                stampRoute(def.elements, group.id)
                var elements = compilePhase(def.elements, group.id)
                val startGuide = def.guide
                if (startGuide != null) {
                    // `"guide"` sugars a phase-start callout: shown the moment a member phase begins.
                    val start = TimedCallout(startGuide, 0, JSONDataLoader.timedMessage(startGuide, startGuide), group.id)
                    elements = PhaseRoutes(elements.spots, elements.paths, listOf(start) + elements.callouts,
                        elements.dbBlocks, elements.labels, elements.blockTriggers)
                }
                parts.add(RoutePart(memberPhases, elements))
            }
            compiled[group.id] = CompiledRoute(
                RouteInfo(group.id, group.displayName, defaultOn),
                allPhases,
                parts,
            )
        }
        routeDefs = compiled
        routeInfos = compiled.values.map { it.info }

        // Countdowns compiled just before this — flag any `route` gate that names no route (widget stays
        // ungated, see CountdownWidget).
        for (def in Countdowns.defs()) {
            if (def.route != null && resolveRoute(def.route) == null) {
                LOGGER.warn("countdown '{}': route '{}' is not in the routes folder; widget left ungated", def.id, def.route)
            }
        }
    }

    /**
     * Registers each `"countdown": <seconds>` a member's elements declare as a widget dedicated to the
     * route (see [Countdowns.addRouteCountdown]): a spot's countdown starts when the member's phase(s)
     * open, a blockTrigger's when its watched block turns to air.
     */
    private fun registerRouteCountdowns(id: String, displayName: String, phases: Set<DungeonPhase>,
                                        elements: JSONData.PhaseData) {
        for (spot in elements.spots) {
            val seconds = spot.countdown ?: continue
            val starts = phases.mapNotNull { phase -> CountdownStart.fromPhase(phase) }.toSet()
            if (starts.isEmpty()) {
                LOGGER.warn("route '{}': spot countdown needs the route to list bosses; ignored", id)
                continue
            }
            Countdowns.addRouteCountdown(id, displayName, seconds, starts, emptyList())
        }
        for (trigger in elements.blockTriggers) {
            val seconds = trigger.countdown ?: continue
            val pos = trigger.pos
            if (pos == null) {
                LOGGER.warn("route '{}': blockTrigger countdown has no pos; ignored", id)
                continue
            }
            Countdowns.addRouteCountdown(id, displayName, seconds, emptySet(), listOf(blockPos(pos)))
        }
    }

    private fun stampRoute(elements: JSONData.PhaseData, id: String) {
        for (e in elements.spots) e.mechanic = id
        for (e in elements.paths) e.mechanic = id
        for (e in elements.dbBlocks) e.mechanic = id
        for (e in elements.labels) e.mechanic = id
        for (e in elements.blockTriggers) e.mechanic = id
    }

    /** The dashboard label for a route key: the explicit `name`, or the key spaced out and title-cased. */
    private fun displayNameOf(id: String, explicit: String?): String {
        if (!explicit.isNullOrBlank()) return explicit.trim()
        return id.replace(Regex("[_\\-]+"), " ")
            .replace(Regex("(?<=[a-z])(?=[A-Z])"), " ")
            .replace(Regex("(?<=[a-zA-Z])(?=[0-9])"), " ")
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }
    }

    /**
     * Whether `route` (a canonical id from [Gated.route]) shows in `phase`. There is no per-class
     * assignment — any class may run any route (its dashboard toggle is the opt-in, checked separately) —
     * so this only gates the phase. An id no longer in the roster is ungoverned: always active.
     */
    @JvmStatic
    fun routeActive(route: String, phase: DungeonPhase): Boolean {
        val compiled = routeDefs[route] ?: return true
        return phase in compiled.phases
    }

    // --- Goldor objective assignments (goldor.json) -------------------------------------------------

    /** One compiled Goldor objective/path: the element plus the classes assigned to it. */
    private class Assigned<T>(val classes: Set<DungeonClass>, val element: T)

    /**
     * A goldor.json objective as the dashboard's Goldor overview sees it: which section of the fight it
     * belongs to, what it is, and who is assigned to run it (empty = unassigned).
     */
    class GoldorObjective internal constructor(
        @JvmField val sectionOrder: Int,
        @JvmField val kind: Kind,
        @JvmField val label: String?,
        @JvmField val classes: Set<DungeonClass>,
    ) {
        /** [listKey] is the goldor.json list the kind lives in (`"terminals"`/`"devices"`/`"levers"`). */
        enum class Kind(@JvmField val listKey: String) {
            TERMINAL("terminals"), DEVICE("devices"), LEVER("levers")
        }
    }

    @Volatile private var goldorSpots: List<Assigned<Spot>> = emptyList()
    @Volatile private var goldorPaths: List<Assigned<PathRoute>> = emptyList()
    @Volatile private var goldorLabels: List<TextLabel> = emptyList()
    @Volatile private var goldorObjectives: List<GoldorObjective> = emptyList()

    /** Every goldor.json terminal/device/lever in section order — the dashboard Goldor overview's data. */
    @JvmStatic
    fun goldorObjectives(): List<GoldorObjective> = goldorObjectives

    /**
     * Compiles `goldor.json` — the terminal phase's terminals/devices/levers/paths, each assigned to classes,
     * plus its shared labels. Called by [JSONDataLoader] on init/reload, before [compile] (which overlays the
     * result onto every assigned class's `BOSS_GOLDOR`). Sections are walked in numeric order so a class's
     * tracer chain follows the fight.
     */
    @JvmStatic
    fun compileGoldor(data: GoldorData) {
        val spots = ArrayList<Assigned<Spot>>()
        val paths = ArrayList<Assigned<PathRoute>>()
        val labels = ArrayList<TextLabel>()
        val overview = ArrayList<GoldorObjective>()
        val ordered = data.sections.entries.mapNotNull { (key, section) ->
            val order = key.trim().toIntOrNull()
            if (order == null) {
                LOGGER.warn("goldor.json: ignoring non-numeric section key '{}'", key)
                null
            } else {
                order to section
            }
        }.sortedBy { it.first }
        val kinds = listOf(
            GoldorObjective.Kind.TERMINAL to GoldorData.Section::terminals,
            GoldorObjective.Kind.DEVICE to GoldorData.Section::devices,
            GoldorObjective.Kind.LEVER to GoldorData.Section::levers,
        )
        for ((order, section) in ordered) {
            for ((kind, objectivesOf) in kinds) {
                for (objective in objectivesOf.get(section)) {
                    objective.sectionOrder = order
                    val spot = compileSpot(objective) ?: continue
                    val assigned = goldorClasses(objective.classes, objective.label)
                    spots.add(Assigned(assigned, spot))
                    overview.add(GoldorObjective(order, kind, objective.label, assigned))
                }
            }
            for (path in section.paths) {
                path.sectionOrder = order
                val compiled = compilePath(path) ?: continue
                paths.add(Assigned(goldorClasses(path.classes, "path in section $order"), compiled))
            }
            for (label in section.labels) {
                label.sectionOrder = order
                compileLabel(label)?.let { labels.add(it) }
            }
        }
        goldorSpots = spots
        goldorPaths = paths
        goldorLabels = labels
        goldorObjectives = overview
    }

    /** Resolves an objective's `classes` list; unknown names warn and drop. */
    private fun goldorClasses(names: List<String>, what: String?): Set<DungeonClass> {
        val out = EnumSet.noneOf(DungeonClass::class.java)
        for (name in names) {
            val cls = DungeonClass.fromText(name)
            if (cls.isKnown()) out.add(cls)
            else LOGGER.warn("goldor.json: unknown class '{}' on '{}'", name, what)
        }
        return out
    }

    /** Appends each class's assigned Goldor objectives/paths (and the shared labels) to its BOSS_GOLDOR. */
    private fun overlayGoldor(compiled: EnumMap<DungeonClass, ClassRoutes>) {
        if (goldorSpots.isEmpty() && goldorPaths.isEmpty() && goldorLabels.isEmpty()) return
        for ((dungeonClass, classRoutes) in compiled) {
            val spots = goldorSpots.filter { dungeonClass in it.classes }.map { it.element }
            val paths = goldorPaths.filter { dungeonClass in it.classes }.map { it.element }
            if (spots.isEmpty() && paths.isEmpty() && goldorLabels.isEmpty()) continue
            val existing = classRoutes.phases[DungeonPhase.BOSS_GOLDOR]
            classRoutes.phases[DungeonPhase.BOSS_GOLDOR] = if (existing == null) {
                PhaseRoutes(spots, paths, emptyList(), emptyList(), goldorLabels, emptyList())
            } else {
                PhaseRoutes(
                    existing.spots + spots,
                    existing.paths + paths,
                    existing.callouts,
                    existing.dbBlocks,
                    existing.labels + goldorLabels,
                    existing.blockTriggers,
                )
            }
        }
    }

    // --- compilation (once per load/reload) --------------------------------------------------------

    /**
     * Rebuilds every class's per-phase element sets: each playable class starts empty, then the Goldor
     * assignments and every route's own elements are overlaid onto it. Called by [JSONDataLoader] on
     * init/reload, AFTER [compileRoutes].
     */
    @JvmStatic
    fun compile() {
        val compiled = EnumMap<DungeonClass, ClassRoutes>(DungeonClass::class.java)
        for (dungeonClass in DungeonClass.entries) {
            if (dungeonClass.isKnown()) compiled[dungeonClass] = ClassRoutes(EnumMap(DungeonPhase::class.java))
        }
        overlayGoldor(compiled)
        overlayRouteElements(compiled)
        classes = compiled
    }

    /**
     * Appends each route's shared elements — callouts included, gated at fire time by the route's dashboard
     * toggle — to EVERY class in each of the route's phases: any class may run any route, so all of them
     * carry the elements. Same-named members overlay one by one: each member's elements go only into that
     * member's own phases.
     */
    private fun overlayRouteElements(compiled: EnumMap<DungeonClass, ClassRoutes>) {
        for (route in routeDefs.values) {
            for (part in route.parts) {
                val el = part.elements
                if (el.spots.isEmpty() && el.paths.isEmpty() && el.callouts.isEmpty() &&
                    el.dbBlocks.isEmpty() && el.labels.isEmpty() && el.blockTriggers.isEmpty()) continue
                for (classRoutes in compiled.values) {
                    for (phase in part.phases) {
                        val existing = classRoutes.phases[phase]
                        classRoutes.phases[phase] = if (existing == null) {
                            PhaseRoutes(el.spots, el.paths, el.callouts, el.dbBlocks, el.labels, el.blockTriggers)
                        } else {
                            PhaseRoutes(
                                existing.spots + el.spots,
                                existing.paths + el.paths,
                                existing.callouts + el.callouts,
                                existing.dbBlocks + el.dbBlocks,
                                existing.labels + el.labels,
                                existing.blockTriggers + el.blockTriggers,
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Compiles one phase-shaped element body (also the shape of a route's own elements). [calloutRoute] is
     * the owning route for a route body — its callouts fire only while the class runs the route — and
     * `null` for a class file's phase, whose callouts stay ungated.
     */
    private fun compilePhase(phaseData: JSONData.PhaseData, calloutRoute: String? = null): PhaseRoutes =
        PhaseRoutes(
            phaseData.spots.mapNotNull(::compileSpot),
            phaseData.paths.mapNotNull(::compilePath),
            phaseData.callouts.mapNotNull { compileCallout(it, calloutRoute) },
            phaseData.dbBlocks.mapNotNull(::compileDbBlocks),
            phaseData.labels.mapNotNull(::compileLabel),
            phaseData.blockTriggers.mapNotNull(::compileBlockTrigger),
        )

    private fun compileSpot(spot: JSONData.SpotData): Spot? {
        val pos = spot.pos
        if (pos == null) {
            LOGGER.warn("Spot '{}' has no pos in F7 data; skipped", spot.label)
            return null
        }
        // Single form [x,y,z] — three number primitives. Pair form [[x,y,z],[x,y,z]] — nested arrays; the
        // marker fills the box enclosing both vertices inclusively and is drawn beamless.
        val box: AABB
        val isRegion: Boolean
        if (pos.size() >= 1 && pos.get(0).isJsonArray) {
            val a = blockPos(pos.get(0).asJsonArray)
            val b = if (pos.size() >= 2) blockPos(pos.get(1).asJsonArray) else null
            isRegion = b != null
            box = if (b == null) AABB(a) else enclosingBox(a, b)
        } else {
            box = AABB(blockPos(pos))
            isRegion = false
        }
        return Spot(
            spot.sectionOrder, routeOf(spot), spot.label, box, isRegion,
            spot.fromSec ?: 0, spot.untilSec ?: Int.MAX_VALUE,
            icon(spot.icon), JSONDataLoader.trigger(spot.trigger), spot.tracer,
        )
    }

    private fun compilePath(path: JSONData.PathData): PathRoute? {
        if (path.points.size < 2) return null // a ribbon needs at least one segment
        return PathRoute(path.sectionOrder, routeOf(path),
            path.points.map { Vec3.atCenterOf(blockPos(it)) })
    }

    private fun compileCallout(callout: JSONData.CalloutData, route: String?): TimedCallout? {
        val key = callout.guide ?: return null // no guide key, nothing to show
        val countdownName = callout.followsCountdown
        val timerName = callout.afterTimer
        if (countdownName != null && timerName != null) {
            LOGGER.warn("callout '{}': has both followsCountdown and afterTimer (pick one); dropped", key)
            return null
        }
        var countdown: Countdowns.Def? = null
        if (countdownName != null) {
            // Countdowns compile earlier in the same reload, like db-block followsCountdown refs.
            countdown = Countdowns.byId(countdownName)
            if (countdown == null) {
                LOGGER.warn(
                    "callout '{}': followsCountdown '{}' names no declared countdown (use the route id); dropped",
                    key, countdownName,
                )
                return null
            }
        }
        var timer: TickTimers.Timer? = null
        if (timerName != null) {
            timer = TickTimers.byId(timerName)
            if (timer == null) {
                LOGGER.warn("callout '{}': afterTimer '{}' names no TickTimers timer; dropped", key, timerName)
                return null
            }
        }
        return TimedCallout(key, callout.atSec, JSONDataLoader.timedMessage(key, key), route, countdown, timer)
    }

    private fun compileDbBlocks(box: JSONData.BoxData): DbBlocks? {
        val from = box.from
        val to = box.to
        if (from == null || to == null) {
            LOGGER.warn("db-block box without both corners in F7 data; skipped")
            return null
        }
        val boxes = ArrayList<AABB>()
        for (x in minOf(from[0], to[0])..maxOf(from[0], to[0])) {
            for (y in minOf(from[1], to[1])..maxOf(from[1], to[1])) {
                for (z in minOf(from[2], to[2])..maxOf(from[2], to[2])) {
                    boxes.add(AABB(BlockPos(x, y, z)))
                }
            }
        }
        return DbBlocks(box.sectionOrder, routeOf(box), countdown(box.followsCountdown), boxes)
    }

    /**
     * Resolves a db-block's `followsCountdown` countdown name. [Countdowns.compile] runs earlier in the same
     * reload, so the refs are always fresh; an unknown name warns and leaves the block plainly colored.
     */
    private fun countdown(name: String?): Countdowns.Def? {
        if (name == null) return null
        val def = Countdowns.byId(name)
        if (def == null) {
            LOGGER.warn(
                "db-block followsCountdown '{}' names no declared countdown (use the route id, e.g. " +
                    "\"earlyEnter2\"); using the default color", name,
            )
        }
        return def
    }

    private fun compileBlockTrigger(data: JSONData.BlockTriggerData): BlockTrigger? {
        val pos = data.pos
        if (pos == null) {
            LOGGER.warn("blockTrigger '{}' has no pos in F7 data; skipped", data.label)
            return null
        }
        val trigger = JSONDataLoader.trigger(data.trigger)
        if (trigger == null) {
            LOGGER.warn("blockTrigger '{}' has no trigger in F7 data; skipped", data.label)
            return null
        }
        return BlockTrigger(data.sectionOrder, routeOf(data), blockPos(pos), data.label, trigger)
    }

    private fun compileLabel(label: JSONData.LabelData): TextLabel? {
        val pos = label.pos
        if (pos == null) {
            LOGGER.warn("Label '{}' has no pos in F7 data; skipped", label.text)
            return null
        }
        return TextLabel(label.sectionOrder, routeOf(label), label.text, Vec3.atCenterOf(blockPos(pos)))
    }

    /**
     * Resolves an element's route tag to the canonical route id. A tag naming no declared route warns
     * and leaves the element ungated (always shown) — routes exist only as files in the routes folder.
     */
    private fun routeOf(element: JSONData.Element): String? {
        val key = element.mechanic ?: return null
        val resolved = resolveRoute(key)
        if (resolved == null) {
            LOGGER.warn("Route '{}' tagged in F7 data is not in the routes folder (element left ungated)", key)
        }
        return resolved
    }

    /** The sprite for an icon registry name, or `null` if the name is null/unknown. */
    private fun icon(name: String?): Marker.Icon? {
        if (name == null) return null
        val found = ICONS[name]
        if (found == null) LOGGER.warn("Unknown icon name '{}' in F7 data", name)
        return found
    }

    private fun blockPos(xyz: JsonArray): BlockPos = BlockPos(xyz.get(0).asInt, xyz.get(1).asInt, xyz.get(2).asInt)

    private fun blockPos(xyz: IntArray): BlockPos = BlockPos(xyz[0], xyz[1], xyz[2])

    /** The box enclosing both vertices inclusively — the filled region drawn for a two-vertex spot. */
    private fun enclosingBox(a: BlockPos, b: BlockPos): AABB = AABB(
        minOf(a.x, b.x).toDouble(), minOf(a.y, b.y).toDouble(), minOf(a.z, b.z).toDouble(),
        (maxOf(a.x, b.x) + 1).toDouble(), (maxOf(a.y, b.y) + 1).toDouble(), (maxOf(a.z, b.z) + 1).toDouble(),
    )
}
