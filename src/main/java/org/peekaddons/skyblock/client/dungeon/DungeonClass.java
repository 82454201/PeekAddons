package org.peekaddons.skyblock.client.dungeon;

import java.util.Locale;

public enum DungeonClass {
    ARCHER("Archer"),
    BERSERK("Berserk"),
    HEALER("Healer"),
    MAGE("Mage"),
    TANK("Tank"),
    UNKNOWN("Unknown"); // For Development or unchosen class

    private final String displayName;

    DungeonClass(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static DungeonClass fromText(String text) {
        if (text == null || text.isBlank()) {
            return UNKNOWN;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (DungeonClass dungeonClass : values()) {
            if (dungeonClass != UNKNOWN && lower.contains(dungeonClass.displayName.toLowerCase(Locale.ROOT))) {
                return dungeonClass;
            }
        }
        return UNKNOWN;
    }

    public boolean isKnown() {
        return this != UNKNOWN;
    }
}
