package org.peekaddons.skyblock.client.config

/**
 * Positions of the movable on-screen HUD widgets (e.g. the "Early Enter 2" countdown), edited via `/pa hud`.
 * Serialized to JSON by Gson as part of [PeekConfig]. Each position is the widget's center, stored normalized
 * to the screen (`0..1` of the GUI-scaled width/height) so a widget keeps its relative spot across
 * resolutions and GUI scales.
 */
class HudConfig {

    class Pos {
        @JvmField var x = 0f
        @JvmField var y = 0f
        @JvmField var scale = 1.0f

        constructor()

        constructor(x: Float, y: Float) {
            this.x = x
            this.y = y
        }

        constructor(x: Float, y: Float, scale: Float) {
            this.x = x
            this.y = y
            this.scale = scale
        }

        fun set(x: Float, y: Float) {
            this.x = x
            this.y = y
        }

        fun set(x: Float, y: Float, scale: Float) {
            this.x = x
            this.y = y
            this.scale = scale
        }

        fun add(dx: Float, dy: Float) {
            this.x += dx
            this.y += dy
        }
    }

    /** Widget centers keyed by widget id. Absent widgets fall back to their built-in default. */
    @JvmField var widgets: MutableMap<String, Pos> = HashMap()

    /** The stored position for a widget, seeding the given default the first time it's asked for. */
    fun positionOr(id: String, defaultX: Float, defaultY: Float): Pos =
        widgets.getOrPut(id) { Pos(defaultX, defaultY) }
}
