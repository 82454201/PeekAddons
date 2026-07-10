package org.peekaddons.skyblock.client.gui.render

import net.minecraft.client.Minecraft
import org.lwjgl.nanovg.NVGColor
import org.lwjgl.nanovg.NVGPaint
import org.lwjgl.nanovg.NanoVG.NVG_ALIGN_LEFT
import org.lwjgl.nanovg.NanoVG.NVG_ALIGN_TOP
import org.lwjgl.nanovg.NanoVG.nvgBeginFrame
import org.lwjgl.nanovg.NanoVG.nvgBeginPath
import org.lwjgl.nanovg.NanoVG.nvgCircle
import org.lwjgl.nanovg.NanoVG.nvgCreateFontMem
import org.lwjgl.nanovg.NanoVG.nvgCreateImageMem
import org.lwjgl.nanovg.NanoVG.nvgFillPaint
import org.lwjgl.nanovg.NanoVG.nvgImagePattern
import org.lwjgl.nanovg.NanoVG.nvgEndFrame
import org.lwjgl.nanovg.NanoVG.nvgFill
import org.lwjgl.nanovg.NanoVG.nvgFillColor
import org.lwjgl.nanovg.NanoVG.nvgFontFaceId
import org.lwjgl.nanovg.NanoVG.nvgFontSize
import org.lwjgl.nanovg.NanoVG.nvgGlobalAlpha
import org.lwjgl.nanovg.NanoVG.nvgLineTo
import org.lwjgl.nanovg.NanoVG.nvgMoveTo
import org.lwjgl.nanovg.NanoVG.nvgRGBA
import org.lwjgl.nanovg.NanoVG.nvgRect
import org.lwjgl.nanovg.NanoVG.nvgResetScissor
import org.lwjgl.nanovg.NanoVG.nvgRestore
import org.lwjgl.nanovg.NanoVG.nvgRoundedRect
import org.lwjgl.nanovg.NanoVG.nvgSave
import org.lwjgl.nanovg.NanoVG.nvgScale
import org.lwjgl.nanovg.NanoVG.nvgScissor
import org.lwjgl.nanovg.NanoVG.nvgStroke
import org.lwjgl.nanovg.NanoVG.nvgStrokeColor
import org.lwjgl.nanovg.NanoVG.nvgStrokeWidth
import org.lwjgl.nanovg.NanoVG.nvgText
import org.lwjgl.nanovg.NanoVG.nvgTextAlign
import org.lwjgl.nanovg.NanoVG.nvgTextBounds
import org.lwjgl.nanovg.NanoVG.nvgTranslate
import org.lwjgl.nanovg.NanoVGGL3.NVG_ANTIALIAS
import org.lwjgl.nanovg.NanoVGGL3.NVG_STENCIL_STROKES
import org.lwjgl.nanovg.NanoVGGL3.nvgCreate
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque

/**
 * Thin NanoVG wrapper, ported from Odin's `NVGRenderer`. MC 26.x removed immediate-mode `GuiGraphics`, so the
 * dashboard draws through a single NanoVG GL3 context instead. The context and default font are created lazily
 * on the first [beginFrame], which is guaranteed to run on the render thread with a current GL context.
 */
object NVGRenderer {

    private var vg = 0L
    private var initialized = false
    private var drawing = false

    private lateinit var defaultFontRef: Font
    private val FONTS = HashMap<Font, FontHandle>()
    private val BOUNDS = FloatArray(4)

    private val COLOR: NVGColor = NVGColor.malloc()
    private val PAINT: NVGPaint = NVGPaint.malloc()
    private val SCISSORS = ArrayDeque<FloatArray>()

    /** NanoVG texture handle per classpath image path; 0 = load failed (cached so it warns once). */
    private val IMAGES = HashMap<String, Int>()

    /** Classpath location of the bundled dashboard font (also works headless, without a resource manager). */
    private const val FONT_RESOURCE = "/assets/skyblock/font.ttf"

    private fun ensureInit() {
        if (initialized) return
        vg = nvgCreate(NVG_ANTIALIAS or NVG_STENCIL_STROKES)
        if (vg == 0L) throw IllegalStateException("Failed to initialize NanoVG")
        try {
            defaultFontRef = Font(
                "peek-default",
                NVGRenderer::class.java.getResourceAsStream(FONT_RESOURCE)
                    ?: throw IllegalStateException("Missing bundled font $FONT_RESOURCE"),
            )
            getFontId(defaultFontRef)
        } catch (e: Exception) {
            throw IllegalStateException("Failed to load dashboard font", e)
        }
        initialized = true
    }

    @JvmStatic
    fun defaultFont(): Font {
        ensureInit()
        return defaultFontRef
    }

    /** Device pixel ratio (framebuffer px / screen px); 2 on HiDPI, 1 otherwise. */
    private fun devicePixelRatio(): Float {
        val window = Minecraft.getInstance().window
        return if (window.screenWidth == 0) 1f else window.width.toFloat() / window.screenWidth
    }

    /** `dpr` = framebuffer px per logical px; defaults to the game window's ratio (pass it when headless). */
    @JvmStatic
    @JvmOverloads
    fun beginFrame(width: Float, height: Float, dpr: Float = devicePixelRatio()) {
        ensureInit()
        if (drawing) throw IllegalStateException("[NVGRenderer] beginFrame called while already drawing")
        nvgBeginFrame(vg, width / dpr, height / dpr, dpr)
        nvgTextAlign(vg, NVG_ALIGN_LEFT or NVG_ALIGN_TOP)
        drawing = true
    }

    @JvmStatic
    fun endFrame() {
        if (!drawing) throw IllegalStateException("[NVGRenderer] endFrame called while not drawing")
        nvgEndFrame(vg)
        drawing = false
    }

    // --- transforms -------------------------------------------------------

    @JvmStatic fun push() = nvgSave(vg)

    @JvmStatic fun pop() = nvgRestore(vg)

    @JvmStatic fun scale(x: Float, y: Float) = nvgScale(vg, x, y)

    @JvmStatic fun translate(x: Float, y: Float) = nvgTranslate(vg, x, y)

    @JvmStatic fun globalAlpha(alpha: Float) = nvgGlobalAlpha(vg, alpha.coerceIn(0f, 1f))

    @JvmStatic
    fun pushScissor(x: Float, y: Float, w: Float, h: Float) {
        SCISSORS.push(floatArrayOf(x, y, w, h))
        nvgScissor(vg, x, y, w, h)
    }

    @JvmStatic
    fun popScissor() {
        nvgResetScissor(vg)
        if (!SCISSORS.isEmpty()) SCISSORS.pop()
        val prev = SCISSORS.peek()
        if (prev != null) nvgScissor(vg, prev[0], prev[1], prev[2], prev[3])
    }

    // --- primitives -------------------------------------------------------

    /** Filled rounded rectangle. */
    @JvmStatic
    fun rect(x: Float, y: Float, w: Float, h: Float, argb: Int, radius: Float) {
        nvgBeginPath(vg)
        nvgRoundedRect(vg, x, y, w, h + 0.5f, radius)
        color(argb)
        nvgFillColor(vg, COLOR)
        nvgFill(vg)
    }

    /** Filled rectangle. */
    @JvmStatic
    fun rect(x: Float, y: Float, w: Float, h: Float, argb: Int) {
        nvgBeginPath(vg)
        nvgRect(vg, x, y, w, h + 0.5f)
        color(argb)
        nvgFillColor(vg, COLOR)
        nvgFill(vg)
    }

    /** Rounded outline. */
    @JvmStatic
    fun hollowRect(x: Float, y: Float, w: Float, h: Float, thickness: Float, argb: Int, radius: Float) {
        nvgBeginPath(vg)
        nvgRoundedRect(vg, x, y, w, h, radius)
        nvgStrokeWidth(vg, thickness)
        color(argb)
        nvgStrokeColor(vg, COLOR)
        nvgStroke(vg)
    }

    @JvmStatic
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float, argb: Int) {
        nvgBeginPath(vg)
        nvgMoveTo(vg, x1, y1)
        nvgLineTo(vg, x2, y2)
        nvgStrokeWidth(vg, thickness)
        color(argb)
        nvgStrokeColor(vg, COLOR)
        nvgStroke(vg)
    }

    @JvmStatic
    fun circle(x: Float, y: Float, radius: Float, argb: Int) {
        nvgBeginPath(vg)
        nvgCircle(vg, x, y, radius)
        color(argb)
        nvgFillColor(vg, COLOR)
        nvgFill(vg)
    }

    /** Draws the image at classpath resource `path` (PNG/JPG; decoded + cached on first use) into a rect. */
    @JvmStatic
    fun image(path: String, x: Float, y: Float, w: Float, h: Float) {
        val handle = IMAGES.getOrPut(path) { loadImage(path) }
        if (handle == 0) return
        nvgImagePattern(vg, x, y, w, h, 0f, handle, 1f, PAINT)
        nvgBeginPath(vg)
        nvgRect(vg, x, y, w, h)
        nvgFillPaint(vg, PAINT)
        nvgFill(vg)
    }

    /** Decodes a classpath image into a NanoVG texture; returns 0 (and warns) when missing/undecodable. */
    private fun loadImage(path: String): Int {
        val stream = NVGRenderer::class.java.getResourceAsStream(path)
        if (stream == null) {
            System.err.println("[NVGRenderer] missing image resource $path")
            return 0
        }
        val bytes = stream.use { it.readAllBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.flip()
        val handle = nvgCreateImageMem(vg, 0, buffer)
        if (handle == 0) System.err.println("[NVGRenderer] failed to decode image $path")
        return handle
    }

    // --- text -------------------------------------------------------------

    @JvmStatic
    @JvmOverloads
    fun text(text: String, x: Float, y: Float, size: Float, argb: Int, font: Font = defaultFont()) {
        nvgFontSize(vg, size)
        nvgFontFaceId(vg, getFontId(font))
        color(argb)
        nvgFillColor(vg, COLOR)
        nvgText(vg, x, y + 0.5f, text)
    }

    @JvmStatic
    @JvmOverloads
    fun textWidth(text: String, size: Float, font: Font = defaultFont()): Float {
        nvgFontSize(vg, size)
        nvgFontFaceId(vg, getFontId(font))
        return nvgTextBounds(vg, 0f, 0f, text, BOUNDS)
    }

    // --- internals --------------------------------------------------------

    private fun color(argb: Int) {
        nvgRGBA(
            ((argb shr 16) and 0xFF).toByte(),
            ((argb shr 8) and 0xFF).toByte(),
            (argb and 0xFF).toByte(),
            ((argb ushr 24) and 0xFF).toByte(),
            COLOR,
        )
    }

    private fun getFontId(font: Font): Int {
        var handle = FONTS[font]
        if (handle == null) {
            val buffer = font.buffer()
            val id = nvgCreateFontMem(vg, font.name, buffer, false)
            handle = FontHandle(id, buffer)
            FONTS[font] = handle
        }
        return handle.id
    }

    /** Keeps a strong reference to the buffer NanoVG retains (freeData=false). */
    private class FontHandle(val id: Int, @Suppress("unused") val buffer: ByteBuffer)
}
