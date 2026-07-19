package org.peekaddons.skyblock.client.gui.hud.widgets

import net.minecraft.network.chat.Component

/**
 * One movable on-screen HUD element (e.g. the "Early Enter 2" countdown). A widget supplies the text to draw
 * — [liveComponent] for the real HUD (or `null` to stay hidden) and [sampleText] for the `/pa hud` editor,
 * where it must always be visible so it can be dragged. Its position is stored in
 * [org.peekaddons.skyblock.client.config.HudConfig] under [id], defaulting to [defaultX]/[defaultY].
 */
abstract class Widget protected constructor(
    val id: String,
    val name: String,
    /** Default center X, normalized to the screen width (0..1). */
    val defaultX: Float,
    /** Default center Y, normalized to the screen height (0..1). */
    val defaultY: Float,
) {

    /** The (possibly formatted) text to draw on the live HUD right now, or `null` to stay hidden. */
    abstract fun liveComponent(): Component?

    /** Placeholder text shown in the `/pa hud` editor so the widget is always positionable. */
    abstract fun sampleText(): String

    /** Text color (packed ARGB). */
    open fun color(): Int = 0xFFFFD23F.toInt()

    /** Backing-box color (packed ARGB) drawn behind the text on the live HUD, or 0 for no box. */
    open fun background(): Int = 0
}
