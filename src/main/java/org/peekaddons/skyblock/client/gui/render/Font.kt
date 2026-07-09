package org.peekaddons.skyblock.client.gui.render

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A TTF font for NanoVG, identified by name. The raw bytes are cached so a fresh direct [ByteBuffer] can be
 * handed to `nvgCreateFontMem`, which keeps a reference to it. Equality is by [name] (so it can key the font
 * cache).
 */
class Font(val name: String, input: InputStream) {

    private val bytes: ByteArray = try {
        input.use { it.readAllBytes() }
    } catch (e: IOException) {
        throw IllegalStateException("Failed to read font $name", e)
    }

    /** A new native-order direct buffer with the font bytes (NanoVG retains it; keep a reference). */
    fun buffer(): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.flip()
        return buffer
    }

    override fun hashCode(): Int = name.hashCode()

    override fun equals(other: Any?): Boolean = other is Font && name == other.name
}
