package org.peekaddons.skyblock.client.gui;

/**
 * Dark, rounded-panel color palette for the dashboard, in the spirit of IQ Addons.
 * All values are packed ARGB.
 */
public final class Theme {

    private Theme() {
    }

    /** Dim drawn over the game behind the window. */
    public static final int SCREEN_DIM = 0x90000000;

    public static final int WINDOW_BG = 0xFF1B1B20;
    public static final int TITLE_BAR_BG = 0xFF202027;
    public static final int SIDEBAR_BG = 0xFF202027;
    public static final int PANEL_BG = 0xFF26262E;
    public static final int TOPBAR_BG = 0xFF2C2C36;

    public static final int ROW_BG = 0xFF2E2E38;
    public static final int ROW_BG_HOVER = 0xFF353541;

    public static final int ACCENT = 0xFF4F9DF7;
    public static final int ACCENT_DIM = 0xFF34527A;

    public static final int TEXT = 0xFFE6E6EA;
    public static final int TEXT_MUTED = 0xFF9A9AA6;
    public static final int TEXT_ON_ACCENT = 0xFFFFFFFF;

    public static final int TOGGLE_OFF = 0xFF3A3A44;
    public static final int TOGGLE_KNOB = 0xFFE6E6EA;

    public static final int DIVIDER = 0xFF15151A;
    public static final int CLOSE_HOVER = 0xFFE0556B;
}
