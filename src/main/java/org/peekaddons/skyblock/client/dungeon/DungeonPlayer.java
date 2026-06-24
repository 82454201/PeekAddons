package org.peekaddons.skyblock.client.dungeon;

import java.util.UUID;

/**
 * A party member as seen in the dungeon tab list.
 *
 * @param uuid        the player's profile UUID (stable identifier across ticks)
 * @param name        the plain username (formatting and rank prefix stripped)
 * @param dungeonClass the class parsed from their tab entry
 * @param classLevel  the class level parsed from their tab entry, or {@code -1} if unknown
 * @param self        whether this entry is the local player
 */
public record DungeonPlayer(
        UUID uuid,
        String name,
        DungeonClass dungeonClass,
        int classLevel,
        boolean self) {

    public DungeonPlayer withClass(DungeonClass newClass, int newLevel) {
        return new DungeonPlayer(uuid, name, newClass, newLevel, self);
    }

    @Override
    public String toString() {
        return name + " (" + dungeonClass.displayName()
                + (classLevel >= 0 ? " " + classLevel : "") + ")"
                + (self ? " [you]" : "");
    }
}
