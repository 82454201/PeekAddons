package org.peekaddons.skyblock.client.waypoint.marker

import net.minecraft.core.BlockPos
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.AABB

/**
 * A single block to mine with the Dungeon Breaker, drawn as a plain in-world highlight (a colored box +
 * translucent Haste sprite). Deliberately simpler than a [Waypoint]: no beam, floating label, path, or tracer
 * chain — just the highlight. The fixed F7/M7 set lives in
 * [org.peekaddons.skyblock.client.waypoint.build.DungeonBreakerBlockBuilder].
 */
data class DungeonBreakerBlock(override val box: AABB, override val color: Int) : Marker {

    override val icon: Marker.Icon get() = HASTE_ICON
    override val iconArgb: Int get() = HASTE_ICON_ARGB

    companion object {
        /** The vanilla Haste mob-effect sprite shown on every Dungeon Breaker block (18×18). */
        @JvmField
        val HASTE_ICON = Marker.Icon(Identifier.parse("minecraft:textures/mob_effect/haste.png"), 18)

        /** Tint for the Haste sprite: white at 25% alpha, so it draws translucent. */
        const val HASTE_ICON_ARGB = 0x40FFFFFF

        /** A highlight on the single block at `pos`. */
        fun at(pos: BlockPos, color: Int): DungeonBreakerBlock = DungeonBreakerBlock(AABB(pos), color)
    }
}
