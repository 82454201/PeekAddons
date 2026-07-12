package org.peekaddons.skyblock.client.data

/**
 * Gson POJO for the route roster in `config/peekaddons/routes/` — ONE FILE PER ROUTE, the filename
 * (minus `.json`) being the route key (e.g. `earlyEnter2.json`), assembled into this map in filename
 * order. **The folder IS the roster** — a route exists by having a file there; there is no fixed list in
 * code. The dashboard toggle label is derived from the key (`"earlyEnter2"` → "Early
 * Enter 2"), or set explicitly with `"name"` — element tags, presets, and countdown gates resolve
 * either form, matched case-insensitively and ignoring `_`/`-`/spaces.
 * Keys that share a display name are ONE route: one dashboard toggle (labeled with the shared name) gates
 * all of them, while each key's own elements still show only in its own `bosses` phases.
 *
 * A route declares WHERE it shows — `bosses` lists the boss phases (`"GOLDOR"` or `"BOSS_GOLDOR"` both
 * parse) — plus, optionally, its own placed [elements] in the same shape as a phase body
 * (`spots`/`paths`/`dbBlocks`/`labels`/`blockTriggers`, flat or nested in `sections`), written directly
 * inside the route object. There is no class assignment: every class gets a dashboard toggle for every route and opts in or
 * out itself; route elements are defined once and drawn for whichever classes have the toggle on. An
 * optional `"defaultOn": false` keeps the route out of a brand-new class config's pre-enabled set (the
 * config lists exactly what's on, so anything not listed — including future routes — is off).
 *
 * ```json
 * {
 *   "earlyEnter2": {
 *     "name": "Early Enter 2",
 *     "bosses": ["GOLDOR"],
 *     "sections": { "1": { "spots": [ { "label": "Early Enter 2", "pos": [95, 121, 121] } ] } }
 *   }
 * }
 * ```
 */
class RoutesData : LinkedHashMap<String, RoutesData.RouteDef>() {

    class RouteDef {
        @JvmField var bosses: List<String> = emptyList()

        /**
         * Dashboard toggle label; `null` derives it from the route key ("earlyEnter2" → "Early Enter 2").
         * Routes resolving to the same name merge into one shared dashboard toggle.
         */
        @JvmField var name: String? = null

        /**
         * Guide key (`guide.json` `timedMessages`) shown on the Guide widget when one of this route's
         * `bosses` phases starts — sugar for a `callouts` entry at `atSec` 0, gated by the route toggle.
         */
        @JvmField var guide: String? = null

        /** Whether the route is pre-enabled in a brand-new class config. */
        @JvmField var defaultOn: Boolean = true

        /** The route's own elements (parsed from the same object by the phase-data deserializer). */
        @JvmField var elements: JSONData.PhaseData = JSONData.PhaseData()
    }
}
