package org.peekaddons.skyblock.client.parser

import net.minecraft.client.Minecraft
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPlayer
import org.peekaddons.skyblock.client.util.TextUtil
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.regex.Pattern

/**
 * Reads the in-game tab list (player list) to determine each party member's dungeon class — the same data
 * source Odin / SkyHanni use (real-time, free, no API key). Hypixel does NOT put the class on the player's own
 * tab entry; it renders the party column on decorative entries whose profiles are fakes. A party line looks
 * like `[438] Peek82454201 ✭♲ (Tank XXXIV)`, so we read the username and `(Class Level)` straight from the
 * display text and identify the local player by matching that username (not the entry's fake profile UUID).
 */
object TabListParser {

    /** Captures the `(Class Level)` suffix, e.g. `(Healer V)` or `(Tank XXXIV)`. */
    private val CLASS_PATTERN = Pattern.compile(
        "\\((Archer|Berserk(?:er)?|Healer|Mage|Tank)\\s+([IVXLCDM]+|\\d+)\\)",
        Pattern.CASE_INSENSITIVE,
    )

    /** Strips one or more leading bracket tags (catacombs level, rank) before the username. */
    private val LEADING_TAGS = Pattern.compile("^(\\[[^\\]]*\\]\\s*)+")

    /**
     * Snapshots the current tab list and returns every entry from which a dungeon class could be parsed.
     * Non-party entries (stats columns, mobs, the bare player entry) have no class suffix and are skipped.
     */
    @JvmStatic
    fun parse(): List<DungeonPlayer> {
        val connection = Minecraft.getInstance().connection ?: return emptyList()
        val selfName = Minecraft.getInstance().player?.gameProfile?.name()
        val players = ArrayList<DungeonPlayer>()

        for (info in connection.onlinePlayers) {
            val display = info.tabListDisplayName ?: continue
            val line = TextUtil.clean(display)

            val matcher = CLASS_PATTERN.matcher(line)
            if (!matcher.find()) continue

            val dungeonClass = DungeonClass.fromText(matcher.group(1))
            val level = parseLevel(matcher.group(2))
            val name = extractName(line)
            // Identify ourselves by username in the line — the entry's profile is a Hypixel fake.
            val self = !selfName.isNullOrEmpty() && line.contains(selfName)
            val uuid = UUID.nameUUIDFromBytes(name.lowercase(Locale.ROOT).toByteArray(StandardCharsets.UTF_8))

            players.add(DungeonPlayer(uuid, name, dungeonClass, level, self))
        }
        return players
    }

    /** Convenience: the local player's parsed class, or [DungeonClass.UNKNOWN]. */
    @JvmStatic
    fun localClass(): DungeonClass {
        for (player in parse()) {
            if (player.self) return player.dungeonClass
        }
        return DungeonClass.UNKNOWN
    }

    /** Pulls the username out of a party line, e.g. `[438] Peek82454201 ✭♲ (Tank XXXIV)` -> `Peek82454201`. */
    private fun extractName(line: String): String {
        val stripped = LEADING_TAGS.matcher(line).replaceFirst("").trim()
        val space = stripped.indexOf(' ')
        return if (space > 0) stripped.substring(0, space) else stripped
    }

    private fun parseLevel(raw: String?): Int {
        if (raw.isNullOrBlank()) return -1
        if (raw.all { it.isDigit() }) return raw.toInt()
        return romanToInt(raw.uppercase())
    }

    private fun romanToInt(roman: String): Int {
        var total = 0
        var prev = 0
        for (i in roman.length - 1 downTo 0) {
            val value = when (roman[i]) {
                'I' -> 1
                'V' -> 5
                'X' -> 10
                'L' -> 50
                'C' -> 100
                'D' -> 500
                'M' -> 1000
                else -> 0
            }
            if (value == 0) return -1
            total += if (value < prev) -value else value
            prev = value
        }
        return total
    }
}
