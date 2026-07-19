package org.peekaddons.skyblock.client.gui.hud

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.DeltaTracker
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.minecraft.util.ARGB
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.gui.hud.widgets.DeathZoneWidget

/**
 * Full-screen red warning shown while the "Death zone alert" is live: vanilla's "outside the world
 * border" effect at full strength — the same vignette texture through the same inverted-blend
 * pipeline (`dst *= 1 - src`), tinted so red survives and green/blue drain toward the screen edges.
 * Attached right after the vanilla misc overlays, so it layers exactly like the real border warning:
 * under the crosshair and every HUD widget, hidden with F1.
 */
class DeathZoneVignette : HudElement {

    override fun extractRenderState(graphics: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
        val cfg = PeekConfig.get()
        if (!cfg.modEnabled || !cfg.deathBarrier.enabled || !cfg.deathBarrier.vignette ||
            !DeathZoneWidget.inZone()) return
        graphics.blit(RenderPipelines.VIGNETTE, VIGNETTE_LOCATION, 0, 0, 0f, 0f,
            graphics.guiWidth(), graphics.guiHeight(), graphics.guiWidth(), graphics.guiHeight(), COLOR)
    }

    companion object {
        private val ID = Identifier.parse("skyblock:death_zone_vignette")

        /** Vanilla's vignette texture, so resource packs restyle this alert alongside the real one. */
        private val VIGNETTE_LOCATION = Identifier.withDefaultNamespace("textures/misc/vignette.png")

        /** Vanilla's border-warning tint at full strength; the inverted blend turns it into red edges. */
        private val COLOR = ARGB.colorFromFloat(1f, 0f, 1f, 1f)

        /** Registers the overlay after the vanilla misc overlays. Call once from the client initializer. */
        @JvmStatic
        fun register() {
            HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, ID, DeathZoneVignette())
        }
    }
}
