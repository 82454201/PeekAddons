package org.peekaddons.skyblock.client.gui.hud

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.gui.hud.widgets.Widget

/**
 * The `/pa hud` editor: dims the screen and shows every [Widget] (using its sample text) inside a draggable
 * box so positions can be set with the mouse. Positions are stored normalized in
 * [org.peekaddons.skyblock.client.config.HudConfig] and saved on release / close. Widgets are drawn with
 * Minecraft's font, exactly as on the live HUD.
 */
class HudEditorScreen : Screen(Component.literal("HUD Editor")) {

    private var dragging: Widget? = null
    private var dragOffsetX = 0
    private var dragOffsetY = 0

    override fun isPauseScreen(): Boolean = false

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float) {
        super.extractRenderState(graphics, mouseX, mouseY, deltaTicks)

        graphics.fill(0, 0, width, height, DIM)
        val font = font()
        graphics.centeredText(
            font, Component.literal("HUD Editor — drag to move, scroll to resize, Esc to save & close"),
            width / 2, 6, 0xFFFFFFFF.toInt(),
        )

        for (widget in Hud.widgets()) {
            val b = bounds(widget, font)
            val hover = widget === dragging || contains(b, mouseX, mouseY)
            val pos = Hud.position(widget)
            val cx = Math.round(pos.x * width)
            val cy = Math.round(pos.y * height)
            graphics.fill(b[0], b[1], b[2], b[3], BOX_BG)
            border(graphics, b[0], b[1], b[2], b[3], if (hover) BORDER_HOVER else BORDER)
            Hud.drawCentered(graphics, font, widget.sampleText(), cx, cy, pos.scale, widget.color())

            // Name tag above the box, so the user can tell the widgets apart.
            val name = widget.name
            val halfTag = font.width(name) / 2 + 3
            val tagBottom = b[1] - 2
            val tagTop = tagBottom - (font.lineHeight + 2)
            graphics.fill(cx - halfTag, tagTop, cx + halfTag, tagBottom, TAG_BG)
            graphics.centeredText(font, Component.literal(name), cx, tagTop + 2, if (hover) BORDER_HOVER else 0xFFFFFFFF.toInt())
        }
    }

    /** Screen-space box {x0,y0,x1,y1} around a widget's scaled sample text plus padding. */
    private fun bounds(widget: Widget, font: Font): IntArray {
        val pos = Hud.position(widget)
        val cx = Math.round(pos.x * width)
        val cy = Math.round(pos.y * height)
        val halfW = Math.round(font.width(widget.sampleText()) * pos.scale / 2f) + PAD
        val halfH = Math.round(font.lineHeight * pos.scale / 2f) + PAD
        return intArrayOf(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val mx = event.x().toInt()
        val my = event.y().toInt()
        val font = font()
        for (widget in Hud.widgets()) {
            if (contains(bounds(widget, font), mx, my)) {
                val pos = Hud.position(widget)
                dragging = widget
                dragOffsetX = mx - Math.round(pos.x * width)
                dragOffsetY = my - Math.round(pos.y * height)
                return true
            }
        }
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (scrollY != 0.0) {
            val font = font()
            for (widget in Hud.widgets()) {
                if (contains(bounds(widget, font), mouseX.toInt(), mouseY.toInt())) {
                    val pos = Hud.position(widget)
                    pos.scale = clampScale(pos.scale + if (scrollY > 0) SCALE_STEP else -SCALE_STEP)
                    return true
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
        val widget = dragging
        if (widget != null) {
            val cx = clamp(event.x().toInt() - dragOffsetX, 0, width)
            val cy = clamp(event.y().toInt() - dragOffsetY, 0, height)
            val pos = PeekConfig.get().hud.positionOr(widget.id, widget.defaultX, widget.defaultY)
            pos.x = if (width == 0) 0f else cx.toFloat() / width
            pos.y = if (height == 0) 0f else cy.toFloat() / height
            return true
        }
        return super.mouseDragged(event, dragX, dragY)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        if (dragging != null) {
            dragging = null
            return true
        }
        return super.mouseReleased(event)
    }

    // Edits accumulate in memory; one save when the screen goes away. removed() also fires when another
    // screen replaces this one without onClose, so nothing is lost either way.
    override fun removed() {
        PeekConfig.get().save()
        super.removed()
    }

    companion object {
        private const val PAD = 3
        private val DIM = 0x90000000.toInt()
        private const val BOX_BG = 0x66000000
        private val BORDER = 0xFF4F9DF7.toInt()
        private val BORDER_HOVER = 0xFFFFD23F.toInt()
        private val TAG_BG = 0xCC000000.toInt()

        private const val SCALE_STEP = 0.1f
        private const val MIN_SCALE = 0.5f
        private const val MAX_SCALE = 4.0f

        private fun font(): Font = Minecraft.getInstance().font

        private fun contains(box: IntArray, x: Int, y: Int): Boolean =
            x >= box[0] && x <= box[2] && y >= box[1] && y <= box[3]

        private fun border(g: GuiGraphicsExtractor, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
            g.fill(x0, y0, x1, y0 + 1, color)
            g.fill(x0, y1 - 1, x1, y1, color)
            g.fill(x0, y0, x0 + 1, y1, color)
            g.fill(x1 - 1, y0, x1, y1, color)
        }

        private fun clampScale(scale: Float): Float {
            val rounded = Math.round(scale * 10f) / 10f
            return maxOf(MIN_SCALE, minOf(MAX_SCALE, rounded))
        }

        private fun clamp(value: Int, lo: Int, hi: Int): Int = maxOf(lo, minOf(hi, value))
    }
}
