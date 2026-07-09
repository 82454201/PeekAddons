package org.peekaddons.skyblock.client.waypoint.marker

import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/**
 * A colored box in the world, optionally decorated with an icon, floating label, beam, and/or a proximity
 * trigger. Both [Waypoint] and [DungeonBreakerBlock] implement this, so the
 * [org.peekaddons.skyblock.client.waypoint.render.WaypointRenderer] has a single draw path and icon collector
 * instead of one per type. (The animated chevron routes are a separate peer type, [PathRibbon].)
 *
 * [box] and [color] are the only required members (a plain highlight box); every decoration has a default so
 * a marker opts in only to what it needs.
 */
interface Marker {

    /** The box to highlight (stroke + translucent fill). */
    val box: AABB

    /** Packed ARGB; the renderer derives its stroke/fill (and beam) alphas from it. */
    val color: Int

    /** Whether a beacon-style beam rises from the box. */
    val beam: Boolean get() = false

    /** An optional sprite drawn at [center] by the icon overlay (the gizmo engine can't draw textures). */
    val icon: Icon? get() = null

    /** Tint multiplied into the [icon] sprite (`0xFFFFFFFF` = as-is; db-blocks override). */
    val iconArgb: Int get() = 0xFFFFFFFF.toInt()

    /** An optional proximity trigger that fires a guide message while the player is inside the box. */
    val trigger: Trigger? get() = null

    /** A floating billboard label (the renderer appends live distance); `null` for none. */
    val label: String? get() = null

    /** Center of the box — where the label floats, the icon anchors, and distance is measured. */
    val center: Vec3 get() = box.center

    /**
     * Where a connecting tracer chain meets this marker: the box center for a normal 1×1 box, but the
     * bottom-center for a wider-than-one-block region, so a path leads into the middle and base of a filled
     * two-vertex box rather than its mid-air center.
     */
    val connectPoint: Vec3
        get() {
            val b = box
            val wide = (b.maxX - b.minX) > 1.0 || (b.maxY - b.minY) > 1.0 || (b.maxZ - b.minZ) > 1.0
            return if (wide) Vec3(b.center.x, b.minY, b.center.z) else b.center
        }

    /** Whether this marker carries an [icon] sprite to draw as a HUD overlay. */
    val hasIcon: Boolean get() = icon != null

    /** A sprite drawn at a marker: its texture and the texture's native (square) pixel size. */
    data class Icon(val texture: Identifier, val size: Int)

    /**
     * A containment trigger: while the player is inside the marker box, the renderer shows [message] once on
     * the Guide HUD (re-arming on exit). [callout] is party-chat text auto-sent as `/pc <callout>` on reaching
     * the box (once per entry, if callouts are enabled); `null` for no callout.
     */
    data class Trigger(val message: Component, val callout: String?)
}
