package org.peekaddons.skyblock.client.dungeon;

/**
 * Centralized Hypixel-specific strings used to drive the dungeon state machine.
 *
 * <p><b>These must be verified against the live game.</b> Hypixel occasionally rewords boss
 * dialogue, and exact punctuation/casing matters for {@code contains} matching. Keeping every
 * magic string in one place means tuning the mod against a real run only touches this file.
 *
 * <p>All matching done by the manager is {@code contains}, case-insensitive, against the cleaned
 * (formatting-stripped) chat line, so partial fragments here are intentional and safer than full
 * sentences.
 */
public final class DungeonTriggers {

    private DungeonTriggers() {
    }

    // --- Run lifecycle -----------------------------------------------------

    /** Shown by the guide NPC right as the entrance door opens and the run begins. */
    public static final String[] DUNGEON_STARTED = {
            "[NPC] Mort:",            // Mort greets the party as the door opens
            "starting in 1 second",   // tail of the pre-start countdown
    };

    /** Appears in the chat/scoreboard when the boss room loads. */
    public static final String BOSS_ROOM_HINT = "[BOSS]";

    /** Run completion — boss defeated / loot chest available. */
    public static final String[] DUNGEON_COMPLETE = {
            "Defeated",               // "... Defeated ..." summary line
            "Master Mode Catacombs",  // summary header on M-floors
            "EXTRA STATS",
    };

    // --- F7 / M7 Wither King boss phase dialogue ---------------------------
    // Each entry is the start-of-phase boss line. Verify exact wording in-game.

    /** Phase 1 — Maxor. */
    public static final String[] PHASE_MAXOR = {
            "[BOSS] Maxor:",
    };

    /** Phase 2 — Storm. */
    public static final String[] PHASE_STORM = {
            "[BOSS] Storm:",
    };

    /** Phase 3 — Goldor (terminals / devices / levers). */
    public static final String[] PHASE_GOLDOR = {
            "[BOSS] Goldor:",
            "trespass into my domain",   // Goldor's terminal-phase opener
    };

    /** Phase 4 — Necron. */
    public static final String[] PHASE_NECRON = {
            "[BOSS] Necron:",
            "I have been freed",
    };

    /** Phase 5 — Wither dragons / cleanup after Necron dies. */
    public static final String[] PHASE_DRAGONS = {
            "[BOSS] Necron: All this for nothing",
            "[BOSS] Wither King:",
    };

    // --- Terminal-phase completion cues (Goldor) ---------------------------

    /** Hypixel announces each device/terminal/lever as it is completed by a player. */
    public static final String TERMINAL_ACTIVATED = "activated a terminal!";
    public static final String DEVICE_ACTIVATED = "activated a device!";
    public static final String LEVER_ACTIVATED = "completed a lever!";
}
