package org.peekaddons.skyblock.client.data

import com.google.gson.JsonArray
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonMechanic
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.waypoint.marker.Marker
import org.peekaddons.skyblock.client.waypoint.marker.Waypoint
import org.slf4j.LoggerFactory
import java.util.EnumMap
import java.util.EnumSet

/**
 * The compiled, render-ready form of the F7 data. [JSONDataLoader] parses the per-class files into [JSONData]
 * POJOs and hands them to [compile], which converts everything heavy exactly once per (re)load — positions to
 * [AABB]s/[Vec3]s, `parts`/`guide` keys to [Component]s, mechanic tokens to [DungeonMechanic]s, db-block boxes
 * to per-block [AABB] lists. The per-tick builders then only gate-filter and tint, instead of re-walking Gson
 * trees and rebuilding components 20×/second.
 */
object RouteData {

    private val LOGGER = LoggerFactory.getLogger("skyblock/data")

    /** Named sprite registry referenced by `"icon"` in the JSON (raw texture paths stay here). */
    private val ICONS: Map<String, Marker.Icon> = mapOf(
        "JUMP_BOOST" to Marker.Icon(Identifier.parse("minecraft:textures/mob_effect/jump_boost.png"), 18),
        "BLAZE_ROD" to Marker.Icon(Identifier.parse("minecraft:textures/item/blaze_rod.png"), 16),
        "HASTE" to Marker.Icon(Identifier.parse("minecraft:textures/mob_effect/haste.png"), 18),
        "SPEED" to Marker.Icon(Identifier.parse("minecraft:textures/mob_effect/speed.png"), 18),
    )

    @Volatile
    private var classes: Map<DungeonClass, ClassRoutes> = emptyMap()

    // --- compiled types --------------------------------------------------------------------------

    /**
     * The gates shared by every placed element (spot, path, db-block group, label): the Goldor section it
     * belongs to (`0` = always) and the mechanic it's tagged with (`null` = untagged, never mechanic-gated).
     */
    open class Gated internal constructor(
        @JvmField val sectionOrder: Int,
        @JvmField val mechanic: DungeonMechanic?,
    )

    /** A compiled route waypoint spot; [toWaypoint] wraps it in the class color for one tick's draw list. */
    class Spot internal constructor(
        sectionOrder: Int, mechanic: DungeonMechanic?,
        @JvmField val label: String?,
        @JvmField val box: AABB,
        /** True for a two-vertex region (drawn beamless); false for a single-block spot (with beam). */
        @JvmField val isRegion: Boolean,
        @JvmField val fromSec: Int,
        @JvmField val untilSec: Int,
        @JvmField val icon: Marker.Icon?,
        @JvmField val trigger: Marker.Trigger?,
        @JvmField val tracer: Boolean,
    ) : Gated(sectionOrder, mechanic) {

        /** Whether the spot's time window covers `elapsedSec` seconds into its phase. */
        fun visibleAt(elapsedSec: Int): Boolean = elapsedSec in fromSec until untilSec

        fun toWaypoint(color: Int): Waypoint = toWaypoint(color, label)

        /** As [toWaypoint], with the label overridden (the `/pa dev` preview prefixes the class name). */
        fun toWaypoint(color: Int, label: String?): Waypoint =
            Waypoint(label, box, color, !isRegion, icon, trigger, tracer)
    }

    /** A compiled chevron-ribbon route: the polyline points, ready to draw. */
    class PathRoute internal constructor(
        sectionOrder: Int, mechanic: DungeonMechanic?,
        @JvmField val points: List<Vec3>,
    ) : Gated(sectionOrder, mechanic)

    /** A timed callout: [message] shows on the Guide widget [atSec] seconds into the phase, once per [key]. */
    class TimedCallout internal constructor(
        @JvmField val key: String,
        @JvmField val atSec: Int,
        @JvmField val message: Component,
    )

    /** One JSON db-block box, expanded to its per-block highlight [boxes]. */
    class DbBlocks internal constructor(
        sectionOrder: Int, mechanic: DungeonMechanic?,
        /** Drawn red while its mechanic's countdown runs, green once ended (Early Enter 2 only). */
        @JvmField val followsCountdown: Boolean,
        @JvmField val boxes: List<AABB>,
    ) : Gated(sectionOrder, mechanic)

    /** An in-world text label, anchored at the [center] of its block. */
    class TextLabel internal constructor(
        sectionOrder: Int, mechanic: DungeonMechanic?,
        @JvmField val text: String?,
        @JvmField val center: Vec3,
    ) : Gated(sectionOrder, mechanic)

    /** One phase's compiled route data for a class. */
    class PhaseRoutes internal constructor(
        @JvmField val spots: List<Spot>,
        @JvmField val paths: List<PathRoute>,
        @JvmField val callouts: List<TimedCallout>,
        @JvmField val dbBlocks: List<DbBlocks>,
        @JvmField val labels: List<TextLabel>,
    )

    /** One class's compiled routes, plus every mechanic its file references (for the dashboard toggles). */
    class ClassRoutes internal constructor(
        @JvmField val phases: MutableMap<DungeonPhase, PhaseRoutes>,
        @JvmField val mechanics: Set<DungeonMechanic>,
    )

    // --- queries ---------------------------------------------------------------------------------

    /** Every loaded class's compiled routes. */
    @JvmStatic
    fun all(): Map<DungeonClass, ClassRoutes> = classes

    /** The compiled routes for a class + phase, or `null` if there are none. */
    @JvmStatic
    fun phase(dungeonClass: DungeonClass, phase: DungeonPhase): PhaseRoutes? =
        classes[dungeonClass]?.phases?.get(phase)

    /** Every mechanic tagged anywhere in the class's file, in enum order (the dashboard toggle roster). */
    @JvmStatic
    fun mechanics(dungeonClass: DungeonClass): Set<DungeonMechanic> =
        classes[dungeonClass]?.mechanics ?: emptySet()

    // --- route assignments (routes.json) ----------------------------------------------------------

    /** One `routes.json` entry, compiled: the classes that run the route and the phases it shows in. */
    class RouteAssignment internal constructor(
        @JvmField val classes: Set<DungeonClass>,
        @JvmField val phases: Set<DungeonPhase>,
    )

    /** A compiled route: its assignment plus its own shared elements (stamped with the route's mechanic). */
    private class CompiledRoute(val assignment: RouteAssignment, val elements: PhaseRoutes)

    @Volatile
    private var routeDefs: Map<DungeonMechanic, CompiledRoute> = emptyMap()

    /**
     * Compiles `routes.json` — assignments AND each route's own elements. Called by [JSONDataLoader] on
     * init/reload, before [compile] (which overlays the elements). Unknown names warn + drop.
     */
    @JvmStatic
    fun compileRoutes(data: RoutesData) {
        val compiled = EnumMap<DungeonMechanic, CompiledRoute>(DungeonMechanic::class.java)
        for ((key, def) in data) {
            val mechanic = DungeonMechanic.fromKey(key)
            if (mechanic == null) {
                LOGGER.warn("routes.json: unknown route key '{}'", key)
                continue
            }
            val routeClasses = EnumSet.noneOf(DungeonClass::class.java)
            for (name in def.classes) {
                val cls = DungeonClass.fromText(name)
                if (cls.isKnown()) routeClasses.add(cls)
                else LOGGER.warn("routes.json: unknown class '{}' in route '{}'", name, key)
            }
            val routePhases = EnumSet.noneOf(DungeonPhase::class.java)
            for (name in def.bosses) {
                val phase = DungeonPhase.fromBossName(name)
                if (phase != DungeonPhase.NONE) routePhases.add(phase)
                else LOGGER.warn("routes.json: unknown boss '{}' in route '{}'", name, key)
            }
            // Whatever the elements were tagged with, a route's own elements carry the route's mechanic.
            stampMechanic(def.elements, mechanic)
            compiled[mechanic] = CompiledRoute(
                RouteAssignment(routeClasses, routePhases),
                compilePhase(def.elements, EnumSet.noneOf(DungeonMechanic::class.java)),
            )
        }
        routeDefs = compiled
    }

    private fun stampMechanic(elements: JSONData.PhaseData, mechanic: DungeonMechanic) {
        val key = mechanic.jsonKey()
        for (e in elements.spots) e.mechanic = key
        for (e in elements.paths) e.mechanic = key
        for (e in elements.dbBlocks) e.mechanic = key
        for (e in elements.labels) e.mechanic = key
    }

    /**
     * Whether the route governing `mechanic` shows for `dungeonClass` in `phase`. A mechanic without a
     * `routes.json` entry is ungoverned and stays active wherever its elements are placed.
     */
    @JvmStatic
    fun routeActive(mechanic: DungeonMechanic, dungeonClass: DungeonClass, phase: DungeonPhase): Boolean {
        val route = routeDefs[mechanic]?.assignment ?: return true
        return dungeonClass in route.classes && phase in route.phases
    }

    /** Whether the route governing `mechanic` is assigned to `dungeonClass` at all (any phase). */
    @JvmStatic
    fun routeAssigned(mechanic: DungeonMechanic, dungeonClass: DungeonClass): Boolean {
        val route = routeDefs[mechanic]?.assignment ?: return true
        return dungeonClass in route.classes
    }

    /**
     * The dashboard "Routes" toggle roster for a class: every route `routes.json` assigns to it, plus any
     * ungoverned mechanic the class's own data still tags (so its toggle stays reachable).
     */
    @JvmStatic
    fun dashboardRoutes(dungeonClass: DungeonClass): Set<DungeonMechanic> {
        val out = EnumSet.noneOf(DungeonMechanic::class.java)
        for ((mechanic, route) in routeDefs) {
            if (dungeonClass in route.assignment.classes) out.add(mechanic)
        }
        for (mechanic in mechanics(dungeonClass)) {
            if (mechanic !in routeDefs) out.add(mechanic)
        }
        return out
    }

    // --- compilation (once per load/reload) --------------------------------------------------------

    /**
     * Replaces the compiled data from freshly loaded POJOs, then overlays each `routes.json` route's shared
     * elements onto every class × phase it is assigned to. Called by [JSONDataLoader] on init/reload, AFTER
     * [compileRoutes].
     */
    @JvmStatic
    fun compile(loaded: Map<DungeonClass, JSONData.ClassData>) {
        val compiled = EnumMap<DungeonClass, ClassRoutes>(DungeonClass::class.java)
        for ((dungeonClass, classData) in loaded) {
            compiled[dungeonClass] = compileClass(classData)
        }
        overlayRouteElements(compiled)
        classes = compiled
    }

    /** Appends each route's shared elements to every assigned class × phase (route callouts are ignored). */
    private fun overlayRouteElements(compiled: EnumMap<DungeonClass, ClassRoutes>) {
        for (route in routeDefs.values) {
            val el = route.elements
            if (el.spots.isEmpty() && el.paths.isEmpty() && el.dbBlocks.isEmpty() && el.labels.isEmpty()) continue
            for (dungeonClass in route.assignment.classes) {
                val classRoutes = compiled.getOrPut(dungeonClass) {
                    ClassRoutes(EnumMap(DungeonPhase::class.java), EnumSet.noneOf(DungeonMechanic::class.java))
                }
                for (phase in route.assignment.phases) {
                    val existing = classRoutes.phases[phase]
                    classRoutes.phases[phase] = if (existing == null) {
                        PhaseRoutes(el.spots, el.paths, emptyList(), el.dbBlocks, el.labels)
                    } else {
                        PhaseRoutes(
                            existing.spots + el.spots,
                            existing.paths + el.paths,
                            existing.callouts,
                            existing.dbBlocks + el.dbBlocks,
                            existing.labels + el.labels,
                        )
                    }
                }
            }
        }
    }

    private fun compileClass(data: JSONData.ClassData): ClassRoutes {
        val phases = EnumMap<DungeonPhase, PhaseRoutes>(DungeonPhase::class.java)
        val mechanics = EnumSet.noneOf(DungeonMechanic::class.java)
        for ((phase, phaseData) in data.phases) {
            phases[phase] = compilePhase(phaseData, mechanics)
        }
        return ClassRoutes(phases, mechanics)
    }

    /** Compiles one phase-shaped element body (also the shape of a route's own elements). */
    private fun compilePhase(phaseData: JSONData.PhaseData, mechanics: MutableSet<DungeonMechanic>): PhaseRoutes =
        PhaseRoutes(
            phaseData.spots.mapNotNull { compileSpot(it, mechanics) },
            phaseData.paths.mapNotNull { compilePath(it, mechanics) },
            phaseData.callouts.mapNotNull(::compileCallout),
            phaseData.dbBlocks.mapNotNull { compileDbBlocks(it, mechanics) },
            phaseData.labels.mapNotNull { compileLabel(it, mechanics) },
        )

    private fun compileSpot(spot: JSONData.SpotData, used: MutableSet<DungeonMechanic>): Spot? {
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
            spot.sectionOrder, mechanic(spot, used), spot.label, box, isRegion,
            spot.fromSec ?: 0, spot.untilSec ?: Int.MAX_VALUE,
            icon(spot.icon), JSONDataLoader.trigger(spot.trigger), spot.tracer,
        )
    }

    private fun compilePath(path: JSONData.PathData, used: MutableSet<DungeonMechanic>): PathRoute? {
        if (path.points.size < 2) return null // a ribbon needs at least one segment
        return PathRoute(path.sectionOrder, mechanic(path, used),
            path.points.map { Vec3.atCenterOf(blockPos(it)) })
    }

    private fun compileCallout(callout: JSONData.CalloutData): TimedCallout? {
        val key = callout.guide ?: return null // no guide key, nothing to show
        return TimedCallout(key, callout.atSec, JSONDataLoader.timedMessage(key, key))
    }

    private fun compileDbBlocks(box: JSONData.BoxData, used: MutableSet<DungeonMechanic>): DbBlocks? {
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
        return DbBlocks(box.sectionOrder, mechanic(box, used), box.followsCountdown, boxes)
    }

    private fun compileLabel(label: JSONData.LabelData, used: MutableSet<DungeonMechanic>): TextLabel? {
        val pos = label.pos
        if (pos == null) {
            LOGGER.warn("Label '{}' has no pos in F7 data; skipped", label.text)
            return null
        }
        return TextLabel(label.sectionOrder, mechanic(label, used), label.text, Vec3.atCenterOf(blockPos(pos)))
    }

    /** Resolves an element's mechanic token, recording it in `used`; unknown tokens stay ungated. */
    private fun mechanic(element: JSONData.Element, used: MutableSet<DungeonMechanic>): DungeonMechanic? {
        val key = element.mechanic ?: return null
        val resolved = DungeonMechanic.fromKey(key)
        if (resolved == null) {
            LOGGER.warn("Unknown mechanic '{}' in F7 data (element left ungated)", key)
            return null
        }
        used.add(resolved)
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
