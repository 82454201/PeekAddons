package org.peekaddons.skyblock.client.waypoint.build

import net.minecraft.core.BlockPos
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB

/**
 * The Goldor death barriers — the lethal zones Hypixel spawns over the section corridors when the
 * Goldor phase STARTS (they do not exist earlier in the fight, so Maxor/Storm routes cross these
 * coordinates freely) — each paired with the section-door block region cleared when that door opens,
 * which removes its zone. Hardcoded on purpose (fixed Hypixel boss-room geometry, not a route to
 * edit); the engine accordingly only evaluates them during BOSS_GOLDOR or in the explicit
 * verification modes. [tick] watches the doors and
 * retires a barrier once its door has been seen standing and then turned entirely to air (the same
 * arm-then-fire latch as the route block triggers, so an unloaded chunk reading as air can't falsely
 * open a door). The renderer ticks the watches and checks the player against the still-lethal barriers
 * to drive the "Death zone alert" HUD widget + vignette, and `/pa dev deathbarrier` toggles drawing the
 * live boxes in-world to verify bounds and door wiring in place.
 */
object DeathBarriers {

    /** One lethal region and the section-door block region (inclusive corners) whose removal retires it. */
    private class Barrier(val box: AABB, private val doorA: BlockPos, private val doorB: BlockPos) {

        /** The door has been seen standing (any door block non-air) since the last [reset]. */
        private var doorSeen = false

        /** Whether the barrier still kills: its door hasn't been seen standing and then removed. */
        var lethal = true
            private set

        fun tick(level: Level) {
            // Skip unloaded door chunks: the region would read as all-air and falsely open the door.
            if (!level.hasChunkAt(doorA) || !level.hasChunkAt(doorB)) return
            var allAir = true
            for (pos in BlockPos.betweenClosed(doorA, doorB)) {
                if (!level.getBlockState(pos).isAir) {
                    allAir = false
                    break
                }
            }
            if (!allAir) doorSeen = true
            // Recomputed, not latched: door blocks re-placed in a test world re-arm the barrier.
            lethal = !(doorSeen && allAir)
        }

        fun reset() {
            doorSeen = false
            lethal = true
        }
    }

    /**
     * The barriers as enclosing boxes of their inclusive block corners, each watching the section door
     * whose opening removes it: the s2 door frees the northern corridor, the s3 door the western one,
     * and the s4 door the southern stretch beyond it.
     */
    private val BARRIERS: List<Barrier> = listOf(
        Barrier(box(110, 105, 122, 18, 153, 142), BlockPos(104, 122, 123), BlockPos(96, 125, 123)),
        Barrier(box(17, 153, 142, -1, 105, 50), BlockPos(17, 122, 128), BlockPos(17, 125, 136)),
        Barrier(box(-1, 105, 49, 91, 153, 29), BlockPos(4, 122, 49), BlockPos(12, 125, 49)),
    )

    private var shown = false

    /** Whether `/pa dev deathbarrier` currently has the barrier boxes drawn in-world. */
    @JvmStatic
    fun shown(): Boolean = shown

    /** Flips the in-world barrier drawing; returns the new state. Wired to `/pa dev deathbarrier`. */
    @JvmStatic
    fun toggle(): Boolean {
        shown = !shown
        return shown
    }

    /** Advances every barrier's door watch; call once per tick whenever the barriers are live. */
    @JvmStatic
    fun tick(level: Level) {
        for (barrier in BARRIERS) barrier.tick(level)
    }

    /** Whether the box (the player's bounding box) is inside any still-lethal barrier. */
    @JvmStatic
    fun intersects(box: AABB): Boolean = BARRIERS.any { it.lethal && it.box.intersects(box) }

    /** The still-lethal barrier boxes, for the `/pa dev deathbarrier` in-world drawing. */
    @JvmStatic
    fun lethalBoxes(): List<AABB> = BARRIERS.filter { it.lethal }.map { it.box }

    /** Re-arms every door watch, making all barriers lethal again until their doors are re-opened. */
    @JvmStatic
    fun reset() {
        for (barrier in BARRIERS) barrier.reset()
    }

    /** The box enclosing two opposite block corners, both inclusive. */
    private fun box(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int): AABB = AABB(
        minOf(x1, x2).toDouble(), minOf(y1, y2).toDouble(), minOf(z1, z2).toDouble(),
        (maxOf(x1, x2) + 1).toDouble(), (maxOf(y1, y2) + 1).toDouble(), (maxOf(z1, z2) + 1).toDouble(),
    )
}
