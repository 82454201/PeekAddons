package org.peekaddons.skyblock.client.data

/**
 * Gson POJO for `config/peekaddons/theme.json`: the dashboard palette + layout overrides, applied by
 * [org.peekaddons.skyblock.client.gui.dashboard.Theme.apply]. `colors` values are `#RRGGBB` (opaque) or
 * `#AARRGGBB` hex strings; `layout` values are GUI-scaled pixels. Both maps are keyed by name and any
 * subset may be present — missing keys keep the built-in default.
 */
class ThemeData {
    @JvmField var colors: Map<String, String> = emptyMap()
    @JvmField var layout: Map<String, Float> = emptyMap()
}
