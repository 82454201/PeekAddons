package org.peekaddons.skyblock.client.config;

/** Named preset colors for class waypoints, cycled through in the dashboard. */
public enum WaypointColor {
    AQUA("Aqua", 0xFF55FFFF),
    BLUE("Blue", 0xFF5599FF),
    GREEN("Green", 0xFF55FF55),
    YELLOW("Yellow", 0xFFFFFF55),
    ORANGE("Orange", 0xFFFFAA00),
    RED("Red", 0xFFFF5555),
    PURPLE("Purple", 0xFFAA55FF),
    WHITE("White", 0xFFFFFFFF);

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

    public int argb() {
        return argb;
    }

    /** The next color in the cycle, wrapping around. */
    public WaypointColor next() {
        WaypointColor[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
