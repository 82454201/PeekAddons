package org.peekaddons.skyblock.client.dungeon

import java.util.Locale

enum class DungeonClass(private val display: String) {
    ARCHER("Archer"),
    BERSERK("Berserk"),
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
                if (dungeonClass != UNKNOWN && lower.contains(dungeonClass.display.lowercase(Locale.ROOT))) {
                    return dungeonClass
                }
            }
            return UNKNOWN
        }
    }
}
