package org.peekaddons.skyblock.client.dungeon

/**
 * A special F7/M7 boss-room mechanic a class can be assigned to run — Early Enter 2/3 and Coring. Unlike the
 * fixed boss [DungeonPhase]s, these aren't tied to a particular class: any class's JSON can nest elements
 * under a mechanic's [jsonKey] (a `mechanics` group), and they then show only when that class has the mechanic
 * enabled in its [org.peekaddons.skyblock.client.config.ClassConfig].
 */
enum class DungeonMechanic(private val key: String, private val display: String, private vararg val aliases: String) {
    EARLY_ENTER_2("earlyEnter2", "Early Enter 2", "ee2"),
    EARLY_ENTER_3("earlyEnter3", "Early Enter 3", "ee3"),
    CORING("coring", "Coring", "core");

    /** The token used to tag JSON data (`"mechanic": "<jsonKey>"` or the `mechanics` map key). */
    fun jsonKey(): String = key

    fun displayName(): String = display

    companion object {
        /** The mechanic for a JSON mechanic token, or `null` if the token is null/blank/unknown. */
        @JvmStatic
        fun fromKey(key: String?): DungeonMechanic? {
            if (key.isNullOrBlank()) return null
            val norm = key.trim()
            for (mechanic in entries) {
                if (mechanic.key.equals(norm, ignoreCase = true)) return mechanic
                for (alias in mechanic.aliases) {
                    if (alias.equals(norm, ignoreCase = true)) return mechanic
                }
            }
            return null
        }
    }
}
