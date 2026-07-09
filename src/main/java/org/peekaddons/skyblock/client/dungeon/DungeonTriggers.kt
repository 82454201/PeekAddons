package org.peekaddons.skyblock.client.dungeon

/**
 * Centralized Hypixel-specific strings used to drive the dungeon state machine.
 *
 * **These must be verified against the live game.** Hypixel occasionally rewords boss dialogue, and exact
 * punctuation/casing matters for `contains` matching. All matching done by the manager is `contains`,
 * case-insensitive, against the cleaned (formatting-stripped) chat line, so partial fragments are intentional.
 */
object DungeonTriggers {

    // --- Run lifecycle -----------------------------------------------------

    /** Shown by the guide NPC right as the entrance door opens and the run begins. */
    @JvmField
    val DUNGEON_STARTED = arrayOf(
        "[NPC] Mort:", // Mort greets the party as the door opens
        "starting in 1 second", // tail of the pre-start countdown
    )

    /** Appears in the chat/scoreboard when the boss room loads. */
    const val BOSS_ROOM_HINT = "[BOSS]"

    /** Run completion — boss defeated / loot chest available. */
    @JvmField
    val DUNGEON_COMPLETE = arrayOf("Defeated", "Master Mode Catacombs", "EXTRA STATS")

    // --- F7 / M7 Wither King boss phase dialogue (start-of-phase boss lines) ---

    @JvmField val PHASE_MAXOR = arrayOf("[BOSS] Maxor:")
    @JvmField val PHASE_STORM = arrayOf("[BOSS] Storm:")
    @JvmField val PHASE_GOLDOR = arrayOf("[BOSS] Goldor:", "trespass into my domain")
    @JvmField val PHASE_NECRON = arrayOf("[BOSS] Necron:", "I have been freed")
    @JvmField val PHASE_DRAGONS = arrayOf("[BOSS] Necron: All this for nothing", "[BOSS] Wither King:")

    // --- Section-progression cues (Goldor) ---------------------------------
    // Hypixel destroys the gate between sections the moment a section is fully cleared and announces it — that
    // single line is the reliable "advanced one section" signal (how OdinClient tracks it too). "The Core
    // entrance is opening!" marks the final section clearing. GoldorSections re-arms on the terminal opener.
    const val GOLDOR_TERMINALS_START = "trespass into my domain"
    const val GATE_DESTROYED = "the gate has been destroyed"
    const val CORE_ENTRANCE_OPENING = "the core entrance is opening"
}
