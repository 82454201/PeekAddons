package org.peekaddons.skyblock.client.dungeon

import java.util.Locale

enum class DungeonPhase(private val inBoss: Boolean, private val terminalPhase: Boolean) {

    NONE(false, false),
    READY(false, false),
    CLEARING(false, false),
    BOSS_ENTERED(true, false),
    BOSS_MAXOR(true, false),
    BOSS_STORM(true, false),
    BOSS_GOLDOR(true, true),
    BOSS_NECRON(true, false),
    BOSS_DRAGONS(true, false),
    COMPLETE(false, false);

    /** Whether we are currently in any boss phase (including BOSS_ENTERED). */
    fun isInBoss(): Boolean = inBoss

    /** Whether the player is inside a dungeon run at all. */
    fun isInDungeon(): Boolean = this != NONE

    /** The terminal phase is the one where class assignment and waypoints matter most. */
    fun isTerminalPhase(): Boolean = terminalPhase

    /** Are we in the boss fight but not yet in the terminal phase? */
    fun isActiveBossFight(): Boolean = inBoss && !terminalPhase

    companion object {
        /**
         * The boss phase for a short wither-lord name ({@code "MAXOR" -> BOSS_MAXOR}), also accepting the full
         * enum name. Returns [NONE] for null/blank/unknown.
         */
        @JvmStatic
        fun fromBossName(name: String?): DungeonPhase {
            if (name.isNullOrBlank()) return NONE
            val trimmed = name.trim()
            val full = "BOSS_" + trimmed.uppercase(Locale.ROOT)
            for (phase in entries) {
                if (phase.name == full || phase.name.equals(trimmed, ignoreCase = true)) {
                    return phase
                }
            }
            return NONE
        }
    }
}
