package org.peekaddons.skyblock.client.dungeon;

import java.util.Locale;

/**
 * Catacombs floors. The mod currently focuses on {@link #F7}, but the full set is
 * modelled so the scoreboard parser can identify which floor the player is on and the
 * guide can stay dormant on every other floor.
 */
public enum DungeonFloor {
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

    private final String displayName;
    /** Short token as it appears on the scoreboard, e.g. {@code "F7"} / {@code "M7"}. */
    private final String token;

    DungeonFloor(String displayName, String token) {
        this.displayName = displayName;
        this.token = token;
    }

    public String displayName() {
        return displayName;
    }

    public String token() {
        return token;
    }

    /** True for the Wither King fight floors (F7 and M7) this mod targets. */
    public boolean isSeventh() {
        return this == F7 || this == M7;
    }

    /**
     * Parses the floor token from a scoreboard line such as {@code "The Catacombs (F7)"}.
     * Master floors are checked before normal floors so {@code "M7"} is not mistaken for {@code "7"}.
     */
    public static DungeonFloor fromScoreboard(String line) {
        if (line == null) {
            return UNKNOWN;
        }
        String upper = line.toUpperCase(Locale.ROOT);
        // Match the longest/most-specific tokens first.
        for (DungeonFloor floor : new DungeonFloor[] {M1, M2, M3, M4, M5, M6, M7, F1, F2, F3, F4, F5, F6, F7}) {
            if (upper.contains("(" + floor.token + ")")) {
                return floor;
            }
        }
        if (upper.contains("ENTRANCE")) {
            return ENTRANCE;
        }
        return UNKNOWN;
    }
}
