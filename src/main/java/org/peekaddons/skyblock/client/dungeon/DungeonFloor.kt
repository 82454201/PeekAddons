package org.peekaddons.skyblock.client.dungeon

import java.util.Locale

/**
 * Catacombs floors. The mod currently focuses on [F7], but the full set is modelled so the scoreboard parser
 * can identify which floor the player is on and the guide can stay dormant on every other floor.
 */
enum class DungeonFloor(private val display: String, private val shortToken: String) {
    ENTRANCE("Entrance", "E"),
    F1("Floor 1", "F1"),
    F2("Floor 2", "F2"),
    F3("Floor 3", "F3"),
    F4("Floor 4", "F4"),
    F5("Floor 5", "F5"),
    F6("Floor 6", "F6"),
    F7("Floor 7", "F7"),
    M1("Master 1", "M1"),
    M2("Master 2", "M2"),
    M3("Master 3", "M3"),
    M4("Master 4", "M4"),
    M5("Master 5", "M5"),
    M6("Master 6", "M6"),
    M7("Master 7", "M7"),
    UNKNOWN("Unknown", "?");

    fun displayName(): String = display

    /** Short token as it appears on the scoreboard, e.g. `"F7"` / `"M7"`. */
    fun token(): String = shortToken

    /** True for the Wither King fight floors (F7 and M7) this mod targets. */
    fun isSeventh(): Boolean = this == F7 || this == M7

    companion object {
        /**
         * Parses the floor token from a scoreboard line such as `"The Catacombs (F7)"`. Master floors are
         * checked before normal floors so `"M7"` is not mistaken for `"7"`.
         */
        @JvmStatic
        fun fromScoreboard(line: String?): DungeonFloor {
            if (line == null) return UNKNOWN
            val upper = line.uppercase(Locale.ROOT)
            // Match the longest/most-specific tokens first.
            for (floor in arrayOf(M1, M2, M3, M4, M5, M6, M7, F1, F2, F3, F4, F5, F6, F7)) {
                if (upper.contains("(${floor.shortToken})")) return floor
            }
            if (upper.contains("ENTRANCE")) return ENTRANCE
            return UNKNOWN
        }
    }
}
