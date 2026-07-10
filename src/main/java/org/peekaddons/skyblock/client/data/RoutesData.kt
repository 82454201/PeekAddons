package org.peekaddons.skyblock.client.data

/**
 * Gson POJO for `config/peekaddons/routes.json`: route key → its assignment. The key names a
 * [org.peekaddons.skyblock.client.dungeon.DungeonMechanic] (`jsonKey` or alias, e.g. `"earlyEnter2"`/`"ee2"`);
 * `classes` lists the dungeon classes that run the route and `bosses` the boss phases it shows in
 * (`"GOLDOR"` or `"BOSS_GOLDOR"` both parse). Elements tagged with the route's mechanic are drawn only for
 * those classes in those phases; a mechanic with no entry here stays ungoverned (shown wherever placed).
 *
 * ```json
 * { "earlyEnter2": { "classes": ["Archer", "Mage"], "bosses": ["GOLDOR"] } }
 * ```
 */
class RoutesData : LinkedHashMap<String, RoutesData.RouteDef>() {

    class RouteDef {
        @JvmField var classes: List<String> = emptyList()
        @JvmField var bosses: List<String> = emptyList()
    }
}
