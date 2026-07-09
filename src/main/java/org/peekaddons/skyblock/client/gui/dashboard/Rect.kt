package org.peekaddons.skyblock.client.gui.dashboard

/** Simple rectangle with hit-testing, used for both rendering and click handling. */
data class Rect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h

    fun contains(px: Number, py: Number): Boolean {
        val fx = px.toDouble()
        val fy = py.toDouble()
        return fx >= x && fx < x + w && fy >= y && fy < y + h
    }
}
