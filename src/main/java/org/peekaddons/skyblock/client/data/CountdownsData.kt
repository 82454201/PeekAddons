package org.peekaddons.skyblock.client.data

/**
 * Gson POJO for `config/peekaddons/countdowns.json`: widget key → its definition. The key doubles as the
 * widget's HUD position id (drag it in `/pa hud`), so renaming a key forgets its saved position. Each entry's
 * `countdown` describes a timer that starts when a run phase begins and counts down on the HUD:
 *
 * ```json
 * {
 *   "thunder": {
 *     "countdown": { "text": "THUNDER", "time": 28, "type": "seconds", "startWhen": "STORM" }
 *   }
 * }
 * ```
 *
 * `time` is the duration in the unit named by `type` (`"seconds"`, the default, or `"tick"` for raw server
 * ticks); `text` is the label drawn next to the ticking seconds; `startWhen` names a
 * [org.peekaddons.skyblock.client.dungeon.CountdownStart] (the phase table in the data README); `route`
 * optionally names a routes.json route — the widget then shows only while the local class has that route's
 * dashboard toggle on. A db-block's `followsCountdown` refers to a countdown here by its key. Compiled by
 * [org.peekaddons.skyblock.client.dungeon.Countdowns].
 */
class CountdownsData : LinkedHashMap<String, CountdownsData.Entry>() {

    class Entry {
        @JvmField var countdown: CountdownDef? = null
    }

    class CountdownDef {
        @JvmField var time: Double = 0.0
        @JvmField var text: String? = null
        @JvmField var type: String? = null
        @JvmField var startWhen: String? = null
        @JvmField var route: String? = null
    }
}
