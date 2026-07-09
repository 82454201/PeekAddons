package org.peekaddons.skyblock.client.gui.dashboard

/** Dark, rounded-panel color palette for the dashboard, in the spirit of IQ Addons. All values packed ARGB. */
object Theme {
    /** Dim drawn over the game behind the window. */
    val SCREEN_DIM = 0x90000000.toInt()

    val WINDOW_BG = 0xFF1B1B20.toInt()
    val TITLE_BAR_BG = 0xFF202027.toInt()
    val SIDEBAR_BG = 0xFF202027.toInt()
    val PANEL_BG = 0xFF26262E.toInt()
    val TOPBAR_BG = 0xFF2C2C36.toInt()

    val ROW_BG = 0xFF2E2E38.toInt()
    val ROW_BG_HOVER = 0xFF353541.toInt()

    val ACCENT = 0xFF4F9DF7.toInt()
    val ACCENT_DIM = 0xFF34527A.toInt()

    val TEXT = 0xFFE6E6EA.toInt()
    val TEXT_MUTED = 0xFF9A9AA6.toInt()
    val TEXT_ON_ACCENT = 0xFFFFFFFF.toInt()

    val TOGGLE_OFF = 0xFF3A3A44.toInt()
    val TOGGLE_KNOB = 0xFFE6E6EA.toInt()

    val DIVIDER = 0xFF15151A.toInt()
    val CLOSE_HOVER = 0xFFE0556B.toInt()
}
