package org.peekaddons.skyblock.client.gui.hud.widgets

import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.dungeon.TickTimers
import kotlin.math.ceil

/**
 * The "EARLY ENTER 2" countdown ("EARLY ENTER 2: 10s" counting down to "1s"). Live, it reads the EE2
 * [TickTimers] timer (started by Goldor's "trespass into my domain" line) and is gated by the local class's
 * "Early Enter 2" toggle. `/pa dev countdown` ([startTest]) fires the same countdown anywhere for testing.
 */
class TimerWidget : Widget("early_enter_2", "Timer", 0.5f, 0.06f) {

    override fun sampleText(): String = "$LABEL: 10s"

    override fun liveText(): String? {
        val remaining = remainingSeconds()
        return if (remaining == null) null else "$LABEL: ${remaining}s"
    }

    companion object {
        private const val COUNTDOWN_MS = 10_000L
        private const val LABEL = "EARLY ENTER 2"

        /** Wall-clock time the dev test countdown ends, or 0 when inactive. */
        private var testEndMs = 0L

        /** Starts a 10s test countdown that shows anywhere, ignoring dungeon state and the toggle. */
        @JvmStatic
        fun startTest() {
            testEndMs = System.currentTimeMillis() + COUNTDOWN_MS
        }

        /** Seconds left to show (10 down to 1), or `null` when the countdown shouldn't be drawn. */
        private fun remainingSeconds(): Int? {
            // Dev test countdown takes precedence and ignores dungeon state / the toggle.
            val now = System.currentTimeMillis()
            if (now < testEndMs) return ceil((testEndMs - now) / 1000.0).toInt()
            // Live: only when the local class has Early Enter 2 enabled.
            val dungeon = SkyblockClient.dungeon()
            if (!PeekConfig.get().forClass(dungeon.localClass()).earlyEnter2) return null
            val ticks = TickTimers.ee2()
            if (ticks < 0) return null
            return ceil(ticks / 20.0).toInt() // 10 down to 1
        }
    }
}
