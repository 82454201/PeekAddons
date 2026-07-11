package org.peekaddons.skyblock.client.dungeon

import java.util.Locale

/**
 * Centralized Hypixel-specific strings used to drive the dungeon state machine.
 *
 * **These must be verified against the live game.** Hypixel occasionally rewords boss dialogue, and exact
 * punctuation matters for `contains` matching. The manager matches with `contains` against the cleaned,
 * lowercased chat line, so the arrays are stored pre-lowercased via [lower] — write the strings here in the
 * game's original casing for readability, and keep the fragments partial on purpose.
 */
object DungeonTriggers {

    // --- Run lifecycle -----------------------------------------------------

    /** Shown by the guide NPC right as the entrance door opens and the run begins. */
    @JvmField
    val DUNGEON_STARTED = lower(
        "[NPC] Mort:", // Mort greets the party as the door opens
        "starting in 1 second", // tail of the pre-start countdown
    )

    /** Run completion — boss defeated / loot chest available. */
    @JvmField
    val DUNGEON_COMPLETE = lower("Defeated", "Master Mode Catacombs", "EXTRA STATS")

    // --- F7 / M7 Wither King boss phase dialogue (start-of-phase boss lines) ---

    @JvmField val PHASE_MAXOR = lower("[BOSS] Maxor:")
    @JvmField val PHASE_STORM = lower("[BOSS] Storm:")
    @JvmField val PHASE_GOLDOR = lower("[BOSS] Goldor:", "trespass into my domain")
    @JvmField val PHASE_NECRON = lower("[BOSS] Necron:", "I have been freed")
    @JvmField val PHASE_DRAGONS = lower("[BOSS] Necron: All this for nothing", "[BOSS] Wither King:")

    /**
     * Storm's spawn line, the STORM countdown opener. Fired directly (not just via the phase change) so a
     * wipe restart — which re-speaks the line without changing the phase — re-arms the countdowns.
     */
    const val STORM_SPAWN = "pathetic maxor, just like expected"

    // --- Section-progression cues (Goldor) ---------------------------------
    // Hypixel destroys the gate between sections the moment a section is fully cleared and announces it — that
    // single line is the reliable "advanced one section" signal (how OdinClient tracks it too). "The Core
    // entrance is opening!" marks the final section clearing. GoldorSections re-arms on the terminal opener.
    const val GOLDOR_TERMINALS_START = "trespass into my domain"
    const val GATE_DESTROYED = "the gate has been destroyed"
    const val CORE_ENTRANCE_OPENING = "the core entrance is opening"

    /** Lowercases the trigger fragments once at class init, so matching never re-lowercases per chat line. */
    private fun lower(vararg strings: String): Array<String> =
        Array(strings.size) { strings[it].lowercase(Locale.ROOT) }
}
