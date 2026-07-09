package org.peekaddons.skyblock.client.gui.render

import com.mojang.blaze3d.opengl.GlConst
import com.mojang.blaze3d.opengl.GlDevice
import com.mojang.blaze3d.opengl.GlStateManager
import com.mojang.blaze3d.opengl.GlTexture
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState
import org.joml.Matrix3x2f
import org.lwjgl.opengl.GL33C

/**
 * Bridges NanoVG into the MC 26.x GUI render pipeline (ported from Odin's `NVGPIPRenderer`).
 *
 * 26.x renders the GUI via retained "render states". A [NVGRenderState] is enqueued with [draw]; when the
 * pipeline processes it, [renderToTexture] binds the GUI output framebuffer and runs the NanoVG draw callback
 * inside a NanoVG frame.
 */
class NVGPIPRenderer(bufferSource: MultiBufferSource.BufferSource) :
    PictureInPictureRenderer<NVGPIPRenderer.NVGRenderState>(bufferSource) {

    override fun renderToTexture(state: NVGRenderState, poseStack: PoseStack) {
        val colorTex = RenderSystem.outputColorTextureOverride ?: return
        val glDevice = RenderSystem.getDevice().backend as? GlDevice ?: return
        val bufferManager = glDevice.directStateAccess()

        val depthView = RenderSystem.outputDepthTextureOverride
        val glDepthTex = depthView?.texture() as? GlTexture ?: return

        val width = colorTex.getWidth(0)
        val height = colorTex.getHeight(0)

        val colorGpu = colorTex.texture()
        if (colorGpu is GlTexture) {
            val fbo = colorGpu.getFbo(bufferManager, glDepthTex)
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, fbo)
            GlStateManager._viewport(0, 0, width, height)
        }

        GL33C.glBindSampler(0, 0)
        NVGRenderer.beginFrame(width.toFloat(), height.toFloat())
        state.renderContent.run()
        NVGRenderer.endFrame()

        GlStateManager._disableDepthTest()
        GlStateManager._disableCull()
        GlStateManager._enableBlend()
        GlStateManager._blendFuncSeparate(770, 771, 1, 0)
    }

    override fun getTranslateY(height: Int, windowScaleFactor: Int): Float = height / 2f

    override fun getRenderStateClass(): Class<NVGRenderState> = NVGRenderState::class.java

    override fun getTextureLabel(): String = "nvg_renderer"

    /** The retained render state carrying the NanoVG draw callback and its screen placement. */
    class NVGRenderState(
        private val x: Int,
        private val y: Int,
        private val width: Int,
        private val height: Int,
        @Suppress("unused") val poseMatrix: Matrix3x2f,
        private val scissor: ScreenRectangle?,
        private val boundsRect: ScreenRectangle,
        val renderContent: Runnable,
    ) : PictureInPictureRenderState {
        override fun scale(): Float = 1f
        override fun x0(): Int = x
        override fun y0(): Int = y
        override fun x1(): Int = x + width
        override fun y1(): Int = y + height
        override fun scissorArea(): ScreenRectangle? = scissor
        override fun bounds(): ScreenRectangle = boundsRect
    }

    companion object {
        /** Enqueue NanoVG drawing (in `renderContent`) as a GUI picture-in-picture element. */
        @JvmStatic
        fun draw(context: GuiGraphicsExtractor, x: Int, y: Int, width: Int, height: Int, renderContent: Runnable) {
            val scissor = context.scissorStack.peek()
            val pose = Matrix3x2f(context.pose())
            val bounds = createBounds(x, y, x + width, y + height, pose, scissor)
            val state = NVGRenderState(x, y, width, height, pose, scissor, bounds, renderContent)
            context.guiRenderState.addPicturesInPictureState(state)
        }

        private fun createBounds(x0: Int, y0: Int, x1: Int, y1: Int, pose: Matrix3x2f,
                                 scissorArea: ScreenRectangle?): ScreenRectangle {
            val screenRect = ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformMaxBounds(pose)
            return scissorArea?.intersection(screenRect) ?: screenRect
        }
    }
}
