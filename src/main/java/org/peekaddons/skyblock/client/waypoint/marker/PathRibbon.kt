package org.peekaddons.skyblock.client.waypoint.marker

import net.minecraft.world.phys.Vec3

/**
 * A standalone route drawn as a flowing ribbon of chevrons (">>>>") through [points] (2+ in order, start→end)
 * in [color]. Unlike a [Waypoint] it has no box, label or beam — just the animated arrow trail. A peer of the
 * spot waypoints; the [org.peekaddons.skyblock.client.waypoint.render.WaypointRenderer] draws it.
 */
data class PathRibbon(val points: List<Vec3>, val color: Int)
