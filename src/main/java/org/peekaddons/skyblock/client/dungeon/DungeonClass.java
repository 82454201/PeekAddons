package org.peekaddons.skyblock.client.dungeon;

import java.util.Locale;

/**
 * The five Hypixel SkyBlock dungeon classes.
 *
 * <p>The {@link #displayName} is exactly how the class appears in the in-game tab list,
 * e.g. {@code (Mage 50)}, so it can be matched directly when parsing player entries.
 */
public enum DungeonClass {
    ARCHER("Archer"),
    BERSERK("Berserk"),
    HEALER("Healer"),
    MAGE("Mage"),
    TANK("Tank"),
    /** Used when the class could not be determined from the tab list yet. */
    UNKNOWN("Unknown");

    private final String displayName;

    DungeonClass(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * Resolves a class from the text Hypixel shows in the tab list. Matching is
     * case-insensitive and tolerant of surrounding text, so both {@code "Mage"} and
     * {@code "(Mage 50)"} resolve to {@link #MAGE}.
     *
     * @return the matched class, or {@link #UNKNOWN} if nothing matched
     */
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
