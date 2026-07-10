package org.peekaddons.skyblock.client.gui.hud.widgets

import org.peekaddons.skyblock.client.dungeon.TickTimers

/** Countdown to Storm's Thunder Strike (the lightning AOE). See [TickTimers]. */
class ThunderWidget : TickTimerWidget("thunder", "Thunder", 0.5f, 0.10f, "THUNDER", TickTimers.THUNDER_TICKS) {
    override fun remainingTicks(): Int = TickTimers.thunder()
}
