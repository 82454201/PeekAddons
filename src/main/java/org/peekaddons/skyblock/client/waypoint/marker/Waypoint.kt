package org.peekaddons.skyblock.client.waypoint.marker

import net.minecraft.world.phys.AABB

/**
 * One in-world [Marker] the renderer draws: a colored [box], an optional beacon-style beam, a floating
 * [label] (the renderer appends live distance), an optional [icon] sprite, and an optional proximity
 * [trigger]. Immutable value type — waypoint sets are rebuilt every tick from the compiled route data, so
 * these are cheap throwaways. [tracer] is whether this waypoint takes part in its phase's tracer chain
 * (gives/receives a chain line); [route] is the chain's group — lines never link across routes.
 */
data class Waypoint(
    override val label: String?,
    override val box: AABB,
    override val color: Int,
    override val beam: Boolean,
    override val icon: Marker.Icon?,
    override val trigger: Marker.Trigger?,
    val tracer: Boolean,
    /** The route id this waypoint belongs to (route-roster key); `null` = the class's own untagged spots. */
    val route: String? = null,
) : Marker {

    companion object {
        /** A waypoint over an arbitrary volume (e.g. a multi-block device), beam optional. */
        fun area(label: String?, box: AABB, color: Int, beam: Boolean): Waypoint =
            Waypoint(label, box, color, beam, null, null, true)
    }
}
