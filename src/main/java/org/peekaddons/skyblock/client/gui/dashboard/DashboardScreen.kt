package org.peekaddons.skyblock.client.gui.dashboard

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.gui.render.NVGPIPRenderer
import org.peekaddons.skyblock.client.gui.render.NVGRenderer

/**
 * The in-game host for the [DashboardView]: a thin [Screen] adapter that routes Minecraft's render pass
 * (via the NanoVG picture-in-picture bridge, scaled by the GUI scale so the view works in GUI-scaled
 * coordinates) and input events into the view. All dashboard logic, layout, and drawing live in
 * [DashboardView], which is host-independent — the `dashboardPreview` Gradle task opens the same view in a
 * bare GLFW window without booting the game.
 */
class DashboardScreen : Screen(Component.literal("peekaddons")) {

    private val view = DashboardView { onClose() }

    override fun init() {
        view.resize(width, height)
    }

    override fun isPauseScreen(): Boolean = false

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float) {
        NVGPIPRenderer.draw(context, 0, 0, context.guiWidth(), context.guiHeight()) {
            val gs = Minecraft.getInstance().window.guiScale.toFloat()
            NVGRenderer.push()
            NVGRenderer.scale(gs, gs)
            view.draw()
            NVGRenderer.pop()
        }
        super.extractRenderState(context, mouseX, mouseY, deltaTicks)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean =
        view.mouseClicked(event.x(), event.y()) || super.mouseClicked(event, doubleClick)

    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean =
        view.mouseDragged(event.x()) || super.mouseDragged(event, dragX, dragY)

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean =
        view.mouseScrolled(mouseX, mouseY, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)

    override fun mouseReleased(event: MouseButtonEvent): Boolean =
        view.mouseReleased() || super.mouseReleased(event)

    override fun keyPressed(event: KeyEvent): Boolean =
        view.keyPressed(event.key()) || super.keyPressed(event)

    override fun charTyped(event: CharacterEvent): Boolean =
        view.typeChar(event.codepointAsString()) || super.charTyped(event)

    override fun onClose() {
        view.onClosed()
        super.onClose()
    }

    // Also fires when another screen replaces this one without onClose (disconnects, death screens), so the
    // accumulated config edits are never lost. onClosed is idempotent, so the onClose path is unaffected.
    override fun removed() {
        view.onClosed()
        super.removed()
    }
}
