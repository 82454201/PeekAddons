package org.peekaddons.skyblock.client.config

/* Positions of the movable on-screen HUD widgets (e.g. the "Early Enter 2" countdown), edited via /pa hud */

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
    }

    /* Widget centers keyed by widget id. Absent widgets fall back to their built-in default. */
    @JvmField var widgets: MutableMap<String, Pos> = HashMap()

    /* The stored position for a widget, seeding the given default the first time it's asked for. */
    fun positionOr(id: String, defaultX: Float, defaultY: Float): Pos =
        widgets.getOrPut(id) { Pos(defaultX, defaultY) }
}
