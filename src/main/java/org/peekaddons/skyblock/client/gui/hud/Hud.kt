package org.peekaddons.skyblock.client.gui.hud

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import org.peekaddons.skyblock.client.config.HudConfig
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.dungeon.Countdowns
import org.peekaddons.skyblock.client.gui.hud.widgets.CountdownWidget
import org.peekaddons.skyblock.client.gui.hud.widgets.DeathZoneWidget
import org.peekaddons.skyblock.client.gui.hud.widgets.GuideWidget
import org.peekaddons.skyblock.client.gui.hud.widgets.Widget

/**
 * The mod's HUD layer: a single Fabric [HudElement] that draws every [Widget] at its configured position.
 * Text is rendered with Minecraft's own [Font] (so it follows the active resource pack), not the dashboard's
 * NanoVG font. Widget positions are stored normalized in [HudConfig] and edited with `/pa hud`
 * ([HudEditorScreen]); this class owns the shared geometry so the live HUD and the editor match.
 */
class Hud : HudElement {

    override fun extractRenderState(graphics: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
        if (!PeekConfig.get().modEnabled) return
        val font = Minecraft.getInstance().font
        for (widget in widgets()) {
            val text = widget.liveComponent() ?: continue
            val pos = position(widget)
            val cx = Math.round(pos.x * graphics.guiWidth())
            val cy = Math.round(pos.y * graphics.guiHeight())
            drawCentered(graphics, font, text, cx, cy, pos.scale, widget.color(), widget.background())
        }
    }

    companion object {
        private val ID = Identifier.parse("skyblock:hud")

        /** Backing-box padding around the text, matching [HudEditorScreen]'s drag-box padding. */
        private const val PAD = 3

        /** The always-present widgets; the route-declared [CountdownWidget]s are appended. */
        private val BUILTIN: List<Widget> =
            listOf(GuideWidget(), DeathZoneWidget())

        private var all: List<Widget> = BUILTIN
        private var countdownsVersion = -1

        /**
         * All editable HUD widgets: the built-ins plus one [CountdownWidget] per route-declared countdown.
         * Rebuilt lazily whenever [Countdowns] recompiles (`/pa reload`); client thread only.
         */
        @JvmStatic
        fun widgets(): List<Widget> {
            val version = Countdowns.version()
            if (version != countdownsVersion) {
                countdownsVersion = version
                all = BUILTIN + Countdowns.defs().mapIndexed { index, def -> CountdownWidget(def, index) }
            }
            return all
        }

        /** Registers the HUD layer on top of the vanilla HUD. Call once from the client initializer. */
        @JvmStatic
        fun register() {
            HudElementRegistry.addLast(ID, Hud())
        }

        /** The stored position/scale of a widget, seeding its default the first time. */
        @JvmStatic
        fun position(widget: Widget): HudConfig.Pos =
            PeekConfig.get().hud.positionOr(widget.id, widget.defaultX, widget.defaultY)

        /** Plain-text convenience for the [Component] overload. */
        @JvmStatic
        fun drawCentered(graphics: GuiGraphicsExtractor, font: Font, text: String,
                         cx: Int, cy: Int, scale: Float, color: Int, background: Int = 0) {
            drawCentered(graphics, font, Component.literal(text), cx, cy, scale, color, background)
        }

        /**
         * Draws text centered on (cx, cy) with Minecraft's font (resource-pack aware) and a drop shadow, scaled
         * by `scale` about the center via the pose matrix. A non-zero `background` first fills a padded backing
         * box behind the text (same padding as the `/pa hud` editor's drag box, so the two line up).
         */
        @JvmStatic
        fun drawCentered(graphics: GuiGraphicsExtractor, font: Font, text: Component,
                         cx: Int, cy: Int, scale: Float, color: Int, background: Int = 0) {
            val pose = graphics.pose()
            pose.pushMatrix()
            pose.translate(cx.toFloat(), cy.toFloat())
            pose.scale(scale)
            val left = -font.width(text) / 2
            val top = -font.lineHeight / 2
            if (background != 0) {
                graphics.fill(left - PAD, top - PAD,
                    left + font.width(text) + PAD, top + font.lineHeight + PAD, background)
            }
            graphics.text(font, text, left, top, color, true)
            pose.popMatrix()
        }
    }
}
