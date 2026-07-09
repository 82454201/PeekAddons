package org.peekaddons.skyblock.client.gui.hud.widgets

import org.peekaddons.skyblock.client.dungeon.TickTimers

/** PY ("purple-yellow"): the Tank's purple-pillar timing for Storm's Thunder Strike. See [TickTimers]. */
class PyWidget : TickTimerWidget("py", "Timer", 0.5f, 0.14f, "PY", TickTimers.PY_TICKS) {
    override fun remainingTicks(): Int = TickTimers.py()
}
