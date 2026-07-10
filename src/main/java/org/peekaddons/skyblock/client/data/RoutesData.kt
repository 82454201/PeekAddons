package org.peekaddons.skyblock.client.data

/**
 * Gson POJO for `config/peekaddons/routes.json`: route key → its definition. The key names a
 * [org.peekaddons.skyblock.client.dungeon.DungeonMechanic] (`jsonKey` or alias, e.g. `"earlyEnter2"`/`"ee2"`).
 *
 * A route declares WHO runs it and WHERE — `classes` lists the dungeon classes assigned to it and `bosses`
 * the boss phases it shows in (`"GOLDOR"` or `"BOSS_GOLDOR"` both parse) — plus, optionally, its own placed
 * [elements] in the same shape as a phase body (`spots`/`paths`/`dbBlocks`/`labels`, flat or nested in
 * `sections`), written directly inside the route object. Route elements are defined once and drawn for every
 * assigned class in every assigned phase, so a shared route like Early Enter 2 lives here instead of being
 * duplicated across class files.
 *
 * ```json
 * {
 *   "earlyEnter2": {
 *     "classes": ["Archer", "Mage"],
 *     "bosses": ["GOLDOR"],
 *     "sections": { "1": { "spots": [ { "label": "Early Enter 2", "pos": [95, 121, 121] } ] } }
 *   }
 * }
 * ```
 */
class RoutesData : LinkedHashMap<String, RoutesData.RouteDef>() {

    class RouteDef {
        @JvmField var classes: List<String> = emptyList()
        @JvmField var bosses: List<String> = emptyList()

        /** The route's own elements (parsed from the same object by the phase-data deserializer). */
        @JvmField var elements: JSONData.PhaseData = JSONData.PhaseData()
    }
}
