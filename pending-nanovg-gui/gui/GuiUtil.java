package org.peekaddons.skyblock.client.gui;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Low-level drawing helpers. Minecraft's {@link GuiGraphics} only fills axis-aligned rectangles,
 * so rounded corners are faked with a "plus" of three rectangles — cheap and good enough for the
 * dashboard's soft-corner look without custom shaders.
 */
public final class GuiUtil {

    private GuiUtil() {
    }

    /** Filled rectangle with {@code radius}px rounded corners. */
    public static void roundedRect(GuiGraphics g, Rect r, int radius, int color) {
        roundedRect(g, r.x(), r.y(), r.w(), r.h(), radius, color);
    }

    public static void roundedRect(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
        int x2 = x + w;
        int y2 = y + h;
        radius = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        if (radius == 0) {
            g.fill(x, y, x2, y2, color);
            return;
        }
        // Center band (full height) + two side bands (corner-inset height) = rounded corners.
        g.fill(x + radius, y, x2 - radius, y2, color);
        g.fill(x, y + radius, x + radius, y2 - radius, color);
        g.fill(x2 - radius, y + radius, x2, y2 - radius, color);
    }

    /** 1px outline (non-rounded) — used for subtle dividers/borders. */
    public static void outline(GuiGraphics g, Rect r, int color) {
        g.fill(r.x(), r.y(), r.right(), r.y() + 1, color);
        g.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), color);
        g.fill(r.x(), r.y(), r.x() + 1, r.bottom(), color);
        g.fill(r.right() - 1, r.y(), r.right(), r.bottom(), color);
    }

    /** A pill-shaped on/off toggle. Returns nothing; caller owns the clickable {@link Rect}. */
    public static void toggle(GuiGraphics g, Rect r, boolean on) {
        int track = on ? Theme.ACCENT : Theme.TOGGLE_OFF;
        roundedRect(g, r, r.h() / 2, track);
        int knobSize = r.h() - 4;
        int knobX = on ? r.right() - knobSize - 2 : r.x() + 2;
        roundedRect(g, knobX, r.y() + 2, knobSize, knobSize, knobSize / 2, Theme.TOGGLE_KNOB);
    }

    /** Small filled square swatch (used next to a color name). */
    public static void swatch(GuiGraphics g, int x, int y, int size, int color) {
        roundedRect(g, x, y, size, size, 2, color);
    }
}
