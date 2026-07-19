package org.peekaddons.skyblock.client.gui.hud.widgets

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.config.PeekConfig

/**
 * The "Death zone alert" widget: a flashing warning shown while the player is inside one of the hardcoded
 * [org.peekaddons.skyblock.client.waypoint.build.DeathBarriers] boxes during Goldor. The waypoint engine
 * re-checks the barriers every tick and pushes the result via [setInZone]; the alert clears itself when
 * the pushes stop (fight left, mod disabled), so no explicit reset is needed.
 */
class DeathZoneWidget : Widget("deathZone", "Death zone alert", 0.5f, 0.1f) {

    override fun sampleText(): String = TEXT_STRING

    override fun liveComponent(): Component? {
        val cfg = PeekConfig.get().deathBarrier
        return if (cfg.enabled && cfg.widget && inZone()) TEXT else null
    }

    // Flashes between full and dimmed red, staying legible on both beats (never fully off).
    override fun color(): Int =
        if ((System.currentTimeMillis() / BLINK_MS) % 2L == 0L) 0xFFFF3B3B.toInt() else 0xFFB03030.toInt()

    // Steady dark backing box; only the text flashes.
    override fun background(): Int = 0xA0000000.toInt()

    companion object {
        private const val TEXT_STRING = "⚠ YOU ARE IN THE DEATH ZONE ⚠"

        private val TEXT: Component = Component.literal(TEXT_STRING).withStyle(ChatFormatting.BOLD)

        /** Half a flash cycle: full↔dimmed red every 250ms. */
        private const val BLINK_MS = 250L

        /** How long the alert outlives its last push — a few ticks, so a stopped engine clears it. */
        private const val STALE_MS = 250L

        private var staleAtMs = 0L

        /** Per-tick push from the waypoint engine: `true` keeps the alert up for another [STALE_MS]. */
        @JvmStatic
        fun setInZone(inZone: Boolean) {
            staleAtMs = if (inZone) System.currentTimeMillis() + STALE_MS else 0L
        }

        /**
         * Whether the alert is currently live — shared by the text widget and the
         * [org.peekaddons.skyblock.client.gui.hud.DeathZoneVignette] overlay.
         */
        @JvmStatic
        fun inZone(): Boolean = System.currentTimeMillis() < staleAtMs
    }
}
