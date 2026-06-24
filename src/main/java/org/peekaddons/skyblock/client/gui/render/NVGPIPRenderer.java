package org.peekaddons.skyblock.client.gui.render;

import com.mojang.blaze3d.opengl.GlConst;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

import org.joml.Matrix3x2f;
import org.lwjgl.opengl.GL33C;

/**
 * Bridges NanoVG into the MC 26.x GUI render pipeline (ported from Odin's {@code NVGPIPRenderer}).
 *
 * <p>26.x renders the GUI via retained "render states". A {@link NVGRenderState} is enqueued with
 * {@link #draw}; when the pipeline processes it, {@link #renderToTexture} binds the GUI output
 * framebuffer and runs the NanoVG draw callback inside a NanoVG frame.
 */
public final class NVGPIPRenderer extends PictureInPictureRenderer<NVGPIPRenderer.NVGRenderState> {

    public NVGPIPRenderer(MultiBufferSource.BufferSource bufferSource) {
        super(bufferSource);
    }

    @Override
    protected void renderToTexture(NVGRenderState state, PoseStack poseStack) {
        GpuTextureView colorTex = RenderSystem.outputColorTextureOverride;
        if (colorTex == null) {
            return;
        }
        if (!(RenderSystem.getDevice().backend instanceof GlDevice glDevice)) {
            return;
        }
        var bufferManager = glDevice.directStateAccess();

        GpuTextureView depthView = RenderSystem.outputDepthTextureOverride;
        if (depthView == null || !(depthView.texture() instanceof GlTexture glDepthTex)) {
            return;
        }

        int width = colorTex.getWidth(0);
        int height = colorTex.getHeight(0);

        GpuTexture colorGpu = colorTex.texture();
        if (colorGpu instanceof GlTexture glColor) {
            int fbo = glColor.getFbo(bufferManager, glDepthTex);
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, fbo);
            GlStateManager._viewport(0, 0, width, height);
        }

        GL33C.glBindSampler(0, 0);
        NVGRenderer.beginFrame(width, height);
        state.renderContent().run();
        NVGRenderer.endFrame();

        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(770, 771, 1, 0);
    }

    @Override
    protected float getTranslateY(int height, int windowScaleFactor) {
        return height / 2f;
    }

    @Override
    public Class<NVGRenderState> getRenderStateClass() {
        return NVGRenderState.class;
    }

    @Override
    protected String getTextureLabel() {
        return "nvg_renderer";
    }

    /** Enqueue NanoVG drawing (in {@code renderContent}) as a GUI picture-in-picture element. */
    public static void draw(GuiGraphicsExtractor context, int x, int y, int width, int height,
                            Runnable renderContent) {
        ScreenRectangle scissor = context.scissorStack.peek();
        Matrix3x2f pose = new Matrix3x2f(context.pose());
        ScreenRectangle bounds = createBounds(x, y, x + width, y + height, pose, scissor);
        NVGRenderState state = new NVGRenderState(x, y, width, height, pose, scissor, bounds, renderContent);
        context.guiRenderState.addPicturesInPictureState(state);
    }

    private static ScreenRectangle createBounds(int x0, int y0, int x1, int y1,
                                                Matrix3x2f pose, ScreenRectangle scissorArea) {
        ScreenRectangle screenRect = new ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformMaxBounds(pose);
        return scissorArea != null ? scissorArea.intersection(screenRect) : screenRect;
    }

    public record NVGRenderState(
            int x, int y, int width, int height,
            Matrix3x2f poseMatrix,
            ScreenRectangle scissor,
            ScreenRectangle bounds,
            Runnable renderContent) implements PictureInPictureRenderState {

        @Override
        public float scale() {
            return 1f;
        }

        @Override
        public int x0() {
            return x;
        }

        @Override
        public int y0() {
            return y;
        }

        @Override
        public int x1() {
            return x + width;
        }

        @Override
        public int y1() {
            return y + height;
        }

        @Override
        public ScreenRectangle scissorArea() {
            return scissor;
        }
    }
}
