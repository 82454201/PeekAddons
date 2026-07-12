package org.peekaddons.skyblock.client.waypoint.build

import net.minecraft.util.ARGB
import org.peekaddons.skyblock.client.config.ClassConfig
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.waypoint.marker.PathRibbon
import org.peekaddons.skyblock.client.waypoint.marker.Waypoint

/**
 * Per-tick assembly of the local class's waypoint routes from the compiled [RouteData]: each element passes
 * through the section/mechanic/time gates and is tinted with the class's configured color (recomputed per
 * tick so Chroma animates). All heavy conversion (JSON → boxes/points/messages) happened once at load; this
 * only filters and wraps.
 */
object WaypointBuilder {

    /** One phase's worth of preview waypoints, kept together so a tracer chain links only same-phase spots. */
    class PreviewGroup(
        @JvmField val phase: DungeonPhase,
        @JvmField val waypoints: List<Waypoint>,
    )

    /** The block-watch triggers for the local class in the given phase (empty if none). */
    @JvmStatic
    fun blockTriggersFor(phase: DungeonPhase, dungeonClass: DungeonClass): List<RouteData.BlockTrigger> =
        RouteData.phase(dungeonClass, phase)?.blockTriggers ?: emptyList()

    /** The timed callouts for the local class in the given phase (empty if none). */
    @JvmStatic
    fun calloutsFor(phase: DungeonPhase, dungeonClass: DungeonClass): List<RouteData.TimedCallout> =
        RouteData.phase(dungeonClass, phase)?.callouts ?: emptyList()

    /**
     * The waypoints to draw for the local class in the given boss phase, colored with the class's configured
     * color. Spots with a time window are filtered by `millisInPhase`. `sections == null` ignores section gating.
     */
    @JvmStatic
    fun forPhase(phase: DungeonPhase, dungeonClass: DungeonClass, config: ClassConfig, millisInPhase: Long,
                 sections: GoldorSections?): List<Waypoint> {
        val routes = RouteData.phase(dungeonClass, phase) ?: return emptyList()
        if (routes.spots.isEmpty()) return emptyList()
        val elapsedSec = (millisInPhase / 1000L).toInt()
        val color = ARGB.opaque(config.color.argb())
        val waypoints = ArrayList<Waypoint>(routes.spots.size)
        for (spot in routes.spots) {
            if (!elementVisible(spot, config, sections, phase)) continue
            if (spot.visibleAt(elapsedSec)) {
                waypoints.add(spot.toWaypoint(color))
            }
        }
        return waypoints
    }

    /** The standalone chevron routes for the local class in the given phase, in the class color. */
    @JvmStatic
    fun pathsFor(phase: DungeonPhase, dungeonClass: DungeonClass, config: ClassConfig,
                 sections: GoldorSections?): List<PathRibbon> {
        val routes = RouteData.phase(dungeonClass, phase) ?: return emptyList()
        if (routes.paths.isEmpty()) return emptyList()
        val color = ARGB.opaque(config.color.argb())
        val ribbons = ArrayList<PathRibbon>(routes.paths.size)
        for (path in routes.paths) {
            if (elementVisible(path, config, sections, phase)) {
                ribbons.add(PathRibbon(path.points, color))
            }
        }
        return ribbons
    }

    /**
     * Every route ribbon across all class phases for the `/pa dev` preview. The dungeon/section/time gates
     * are bypassed, but the per-class route toggles still apply — the preview is how you check a toggle.
     */
    @JvmStatic
    fun pathsForPreview(config: PeekConfig, filter: DungeonClass?): List<PathRibbon> {
        val ribbons = ArrayList<PathRibbon>()
        for ((dungeonClass, routes) in RouteData.all()) {
            if (filter != null && dungeonClass != filter) continue
            val classConfig = config.forClass(dungeonClass)
            val color = ARGB.opaque(classConfig.color.argb())
            for ((phase, phaseRoutes) in routes.phases) {
                if (!classConfig.phaseVisible(phase)) continue
                for (path in phaseRoutes.paths) {
                    if (elementVisible(path, classConfig, null, phase)) {
                        ribbons.add(PathRibbon(path.points, color))
                    }
                }
            }
        }
        return ribbons
    }

    /**
     * The shared visibility gate for a compiled element (spot, path, db-block group, label): hidden while its
     * Goldor section is not current, when its route (`the route roster`) doesn't belong in this phase, or when
     * the class has the route toggled off in the dashboard (the toggle is the only per-class gate —
     * any class may run any route, and the `/pa dev` preview honors it too, so toggling is visible there).
     * `sections == null` ignores the section gate; `config == null` bypasses the route + toggle gates.
     */
    @JvmStatic
    fun elementVisible(element: RouteData.Gated, config: ClassConfig?, sections: GoldorSections?,
                       phase: DungeonPhase): Boolean {
        if (sections != null && !sections.isVisible(element.sectionOrder)) return false
        val route = element.route ?: return true
        if (config == null) return true
        if (!RouteData.routeActive(route, phase)) return false
        return config.routeEnabled(route)
    }

    /**
     * Static route waypoints (time windows ignored) grouped by (class, phase), for the `/pa dev` preview only —
     * labels are class-prefixed so overlapping routes can be told apart. `filter` restricts to one class.
     * The per-class route toggles still apply, so toggling a route in the dashboard is visible here.
     */
    @JvmStatic
    fun allForPreview(config: PeekConfig, filter: DungeonClass?): List<PreviewGroup> {
        val groups = ArrayList<PreviewGroup>()
        for ((dungeonClass, routes) in RouteData.all()) {
            if (filter != null && dungeonClass != filter) continue
            val classConfig = config.forClass(dungeonClass)
            val color = ARGB.opaque(classConfig.color.argb())
            for ((phase, phaseRoutes) in routes.phases) {
                if (!classConfig.phaseVisible(phase)) continue
                val waypoints = phaseRoutes.spots
                    .filter { elementVisible(it, classConfig, null, phase) }
                    .map { spot -> spot.toWaypoint(color, dungeonClass.displayName() + ": " + spot.label) }
                if (waypoints.isNotEmpty()) groups.add(PreviewGroup(phase, waypoints))
            }
        }
        return groups
    }
}
