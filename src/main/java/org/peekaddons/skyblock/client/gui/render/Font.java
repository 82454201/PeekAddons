package org.peekaddons.skyblock.client.gui.render;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * A TTF font for NanoVG, identified by name. The raw bytes are cached so a fresh direct
 * {@link ByteBuffer} can be handed to {@code nvgCreateFontMem}, which keeps a reference to it.
 */
public final class Font {

    private final String name;
    private final byte[] bytes;

    public Font(String name, InputStream in) {
        this.name = name;
        try (InputStream stream = in) {
            this.bytes = stream.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read font " + name, e);
        }
    }

    public String name() {
        return name;
    }

    /** A new native-order direct buffer with the font bytes (NanoVG retains it; keep a reference). */
    public ByteBuffer buffer() {
        ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());
        buffer.put(bytes);
        buffer.flip();
        return buffer;
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Font font && name.equals(font.name);
    }
}
