package org.peekaddons.skyblock.client.dungeon

import java.util.UUID

/**
 * A party member as seen in the dungeon tab list: the profile [uuid], the plain [name] (formatting/rank
 * stripped), the [dungeonClass] and [classLevel] parsed from their tab entry (`-1` level = unknown), and
 * whether the entry is the local player ([self]).
 */
data class DungeonPlayer(
    @get:JvmName("uuid") val uuid: UUID,
    @get:JvmName("name") val name: String,
    @get:JvmName("dungeonClass") val dungeonClass: DungeonClass,
    @get:JvmName("classLevel") val classLevel: Int,
    @get:JvmName("self") val self: Boolean,
) {
    fun withClass(newClass: DungeonClass, newLevel: Int): DungeonPlayer =
        copy(dungeonClass = newClass, classLevel = newLevel)

    override fun toString(): String =
        "$name (${dungeonClass.displayName()}${if (classLevel >= 0) " $classLevel" else ""})" +
            if (self) " [you]" else ""
}
