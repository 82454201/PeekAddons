package org.peekaddons.skyblock.client.gui.render;

import static org.lwjgl.nanovg.NanoVG.*;
import static org.lwjgl.nanovg.NanoVGGL3.NVG_ANTIALIAS;
import static org.lwjgl.nanovg.NanoVGGL3.NVG_STENCIL_STROKES;
import static org.lwjgl.nanovg.NanoVGGL3.nvgCreate;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import org.lwjgl.nanovg.NVGColor;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Thin NanoVG wrapper, ported from Odin's {@code NVGRenderer}. MC 26.x removed immediate-mode
 * {@code GuiGraphics}, so the dashboard draws through a single NanoVG GL3 context instead.
 *
 * <p>The context and default font are created lazily on the first {@link #beginFrame} call, which
 * is guaranteed to run on the render thread with a current GL context.
 */
public final class NVGRenderer {

    private static long vg = 0L;
    private static boolean initialized = false;
    private static boolean drawing = false;

    private static Font defaultFont;
    private static final Map<Font, FontHandle> FONTS = new HashMap<>();
    private static final float[] BOUNDS = new float[4];

    private static final NVGColor COLOR = NVGColor.malloc();
    private static final Deque<float[]> SCISSORS = new ArrayDeque<>();

    private NVGRenderer() {
    }

    private static void ensureInit() {
        if (initialized) {
            return;
        }
        vg = nvgCreate(NVG_ANTIALIAS | NVG_STENCIL_STROKES);
        if (vg == 0L) {
            throw new IllegalStateException("Failed to initialize NanoVG");
        }
        try {
            defaultFont = new Font("peek-default", Minecraft.getInstance().getResourceManager()
                    .getResource(Identifier.parse("skyblock:font.ttf")).orElseThrow().open());
            getFontId(defaultFont);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load dashboard font", e);
        }
        initialized = true;
    }

    public static Font defaultFont() {
        ensureInit();
        return defaultFont;
    }

    /** Device pixel ratio (framebuffer px / screen px); 2 on HiDPI, 1 otherwise. */
    private static float devicePixelRatio() {
        var window = Minecraft.getInstance().getWindow();
        return window.getScreenWidth() == 0 ? 1f
                : (float) window.getWidth() / window.getScreenWidth();
    }

    public static void beginFrame(float width, float height) {
        ensureInit();
        if (drawing) {
            throw new IllegalStateException("[NVGRenderer] beginFrame called while already drawing");
        }
        float dpr = devicePixelRatio();
        nvgBeginFrame(vg, width / dpr, height / dpr, dpr);
        nvgTextAlign(vg, NVG_ALIGN_LEFT | NVG_ALIGN_TOP);
        drawing = true;
    }

    public static void endFrame() {
        if (!drawing) {
            throw new IllegalStateException("[NVGRenderer] endFrame called while not drawing");
        }
        nvgEndFrame(vg);
        drawing = false;
    }

    // --- transforms -------------------------------------------------------

    public static void push() {
        nvgSave(vg);
    }

    public static void pop() {
        nvgRestore(vg);
    }

    public static void scale(float x, float y) {
        nvgScale(vg, x, y);
    }

    public static void translate(float x, float y) {
        nvgTranslate(vg, x, y);
    }

    public static void globalAlpha(float alpha) {
        nvgGlobalAlpha(vg, Math.max(0f, Math.min(1f, alpha)));
    }

    public static void pushScissor(float x, float y, float w, float h) {
        SCISSORS.push(new float[] {x, y, w, h});
        nvgScissor(vg, x, y, w, h);
    }

    public static void popScissor() {
        nvgResetScissor(vg);
        if (!SCISSORS.isEmpty()) {
            SCISSORS.pop();
        }
        float[] prev = SCISSORS.peek();
        if (prev != null) {
            nvgScissor(vg, prev[0], prev[1], prev[2], prev[3]);
        }
    }

    // --- primitives -------------------------------------------------------

    /** Filled rounded rectangle. */
    public static void rect(float x, float y, float w, float h, int argb, float radius) {
        nvgBeginPath(vg);
        nvgRoundedRect(vg, x, y, w, h + 0.5f, radius);
        color(argb);
        nvgFillColor(vg, COLOR);
        nvgFill(vg);
    }

    /** Filled rectangle. */
    public static void rect(float x, float y, float w, float h, int argb) {
        nvgBeginPath(vg);
        nvgRect(vg, x, y, w, h + 0.5f);
        color(argb);
        nvgFillColor(vg, COLOR);
        nvgFill(vg);
    }

    /** Rounded outline. */
    public static void hollowRect(float x, float y, float w, float h, float thickness, int argb, float radius) {
        nvgBeginPath(vg);
        nvgRoundedRect(vg, x, y, w, h, radius);
        nvgStrokeWidth(vg, thickness);
        color(argb);
        nvgStrokeColor(vg, COLOR);
        nvgStroke(vg);
    }

    public static void line(float x1, float y1, float x2, float y2, float thickness, int argb) {
        nvgBeginPath(vg);
        nvgMoveTo(vg, x1, y1);
        nvgLineTo(vg, x2, y2);
        nvgStrokeWidth(vg, thickness);
        color(argb);
        nvgStrokeColor(vg, COLOR);
        nvgStroke(vg);
    }

    public static void circle(float x, float y, float radius, int argb) {
        nvgBeginPath(vg);
        nvgCircle(vg, x, y, radius);
        color(argb);
        nvgFillColor(vg, COLOR);
        nvgFill(vg);
    }

    // --- text -------------------------------------------------------------

    public static void text(String text, float x, float y, float size, int argb, Font font) {
        nvgFontSize(vg, size);
        nvgFontFaceId(vg, getFontId(font));
        color(argb);
        nvgFillColor(vg, COLOR);
        nvgText(vg, x, y + 0.5f, text);
    }

    public static void text(String text, float x, float y, float size, int argb) {
        text(text, x, y, size, argb, defaultFont());
    }

    public static float textWidth(String text, float size, Font font) {
        nvgFontSize(vg, size);
        nvgFontFaceId(vg, getFontId(font));
        return nvgTextBounds(vg, 0f, 0f, text, BOUNDS);
    }

    public static float textWidth(String text, float size) {
        return textWidth(text, size, defaultFont());
    }

    // --- internals --------------------------------------------------------

    private static void color(int argb) {
        nvgRGBA(
                (byte) ((argb >> 16) & 0xFF),
                (byte) ((argb >> 8) & 0xFF),
                (byte) (argb & 0xFF),
                (byte) ((argb >>> 24) & 0xFF),
                COLOR);
    }

    private static int getFontId(Font font) {
        FontHandle handle = FONTS.get(font);
        if (handle == null) {
            var buffer = font.buffer();
            int id = nvgCreateFontMem(vg, font.name(), buffer, false);
            handle = new FontHandle(id, buffer);
            FONTS.put(font, handle);
        }
        return handle.id;
    }

    /** Keeps a strong reference to the buffer NanoVG retains (freeData=false). */
    private record FontHandle(int id, java.nio.ByteBuffer buffer) {
    }
}
