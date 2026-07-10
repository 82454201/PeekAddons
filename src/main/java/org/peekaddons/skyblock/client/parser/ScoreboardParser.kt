package org.peekaddons.skyblock.client.parser

import net.minecraft.client.Minecraft
import net.minecraft.world.scores.DisplaySlot
import net.minecraft.world.scores.Objective
import org.peekaddons.skyblock.client.dungeon.DungeonFloor
import org.peekaddons.skyblock.client.util.TextUtil

/**
 * Reads the sidebar scoreboard, which on Hypixel SkyBlock carries the current area, floor and run timer. Each
 * visible line is reconstructed from the scoreboard team prefix/suffix, the same way Hypixel renders it.
 *
 * NOTE: the scoreboard API is version-sensitive; if the build fails here, only the method names in this class
 * need adjusting for the exact 26.1.2 mappings.
 */
object ScoreboardParser {

    /** The cleaned sidebar title (e.g. `"SKYBLOCK"`), or empty string if unavailable. */
    @JvmStatic
    fun title(): String {
        val objective = sidebarObjective() ?: return ""
        return TextUtil.clean(objective.displayName)
    }

    /** All visible sidebar lines, top to bottom, with formatting stripped. */
    @JvmStatic
    fun lines(): List<String> {
        val level = Minecraft.getInstance().level ?: return emptyList()
        val scoreboard = level.scoreboard
        val objective = sidebarObjective() ?: return emptyList()

        // Scores are ordered by value ascending; the sidebar shows them descending.
        val scores = ArrayList(scoreboard.listPlayerScores(objective))
        scores.sortByDescending { it.value() }

        val result = ArrayList<String>(scores.size)
        for (score in scores) {
            val owner = score.owner()
            val team = scoreboard.getPlayersTeam(owner)
            val line = if (team != null) {
                TextUtil.clean(team.playerPrefix) + TextUtil.clean(team.playerSuffix)
            } else {
                owner
            }
            val stripped = TextUtil.stripFormatting(line)
            if (stripped.isNotBlank()) result.add(stripped)
        }
        return result
    }

    /** True when the sidebar title identifies a Hypixel SkyBlock server. */
    @JvmStatic
    fun onSkyblock(): Boolean = title().contains("SKYBLOCK", ignoreCase = true)

    /** Determines the current floor from the sidebar, scanning all lines for a floor token. */
    @JvmStatic
    fun currentFloor(): DungeonFloor {
        for (line in lines()) {
            val floor = DungeonFloor.fromScoreboard(line)
            if (floor != DungeonFloor.UNKNOWN) return floor
        }
        return DungeonFloor.UNKNOWN
    }

    /** True if any sidebar line contains the given text (case-insensitive). */
    @JvmStatic
    fun anyLineContains(needle: String): Boolean {
        val lower = needle.lowercase()
        return lines().any { it.lowercase().contains(lower) }
    }

    private fun sidebarObjective(): Objective? {
        val level = Minecraft.getInstance().level ?: return null
        return level.scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR)
    }
}
