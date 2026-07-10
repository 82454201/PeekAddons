package org.peekaddons.skyblock.client.dungeon

import java.util.Locale

/**
 * The five dungeon classes. [aliases] are extra lowercase tokens [fromText] accepts — Hypixel's tab list
 * shows the class as "Berserk", so that token must keep resolving even though we display "Berserker".
 */
enum class DungeonClass(private val display: String, private vararg val aliases: String) {
    ARCHER("Archer"),
    BERSERKER("Berserker", "berserk"),
    HEALER("Healer"),
    MAGE("Mage"),
    TANK("Tank"),
    UNKNOWN("Unknown"); // For Development or unchosen class

    fun displayName(): String = display

    fun isKnown(): Boolean = this != UNKNOWN

    companion object {
        @JvmStatic
        fun fromText(text: String?): DungeonClass {
            if (text.isNullOrBlank()) return UNKNOWN
            val lower = text.lowercase(Locale.ROOT)
            for (dungeonClass in entries) {
                if (dungeonClass == UNKNOWN) continue
                if (lower.contains(dungeonClass.display.lowercase(Locale.ROOT))) return dungeonClass
                for (alias in dungeonClass.aliases) {
                    if (lower.contains(alias)) return dungeonClass
                }
            }
            return UNKNOWN
        }
    }
}
