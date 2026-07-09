package org.peekaddons.skyblock.client.waypoint.build

import net.minecraft.util.ARGB
import net.minecraft.world.phys.Vec3
import org.peekaddons.skyblock.client.config.ClassConfig
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONData
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.waypoint.marker.PathRibbon
import org.peekaddons.skyblock.client.waypoint.marker.Waypoint

/**
 * The per-class, per-phase waypoint routes for the F7/M7 Wither King boss. The coordinates live in editable
 * JSON (loaded by [JSONDataLoader]); this object turns the loaded [JSONData] into [Waypoint]s for the current
 * class/phase, which `WaypointRenderer` draws.
 */
@JvmSuppressWildcards
object WaypointBuilder {

    /** A timed callout: the guide `timedMessages` key to show, `atSec` seconds into its phase. */
    class Callout(
        @get:JvmName("message") val message: String?,
        @get:JvmName("atSec") val atSec: Int,
    )

    /** One phase's worth of preview waypoints, kept together so a tracer chain links only same-phase spots. */
    @JvmSuppressWildcards
    class PreviewGroup(
        @get:JvmName("phase") val phase: DungeonPhase,
        @get:JvmName("waypoints") val waypoints: List<Waypoint>,
    )

    /** The timed callouts for the local class in the given phase (empty if none). */
    @JvmStatic
    fun calloutsFor(phase: DungeonPhase, dungeonClass: DungeonClass): List<Callout> {
        val phaseData = JSONData.phase(dungeonClass, phase) ?: return emptyList()
        return phaseData.callouts.map { Callout(it.guide, it.atSec) }
    }

    /**
     * The waypoints to draw for the local class in the given boss phase, colored with the class's configured
     * color. Spots with a time window are filtered by `millisInPhase`. `sections == null` ignores section gating.
     */
    @JvmStatic
    fun forPhase(phase: DungeonPhase, dungeonClass: DungeonClass, config: ClassConfig, millisInPhase: Long,
                 sections: GoldorSections?): List<Waypoint> {
        val phaseData = JSONData.phase(dungeonClass, phase) ?: return emptyList()
        if (phaseData.spots.isEmpty()) return emptyList()
        val elapsedSec = (millisInPhase / 1000L).toInt()
        val color = ARGB.opaque(config.color.argb())
        val waypoints = ArrayList<Waypoint>(phaseData.spots.size)
        for (spot in phaseData.spots) {
            if (!elementVisible(spot, config, sections)) continue
            if (visibleAt(spot, elapsedSec)) {
                waypoints.add(toWaypoint(spot, color))
            }
        }
        return waypoints
    }

    /** The standalone chevron routes for the local class in the given phase, in the class color. */
    @JvmStatic
    fun pathsFor(phase: DungeonPhase, dungeonClass: DungeonClass, config: ClassConfig,
                 sections: GoldorSections?): List<PathRibbon> {
        val phaseData = JSONData.phase(dungeonClass, phase) ?: return emptyList()
        if (phaseData.paths.isEmpty()) return emptyList()
        val color = ARGB.opaque(config.color.argb())
        val ribbons = ArrayList<PathRibbon>()
        for (path in phaseData.paths) {
            if (elementVisible(path, config, sections)) {
                addRibbon(path, color, ribbons)
            }
        }
        return ribbons
    }

    /** Every route ribbon across all class phases for the `/pa dev` preview (gates bypassed like spots). */
    @JvmStatic
    fun pathsForPreview(config: PeekConfig, filter: DungeonClass?): List<PathRibbon> {
        val ribbons = ArrayList<PathRibbon>()
        for ((dungeonClass, classData) in JSONData.all()) {
            if (filter != null && dungeonClass != filter) continue
            val classConfig = config.forClass(dungeonClass)
            val color = ARGB.opaque(classConfig.color.argb())
            for ((phase, phaseData) in classData.phases) {
                if (!classConfig.phaseVisible(phase)) continue
                for (path in phaseData.paths) {
                    addRibbon(path, color, ribbons)
                }
            }
        }
        return ribbons
    }

    /** Adds a ribbon for `path` in `color` (skipped if it has fewer than 2 points). */
    private fun addRibbon(path: JSONData.PathData, color: Int, out: MutableList<PathRibbon>) {
        if (path.points.size < 2) return
        val points = path.points.map { Vec3.atCenterOf(JSONDataLoader.pos(it)) }
        out.add(PathRibbon(points, color))
    }

    /**
     * The shared visibility gate for an element (a spot or a path): hidden while its section is not current,
     * or when tagged with a mechanic this class isn't running. `sections == null` (the preview) ignores it.
     */
    private fun elementVisible(element: JSONData.Element, config: ClassConfig, sections: GoldorSections?): Boolean {
        if (sections != null && !sections.isVisible(element.sectionOrder)) return false
        return config.allowsMechanic(element.mechanic)
    }

    /**
     * Static route waypoints (time windows ignored) grouped by (class, phase), for the `/pa dev` preview only —
     * labels are class-prefixed so overlapping routes can be told apart. `filter` restricts to one class.
     */
    @JvmStatic
    fun allForPreview(config: PeekConfig, filter: DungeonClass?): List<PreviewGroup> {
        val groups = ArrayList<PreviewGroup>()
        for ((dungeonClass, classData) in JSONData.all()) {
            if (filter != null && dungeonClass != filter) continue
            val classConfig = config.forClass(dungeonClass)
            val color = ARGB.opaque(classConfig.color.argb())
            for ((phase, phaseData) in classData.phases) {
                if (!classConfig.phaseVisible(phase)) continue
                val waypoints = phaseData.spots.map { spot ->
                    toWaypoint(spot, color, dungeonClass.displayName() + ": " + spot.label)
                }
                groups.add(PreviewGroup(phase, waypoints))
            }
        }
        return groups
    }

    private fun toWaypoint(spot: JSONData.SpotData, color: Int): Waypoint = toWaypoint(spot, color, spot.label)

    private fun toWaypoint(spot: JSONData.SpotData, color: Int, label: String?): Waypoint {
        val span = JSONDataLoader.posSpan(spot.pos!!)
        val icon = JSONDataLoader.icon(spot.icon)
        val trigger = JSONDataLoader.trigger(spot.trigger)
        // A two-vertex spot fills the box between the vertices; a single vertex is a block.
        return if (span.isPair) {
            Waypoint.region(label, span.aabb(), color, icon, trigger, spot.tracer)
        } else {
            Waypoint.block(label, span.anchor(), color, icon, trigger, spot.tracer)
        }
    }

    private fun visibleAt(spot: JSONData.SpotData, elapsedSec: Int): Boolean {
        val from = spot.fromSec ?: 0
        val untilSec = spot.untilSec ?: Int.MAX_VALUE
        return elapsedSec in from until untilSec
    }
}
