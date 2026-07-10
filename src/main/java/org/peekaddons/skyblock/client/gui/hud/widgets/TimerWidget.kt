package org.peekaddons.skyblock.client.gui.hud.widgets

import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.DungeonMechanic
import org.peekaddons.skyblock.client.dungeon.TickTimers

/**
 * The "EARLY ENTER 2" countdown. Live, it reads the EE2 [TickTimers] timer (started by Goldor's "trespass
 * into my domain" line) and is additionally gated by the local class's "Early Enter 2" toggle. `/pa dev
 * countdown` ([startTest]) fires the same countdown anywhere for testing, ignoring dungeon state and the
 * toggle.
 */
class TimerWidget : TickTimerWidget("early_enter_2", "EE2", 0.5f, 0.06f, "EARLY ENTER 2", TickTimers.EE2_TICKS) {

    override fun remainingTicks(): Int {
        // Dev test countdown takes precedence and ignores dungeon state / the toggle.
        val now = System.currentTimeMillis()
        if (now < testEndMs) return ((testEndMs - now) / MS_PER_TICK).toInt()
        // Live: only when routes.json assigns Early Enter 2 to the local class and its toggle is on.
        val localClass = SkyblockClient.dungeon().localClass()
        if (!RouteData.routeAssigned(DungeonMechanic.EARLY_ENTER_2, localClass)) return -1
        if (!PeekConfig.get().forClass(localClass).mechanicEnabled(DungeonMechanic.EARLY_ENTER_2)) {
            return -1
        }
        return TickTimers.ee2()
    }

    companion object {
        private const val COUNTDOWN_MS = 10_000L
        private const val MS_PER_TICK = 50L

        /** Wall-clock time the dev test countdown ends, or 0 when inactive. */
        private var testEndMs = 0L

        /** Starts a 10s test countdown that shows anywhere, ignoring dungeon state and the toggle. */
        @JvmStatic
        fun startTest() {
            testEndMs = System.currentTimeMillis() + COUNTDOWN_MS
        }
    }
}
