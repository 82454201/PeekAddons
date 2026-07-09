package org.peekaddons.skyblock.client.waypoint.build

import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.AABB
import org.peekaddons.skyblock.client.gui.hud.widgets.GuideWidget
import org.peekaddons.skyblock.client.waypoint.marker.Waypoint

/**
 * The Storm-phase guided sequence (Tank) — a small state machine the generic phase routing can't express. It
 * mirrors Odin's per-phase timer (Storm-spawn → `millisInPhase`) and adds two presence timers (stay on the
 * pad), an on-screen countdown to the 32s "crush" mark, and title cues.
 *
 * Timeline: CHARGE_PAD (stand on the 5×5 pad 7s) → COUNTDOWN (action-bar countdown to the 32s mark, title
 * cues in the last 3s) → CRUSH_PAD (pad reappears at 32s, stand 2s) → STAIRS ("Move to stairs!").
 */
@JvmSuppressWildcards
class StormSequence {

    private enum class Stage { CHARGE_PAD, COUNTDOWN, CRUSH_PAD, STAIRS }

    private var stage = Stage.CHARGE_PAD
    private var chargeMs = 0L
    private var crushHoldMs = 0L
    private var lastUpdateMs = 0L
    private var lastWarnShown = -1

    /** Call when (re)entering the Storm phase. */
    fun reset() {
        stage = Stage.CHARGE_PAD
        chargeMs = 0
        crushHoldMs = 0
        lastUpdateMs = System.currentTimeMillis()
        lastWarnShown = -1
    }

    /**
     * Advances the sequence and returns the waypoint(s) to draw this tick; titles and the action-bar countdown
     * are pushed to the screen directly. `phaseElapsedMs` is the time since Storm spawned; `color` is the
     * class's opaque ARGB waypoint color.
     */
    fun update(client: Minecraft, phaseElapsedMs: Long, color: Int): List<Waypoint> {
        val now = System.currentTimeMillis()
        val delta = minOf(now - lastUpdateMs, DELTA_CLAMP_MS)
        lastUpdateMs = now

        val player = client.player
        val onPad = player != null && PAD_CENTER_ZONE.contains(player.position())
        val phaseSec = (phaseElapsedMs / 1000L).toInt()

        return when (stage) {
            Stage.CHARGE_PAD -> {
                if (onPad) {
                    chargeMs += delta
                    if (chargeMs >= CHARGE_MS) stage = Stage.COUNTDOWN
                }
                val left = Math.ceil((CHARGE_MS - chargeMs) / 1000.0).toInt()
                listOf(Waypoint.area("Stand on pad (${maxOf(0, left)}s)", PAD_CENTER_BOX, color, false))
            }

            Stage.COUNTDOWN -> {
                val left = maxOf(0, CRUSH_MARK_SEC - phaseSec)
                client.gui.setOverlayMessage(Component.literal("Crush Storm in ${left}s"), false)
                if (left <= WARN_SEC && left != lastWarnShown) {
                    lastWarnShown = left
                    title("start crushing storm in: $left")
                }
                if (phaseSec >= CRUSH_MARK_SEC) {
                    stage = Stage.CRUSH_PAD
                    crushHoldMs = 0
                }
                listOf(Waypoint.area("Purple Pad", PURPLE_PAD, color, true))
            }

            Stage.CRUSH_PAD -> {
                if (onPad) {
                    crushHoldMs += delta
                    if (crushHoldMs >= CRUSH_HOLD_MS) {
                        stage = Stage.STAIRS
                        title("Move to stairs!")
                    }
                }
                listOf(Waypoint.area("Crush Storm!", PAD_CENTER_BOX, color, false))
            }

            Stage.STAIRS -> listOf(Waypoint.area("Purple Stairs", PURPLE_STAIRS, color, true))
        }
    }

    @JvmSuppressWildcards
    companion object {
        // --- positions (Tank; the pad is a fixed room location) ---
        /** 5×5 pad outline, centered on block (114,170,94) — x∈[112,116], z∈[92,96]. */
        private val PAD_CENTER_BOX = AABB(112.0, 170.0, 92.0, 117.0, 171.0, 97.0)

        /** Generous volume for "standing on the pad" (a bit taller than the outline). */
        private val PAD_CENTER_ZONE = AABB(112.0, 168.0, 92.0, 117.0, 173.0, 97.0)
        private val PURPLE_PAD = AABB(BlockPos(108, 170, 94))
        private val PURPLE_STAIRS = AABB(BlockPos(100, 168, 92))

        // --- timings ---
        private const val CHARGE_MS = 7_000L // stay on the pad to start
        private const val CRUSH_HOLD_MS = 2_000L // stay on the pad after the 32s mark
        private const val CRUSH_MARK_SEC = 32 // the phase-time "crush" mark
        private const val WARN_SEC = 3 // "start crushing storm in:" window
        private const val DELTA_CLAMP_MS = 250L // ignore big gaps (pause/lag) in presence timing

        /** The Storm sequence's fixed spots, all at once, for the `/pa dev` singleplayer preview. */
        @JvmStatic
        fun previewWaypoints(color: Int): List<Waypoint> = listOf(
            Waypoint.area("Tank Storm: Pad center", PAD_CENTER_BOX, color, false),
            Waypoint.area("Tank Storm: Purple Pad", PURPLE_PAD, color, true),
            Waypoint.area("Tank Storm: Purple Stairs", PURPLE_STAIRS, color, true),
        )

        private fun title(text: String) = GuideWidget.show(text)
    }
}
