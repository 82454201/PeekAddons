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
import org.peekaddons.skyblock.client.gui.hud.widgets.GuideWidget
import org.peekaddons.skyblock.client.gui.hud.widgets.PyWidget
import org.peekaddons.skyblock.client.gui.hud.widgets.ThunderWidget
import org.peekaddons.skyblock.client.gui.hud.widgets.TimerWidget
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
        for (widget in WIDGETS) {
            val text = widget.liveComponent() ?: continue
            val pos = position(widget)
            val cx = Math.round(pos.x * graphics.guiWidth())
            val cy = Math.round(pos.y * graphics.guiHeight())
            drawCentered(graphics, font, text, cx, cy, pos.scale, widget.color())
        }
    }

    companion object {
        private val ID = Identifier.parse("skyblock:hud")

        /** All editable HUD widgets. Add new widgets here and they appear in `/pa hud` automatically. */
        private val WIDGETS: List<Widget> =
            listOf(TimerWidget(), ThunderWidget(), PyWidget(), GuideWidget())

        @JvmStatic
        fun widgets(): List<Widget> = WIDGETS

        /** Registers the HUD layer on top of the vanilla HUD. Call once from the client initializer. */
        @JvmStatic
        fun register() {
            HudElementRegistry.addLast(ID, Hud())
        }

        /** The stored position/scale of a widget, seeding its default the first time. */
        @JvmStatic
        fun position(widget: Widget): HudConfig.Pos =
            PeekConfig.get().hud.positionOr(widget.id, widget.defaultX, widget.defaultY)

        /** A widget's center X in pixels for the given screen width, from its normalized config position. */
        @JvmStatic
        fun centerX(widget: Widget, screenWidth: Int): Int = Math.round(position(widget).x * screenWidth)

        /** A widget's center Y in pixels for the given screen height, from its normalized config position. */
        @JvmStatic
        fun centerY(widget: Widget, screenHeight: Int): Int = Math.round(position(widget).y * screenHeight)

        /** Plain-text convenience for the [Component] overload. */
        @JvmStatic
        fun drawCentered(graphics: GuiGraphicsExtractor, font: Font, text: String,
                         cx: Int, cy: Int, scale: Float, color: Int) {
            drawCentered(graphics, font, Component.literal(text), cx, cy, scale, color)
        }

        /**
         * Draws text centered on (cx, cy) with Minecraft's font (resource-pack aware) and a drop shadow, scaled
         * by `scale` about the center via the pose matrix.
         */
        @JvmStatic
        fun drawCentered(graphics: GuiGraphicsExtractor, font: Font, text: Component,
                         cx: Int, cy: Int, scale: Float, color: Int) {
            val pose = graphics.pose()
            pose.pushMatrix()
            pose.translate(cx.toFloat(), cy.toFloat())
            pose.scale(scale)
            graphics.text(font, text, -font.width(text) / 2, -font.lineHeight / 2, color, true)
            pose.popMatrix()
        }
    }
}
