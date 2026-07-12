package org.peekaddons.skyblock.client.gui.hud.widgets

import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.slf4j.LoggerFactory

/**
 * The "Guide" widget: the momentary instruction that tells the local class what to do (e.g. the Tank's "Lead
 * Maxor to the beam"). The waypoint engine calls [show] when a phase callout or a waypoint trigger fires, and
 * the text stays up for [SHOW_MS]ms before clearing. Messages may be formatted [Component]s.
 */
class GuideWidget : Widget("guide", "Guide", 0.5f, 0.3f) {

    override fun sampleText(): String = "Lead Maxor to the beam"

    override fun liveComponent(): Component? {
        if (text == null || System.currentTimeMillis() >= expiryMs) return null
        // Tied to the per-class "Enable guide" switch — hidden when the local class has its guide off.
        if (!PeekConfig.get().forClass(SkyblockClient.dungeon().localClass()).enabled) return null
        return text
    }

    override fun color(): Int = 0xFFFFFFFF.toInt() // white, like a vanilla title

    companion object {
        private val LOGGER = LoggerFactory.getLogger("skyblock/guide")

        /** How long a guide message stays on screen, roughly matching the old title flash. */
        private const val SHOW_MS = 3_000L

        private var text: Component? = null
        private var expiryMs = 0L
        private var testIndex = 0

        /** Shows plain guidance text on the HUD for a few seconds. Called when a phase callout fires. */
        @JvmStatic
        fun show(guidance: String) = show(Component.literal(guidance))

        /** Shows formatted guidance text on the HUD for a few seconds (e.g. a waypoint trigger's message). */
        @JvmStatic
        fun show(guidance: Component) {
            // Every prompt is logged: the console is the record of what fired when (phase timings, dedupe
            // checks) without having to catch the 3s flash in-game.
            LOGGER.info("Guide: {} (phase: {}, class: {})", guidance.string,
                SkyblockClient.dungeon().phase(), SkyblockClient.dungeon().localClass())
            text = guidance
            expiryMs = System.currentTimeMillis() + SHOW_MS
        }

        /** Shows the next sample message from `guide.json`; each call cycles (for `/pa dev guide`). */
        @JvmStatic
        fun showTest() {
            val samples = JSONDataLoader.guide().samples
            if (samples.isEmpty()) return
            show(samples[testIndex % samples.size])
            testIndex++
        }
    }
}
