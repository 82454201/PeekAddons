package org.peekaddons.skyblock.client.gui.hud.widgets

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import java.util.Locale

/**
 * A HUD countdown for one [org.peekaddons.skyblock.client.dungeon.TickTimers] timer, shown as `LABEL: 4.8s`
 * and color-coded by how much time is left (green > 66%, yellow > 33%, else red), Odin-style. Hidden while the
 * timer is inactive. Subclasses bind it to a specific timer via [remainingTicks].
 */
abstract class TickTimerWidget protected constructor(
    id: String, name: String, defaultX: Float, defaultY: Float,
    private val label: String, private val fullTicks: Int,
) : Widget(id, name, defaultX, defaultY) {

    /** Ticks remaining on this widget's timer, or negative when it's inactive (and the widget hides). */
    protected abstract fun remainingTicks(): Int

    override fun liveText(): String? {
        val ticks = remainingTicks()
        return if (ticks < 0) null else format(ticks)
    }

    override fun liveComponent(): Component? {
        val ticks = remainingTicks()
        return if (ticks < 0) null else Component.literal(format(ticks)).withStyle(colorFor(ticks))
    }

    override fun sampleText(): String = format(fullTicks)

    private fun format(ticks: Int): String =
        label + ": " + String.format(Locale.US, "%.1fs", maxOf(0, ticks) / 20.0)

    private fun colorFor(ticks: Int): ChatFormatting {
        val fraction = if (fullTicks <= 0) 0.0 else ticks.toDouble() / fullTicks
        return when {
            fraction > 0.66 -> ChatFormatting.GREEN
            fraction > 0.33 -> ChatFormatting.YELLOW
            else -> ChatFormatting.RED
        }
    }
}
