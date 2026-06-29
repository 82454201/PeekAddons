package org.peekaddons.skyblock.client.config;

import net.minecraft.util.Mth;

/** Named preset colors for class waypoints, cycled through in the dashboard. */
public enum WaypointColor {
    AQUA("Aqua", 0xFF55FFFF),
    BLUE("Blue", 0xFF5599FF),
    GREEN("Green", 0xFF55FF55),
    YELLOW("Yellow", 0xFFFFFF55),
    ORANGE("Orange", 0xFFFFAA00),
    RED("Red", 0xFFFF5555),
    PURPLE("Purple", 0xFFAA55FF),
    WHITE("White", 0xFFFFFFFF),
    /** Animated RGB rainbow — {@link #argb()} returns a time-varying hue (sentinel base color). */
    CHROMA("Chroma", 0);

    /** Time for the chroma hue to make a full loop, in millis. */
    private static final long CHROMA_PERIOD_MS = 4000L;

    private final String label;
    /** Packed ARGB, ready for {@code GuiGraphics.fill} and world rendering. */
    private final int argb;

    WaypointColor(String label, int argb) {
        this.label = label;
        this.argb = argb;
    }

    public String label() {
        return label;
    }

    /** Packed ARGB. For {@link #CHROMA} this is a live rainbow value based on the wall clock. */
    public int argb() {
        return this == CHROMA ? chroma() : argb;
    }

    private static int chroma() {
        float hue = (System.currentTimeMillis() % CHROMA_PERIOD_MS) / (float) CHROMA_PERIOD_MS;
        return 0xFF000000 | (Mth.hsvToRgb(hue, 0.85f, 1.0f) & 0xFFFFFF);
    }

    /** The next color in the cycle, wrapping around. */
    public WaypointColor next() {
        WaypointColor[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
