package org.peekaddons.skyblock.client.waypoint.marker

import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB

/**
 * One in-world [Marker] the renderer draws: a colored [box], an optional beacon-style beam, a floating
 * [label] (the renderer appends live distance), an optional [icon] sprite, and an optional proximity
 * [trigger]. Immutable value type — waypoint sets are rebuilt every tick, so these are cheap throwaways.
 * [tracer] is whether this waypoint takes part in its phase's tracer chain (gives/receives a chain line).
 */
data class Waypoint(
    override val label: String?,
    override val box: AABB,
    override val color: Int,
    override val beam: Boolean,
    override val icon: Marker.Icon?,
    override val trigger: Marker.Trigger?,
    val tracer: Boolean,
) : Marker {

    companion object {
        /** A waypoint on a single block (1×1×1 box at `pos`) with a beam, the common dungeon case. */
        @JvmOverloads
        fun block(label: String?, pos: BlockPos, color: Int, icon: Marker.Icon? = null,
                  trigger: Marker.Trigger? = null, tracer: Boolean = true): Waypoint =
            Waypoint(label, AABB(pos), color, true, icon, trigger, tracer)

        /**
         * A waypoint filling an explicit `box` (e.g. a two-vertex region), no beam, optional `icon`/`trigger`;
         * `tracer` controls whether it links into the phase's tracer chain.
         */
        fun region(label: String?, box: AABB, color: Int, icon: Marker.Icon?, trigger: Marker.Trigger?,
                   tracer: Boolean): Waypoint =
            Waypoint(label, box, color, false, icon, trigger, tracer)

        /** A waypoint over an arbitrary volume (e.g. a multi-block device), beam optional. */
        fun area(label: String?, box: AABB, color: Int, beam: Boolean): Waypoint =
            Waypoint(label, box, color, beam, null, null, true)
    }
}
