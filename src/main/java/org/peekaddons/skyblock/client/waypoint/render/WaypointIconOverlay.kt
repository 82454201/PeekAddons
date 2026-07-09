package org.peekaddons.skyblock.client.waypoint.render

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Vector4f
import org.peekaddons.skyblock.client.config.PeekConfig
import kotlin.math.ln

/**
 * Draws world-anchored sprites and text (the "double jump" sprite, the Dungeon Breaker blocks' Haste sprite,
 * the "CORE" label) as a 2D HUD overlay. The in-world waypoints render through Minecraft's gizmo system, which
 * can't draw textured sprites or outlined text — so [WaypointRenderer] publishes [IconMarker]s / [TextMarker]s
 * here each tick via [publish], and this HUD layer projects each one's world position to screen space and
 * draws it there, so it appears pinned to the marker even though it's drawn in the GUI.
 */
class WaypointIconOverlay : HudElement {

    override fun extractRenderState(graphics: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
        if (!PeekConfig.get().modEnabled) return
        val icons = activeIcons
        val texts = activeTexts
        if (icons.isEmpty() && texts.isEmpty()) return
        val camera = Minecraft.getInstance().gameRenderer.mainCamera
        if (!camera.isInitialized) return
        val camPos = camera.position()
        // View-rotation × projection only (no translation), so we subtract the camera position first.
        val viewProj = camera.getViewRotationProjectionMatrix(Matrix4f())
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()

        for (marker in icons) {
            val screen = project(marker.pos, camPos, viewProj, width, height) ?: continue
            // Blit the texture at native size and magnify it with the pose matrix (about the icon's center);
            // growing the blit width/height directly would tile the sprite instead of enlarging it.
            val texSize = marker.size
            val scale = distanceScale(screen[2].toDouble()).toFloat()
            val half = texSize / 2
            val pose = graphics.pose()
            pose.pushMatrix()
            pose.translate(screen[0], screen[1])
            pose.scale(scale)
            graphics.blit(
                RenderPipelines.GUI_TEXTURED, marker.texture, -half, -half,
                0.0f, 0.0f, texSize, texSize, texSize, texSize, marker.argb,
            )
            pose.popMatrix()
        }

        if (texts.isNotEmpty()) {
            val font = Minecraft.getInstance().font
            for (marker in texts) {
                val screen = project(marker.pos, camPos, viewProj, width, height) ?: continue
                drawOutlinedText(
                    graphics, font, marker.text, screen[0], screen[1],
                    marker.scale * distanceScale(screen[2].toDouble()).toFloat(), marker.argb,
                )
            }
        }
    }

    /**
     * A sprite to draw at a world position: its texture, the texture's native (square) pixel size, and an ARGB
     * tint multiplied into it (`0xFFFFFFFF` for the sprite as-is, a lower alpha for translucent).
     */
    data class IconMarker(val pos: Vec3, val texture: Identifier, val size: Int, val argb: Int)

    /** Text to draw at a world position: the string, its ARGB color, and a base scale (before distance scaling). */
    data class TextMarker(val pos: Vec3, val text: String?, val argb: Int, val scale: Float)

    companion object {
        private val ID = Identifier.parse("skyblock:waypoint_icons")

        // Logarithmic distance scaling: notably bigger point-blank, then shrinking on a ln() curve so distant
        // markers stay small but contained (clamped to a floor) instead of huge.
        private const val SCALE_AT_ORIGIN = 1.8
        private const val SCALE_FALLOFF = 0.28
        private const val SCALE_MIN = 0.55

        /** Outline color drawn around text markers (opaque black). */
        private const val TEXT_OUTLINE = 0xFF000000.toInt()

        /** Markers to draw this frame; republished every client tick by the renderer. */
        @Volatile private var activeIcons: List<IconMarker> = emptyList()
        @Volatile private var activeTexts: List<TextMarker> = emptyList()

        /** Publishes this tick's markers (empty lists to draw nothing). */
        @JvmStatic
        fun publish(icons: List<IconMarker>, texts: List<TextMarker>) {
            activeIcons = icons
            activeTexts = texts
        }

        /** Clears the overlay — call when nothing is active so stale markers don't linger. */
        @JvmStatic
        fun clear() {
            activeIcons = emptyList()
            activeTexts = emptyList()
        }

        /** Registers the overlay on top of the vanilla HUD. Call once from the client initializer. */
        @JvmStatic
        fun register() {
            HudElementRegistry.addLast(ID, WaypointIconOverlay())
        }

        /** World → screen: returns {screenX, screenY, distance}, or `null` if behind the camera. */
        private fun project(pos: Vec3, camPos: Vec3, viewProj: Matrix4f, width: Int, height: Int): FloatArray? {
            val clip = Vector4f(
                (pos.x - camPos.x).toFloat(), (pos.y - camPos.y).toFloat(), (pos.z - camPos.z).toFloat(), 1.0f,
            )
            clip.mul(viewProj)
            if (clip.w <= 0.0f) return null // behind the camera
            // Perspective divide to NDC, then map to GUI-scaled pixels (y flips: NDC +1 is the top).
            val ndcX = clip.x / clip.w
            val ndcY = clip.y / clip.w
            val screenX = (ndcX * 0.5f + 0.5f) * width
            val screenY = (0.5f - ndcY * 0.5f) * height
            return floatArrayOf(screenX, screenY, camPos.distanceTo(pos).toFloat())
        }

        /** Draws `text` centered on (cx, cy), scaled about the center, with a 1px black outline. */
        private fun drawOutlinedText(graphics: GuiGraphicsExtractor, font: net.minecraft.client.gui.Font,
                                     rawText: String?, cx: Float, cy: Float, scale: Float, color: Int) {
            val text = rawText ?: ""
            val pose = graphics.pose()
            pose.pushMatrix()
            pose.translate(cx, cy)
            pose.scale(scale)
            val tx = -font.width(text) / 2
            val ty = -font.lineHeight / 2
            // Outline: the text in black at the 8 surrounding offsets, then the colored text on top.
            for (dx in -1..1) {
                for (dy in -1..1) {
                    if (dx != 0 || dy != 0) {
                        graphics.text(font, text, tx + dx, ty + dy, TEXT_OUTLINE, false)
                    }
                }
            }
            graphics.text(font, text, tx, ty, color, false)
            pose.popMatrix()
        }

        /** Logarithmic size multiplier for a marker `distance` blocks from the camera. */
        private fun distanceScale(distance: Double): Double {
            val scale = SCALE_AT_ORIGIN - SCALE_FALLOFF * ln(1.0 + distance)
            return maxOf(SCALE_MIN, minOf(SCALE_AT_ORIGIN, scale))
        }
    }
}
