package org.peekaddons.skyblock.client.config

import net.minecraft.util.Mth

/** Named preset colors for class waypoints, cycled through in the dashboard. */
enum class WaypointColor(private val labelText: String, private val baseArgb: Int) {
    AQUA("Aqua", 0xFF55FFFF.toInt()),
    BLUE("Blue", 0xFF5599FF.toInt()),
    GREEN("Green", 0xFF55FF55.toInt()),
    YELLOW("Yellow", 0xFFFFFF55.toInt()),
    ORANGE("Orange", 0xFFFFAA00.toInt()),
    RED("Red", 0xFFFF5555.toInt()),
    PURPLE("Purple", 0xFFAA55FF.toInt()),
    WHITE("White", 0xFFFFFFFF.toInt()),

    /** Animated RGB rainbow — [argb] returns a time-varying hue (sentinel base color). */
    CHROMA("Chroma", 0);

    fun label(): String = labelText

    /** Packed ARGB. For [CHROMA] this is a live rainbow value based on the wall clock. */
    fun argb(): Int = if (this == CHROMA) chroma() else baseArgb

    /** The next color in the cycle, wrapping around. */
    fun next(): WaypointColor = entries[(ordinal + 1) % entries.size]

    companion object {
        /** Time for the chroma hue to make a full loop, in millis. */
        private const val CHROMA_PERIOD_MS = 4000L

        private fun chroma(): Int {
            val hue = (System.currentTimeMillis() % CHROMA_PERIOD_MS) / CHROMA_PERIOD_MS.toFloat()
            return 0xFF000000.toInt() or (Mth.hsvToRgb(hue, 0.85f, 1.0f) and 0xFFFFFF)
        }
    }
}
