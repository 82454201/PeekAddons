package org.peekaddons.skyblock.client.gui.dashboard

import org.peekaddons.skyblock.client.data.ThemeData
import org.slf4j.LoggerFactory

/**
 * Dashboard palette + layout metrics, in the spirit of IQ Addons. All colors packed ARGB; metrics are
 * GUI-scaled pixels. The built-in dark defaults live in [reset]; `config/peekaddons/theme.json` (seeded
 * from the bundled default, re-read by `/pa reload`) overrides any subset by name via [apply] — a missing
 * key keeps its default, so a partial file is fine and deleting an entry restores the stock look on the
 * next reload.
 */
object Theme {

    private val LOGGER = LoggerFactory.getLogger("skyblock/theme")

    // --- colors (packed ARGB) -----------------------------------------------

    /** Dim drawn over the game behind the window. */
    @JvmField var SCREEN_DIM = 0

    @JvmField var WINDOW_BG = 0
    @JvmField var TITLE_BAR_BG = 0
    @JvmField var SIDEBAR_BG = 0
    @JvmField var PANEL_BG = 0
    @JvmField var TOPBAR_BG = 0

    @JvmField var ROW_BG = 0
    @JvmField var ROW_BG_HOVER = 0

    /** Section-header bar in a panel body — the topbar's look, darkened. */
    @JvmField var HEADER_BG = 0

    /** Backing bar of a tree title row (the parent carrying a tree's master toggle) — panel bg, brightened. */
    @JvmField var TREE_TITLE_BG = 0

    @JvmField var ACCENT = 0
    @JvmField var ACCENT_DIM = 0

    @JvmField var TEXT = 0
    @JvmField var TEXT_MUTED = 0
    @JvmField var TEXT_ON_ACCENT = 0

    @JvmField var TOGGLE_OFF = 0
    @JvmField var TOGGLE_KNOB = 0

    /** Outline around the toggle switch track, on both states. */
    @JvmField var TOGGLE_OUTLINE = 0

    @JvmField var DIVIDER = 0

    /** Tree guide lines connecting a parent row to its indented children (Callouts panel). */
    @JvmField var TREE_LINE = 0

    /** The faint background text in a class panel's bottom-right corner (the class name). */
    @JvmField var WATERMARK = 0

    // --- layout metrics (GUI-scaled px) ---------------------------------------

    @JvmField var PANEL_W = 0
    @JvmField var PANEL_H = 0
    @JvmField var TITLE_H = 0
    @JvmField var SIDEBAR_W = 0
    @JvmField var TOPBAR_H = 0

    /** Vertical distance between the tops of consecutive control rows. */
    @JvmField var ROW_STEP = 0

    /** Height of a section header bar. */
    @JvmField var HEADER_H = 0

    /** Vertical breathing room above and below a section header bar. */
    @JvmField var HEADER_GAP = 0

    /** Width of the label column in a Callouts row, before the editable text field. */
    @JvmField var CALLOUT_LABEL_W = 0

    /** How far tree-child rows are inset from their parent row's left edge. */
    @JvmField var TREE_INDENT = 0

    /** Corner radius of every panel/control rectangle; 0 = fully sharp edges. */
    @JvmField var CORNER_RADIUS = 0f

    /** Size of the toggle switch control (the knob scales with the height). */
    @JvmField var TOGGLE_W = 0
    @JvmField var TOGGLE_H = 0

    @JvmField var FONT = 0f

    /** Font size of the class-name background text. */
    @JvmField var WATERMARK_SIZE = 0f

    init {
        reset()
    }

    /** The built-in dark defaults (also what `theme.json` keys fall back to when absent). */
    private fun reset() {
        SCREEN_DIM = 0x90000000.toInt()
        WINDOW_BG = 0xFF1B1B20.toInt()
        TITLE_BAR_BG = 0xFF202027.toInt()
        SIDEBAR_BG = 0xFF202027.toInt()
        PANEL_BG = 0xFF26262E.toInt()
        TOPBAR_BG = 0xFF2C2C36.toInt()
        ROW_BG = 0xFF2E2E38.toInt()
        ROW_BG_HOVER = 0xFF353541.toInt()
        HEADER_BG = 0xFF22222A.toInt()
        TREE_TITLE_BG = 0xFF3A3A47.toInt()
        ACCENT = 0xFF4F9DF7.toInt()
        ACCENT_DIM = 0xFF34527A.toInt()
        TEXT = 0xFFE6E6EA.toInt()
        TEXT_MUTED = 0xFF9A9AA6.toInt()
        TEXT_ON_ACCENT = 0xFFFFFFFF.toInt()
        TOGGLE_OFF = 0xFF3A3A44.toInt()
        TOGGLE_KNOB = 0xFFE6E6EA.toInt()
        TOGGLE_OUTLINE = 0xFF5A5A66.toInt()
        DIVIDER = 0xFF15151A.toInt()
        TREE_LINE = 0xFF3A3A44.toInt()
        WATERMARK = 0x1AFFFFFF

        PANEL_W = 380
        PANEL_H = 286
        TITLE_H = 20
        SIDEBAR_W = 104
        TOPBAR_H = 24
        ROW_STEP = 24
        HEADER_H = 20
        HEADER_GAP = 4
        CALLOUT_LABEL_W = 110
        TREE_INDENT = 14
        CORNER_RADIUS = 0f
        TOGGLE_W = 28
        TOGGLE_H = 14
        FONT = 9f
        WATERMARK_SIZE = 26f
    }

    /** Resets to the defaults, then overrides from `theme.json` values by name. Unknown keys warn. */
    @JvmStatic
    fun apply(data: ThemeData) {
        reset()
        for ((key, hex) in data.colors) {
            val argb = parseColor(hex)
            if (argb == null) {
                LOGGER.warn("theme.json: bad color '{}' for '{}' (want #RRGGBB or #AARRGGBB)", hex, key)
                continue
            }
            when (key) {
                "screenDim" -> SCREEN_DIM = argb
                "windowBg" -> WINDOW_BG = argb
                "titleBarBg" -> TITLE_BAR_BG = argb
                "sidebarBg" -> SIDEBAR_BG = argb
                "panelBg" -> PANEL_BG = argb
                "topbarBg" -> TOPBAR_BG = argb
                "rowBg" -> ROW_BG = argb
                "rowBgHover" -> ROW_BG_HOVER = argb
                "headerBg" -> HEADER_BG = argb
                "treeTitleBg" -> TREE_TITLE_BG = argb
                "accent" -> ACCENT = argb
                "accentDim" -> ACCENT_DIM = argb
                "text" -> TEXT = argb
                "textMuted" -> TEXT_MUTED = argb
                "textOnAccent" -> TEXT_ON_ACCENT = argb
                "toggleOff" -> TOGGLE_OFF = argb
                "toggleKnob" -> TOGGLE_KNOB = argb
                "toggleOutline" -> TOGGLE_OUTLINE = argb
                "divider" -> DIVIDER = argb
                "treeLine" -> TREE_LINE = argb
                "watermark" -> WATERMARK = argb
                else -> LOGGER.warn("theme.json: unknown color key '{}'", key)
            }
        }
        for ((key, value) in data.layout) {
            when (key) {
                "panelWidth" -> PANEL_W = value.toInt()
                "panelHeight" -> PANEL_H = value.toInt()
                "titleHeight" -> TITLE_H = value.toInt()
                "sidebarWidth" -> SIDEBAR_W = value.toInt()
                "topbarHeight" -> TOPBAR_H = value.toInt()
                "rowStep" -> ROW_STEP = value.toInt()
                "headerHeight" -> HEADER_H = value.toInt()
                "headerGap" -> HEADER_GAP = value.toInt()
                "calloutLabelWidth" -> CALLOUT_LABEL_W = value.toInt()
                "treeIndent" -> TREE_INDENT = value.toInt()
                "cornerRadius" -> CORNER_RADIUS = value
                "toggleWidth" -> TOGGLE_W = value.toInt()
                "toggleHeight" -> TOGGLE_H = value.toInt()
                "fontSize" -> FONT = value
                "watermarkSize" -> WATERMARK_SIZE = value
                else -> LOGGER.warn("theme.json: unknown layout key '{}'", key)
            }
        }
    }

    /** Parses `#RRGGBB` (implied opaque) or `#AARRGGBB` into packed ARGB, or `null` if malformed. */
    private fun parseColor(hex: String): Int? {
        val s = hex.removePrefix("#")
        return try {
            when (s.length) {
                6 -> 0xFF000000.toInt() or s.toInt(16)
                8 -> s.toLong(16).toInt()
                else -> null
            }
        } catch (e: NumberFormatException) {
            null
        }
    }
}
