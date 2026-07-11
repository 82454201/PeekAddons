package org.peekaddons.skyblock.client.dungeon

import java.util.Locale

/**
 * The moments a `countdowns.json` countdown can start from (its `startWhen` field). These mirror the run
 * boundaries Odin's Time Split module uses, which is finer-grained than [DungeonPhase] in one spot: the
 * Goldor phase is split into [TERMINALS] (Goldor's "trespass" opener) and [GOLDOR] (the core entrance
 * opening once the terminals are done). The full table, with each trigger line, lives in the data README.
 */
enum class CountdownStart {

    /** The run begins — Mort greets the party as the entrance opens. */
    DUNGEON_START,
    /** Maxor's phase begins (first `[BOSS] Maxor:` line). */
    MAXOR,
    /** Storm's phase begins (`Pathetic Maxor, just like expected.`). */
    STORM,
    /** Goldor terminals begin (`Who dares trespass into my domain?`). */
    TERMINALS,
    /** Terminals done — `The Core entrance is opening!` (Odin's "Goldor" split). */
    GOLDOR,
    /** Necron's phase begins. */
    NECRON,
    /** The M7 dragons (Wither King) phase begins. */
    DRAGONS;

    companion object {

        /** Parses a `startWhen` value — case-insensitive, accepting the aliases in the README — or `null`. */
        @JvmStatic
        fun fromName(name: String?): CountdownStart? {
            if (name.isNullOrBlank()) return null
            return when (name.trim().uppercase(Locale.ROOT)) {
                "DUNGEON_START", "START", "CLEARING" -> DUNGEON_START
                "MAXOR", "BOSS_MAXOR" -> MAXOR
                "STORM", "BOSS_STORM" -> STORM
                "TERMINALS", "TERMS", "BOSS_GOLDOR" -> TERMINALS
                "GOLDOR", "CORE_OPENING", "CORE" -> GOLDOR
                "NECRON", "BOSS_NECRON" -> NECRON
                "DRAGONS", "BOSS_DRAGONS", "WITHER_KING" -> DRAGONS
                else -> null
            }
        }

        /**
         * The start point a [DungeonPhase] transition fires, or `null` for phases that aren't start points.
         * [GOLDOR] has no phase of its own — it fires off the core-entrance chat line instead.
         */
        @JvmStatic
        fun fromPhase(phase: DungeonPhase): CountdownStart? = when (phase) {
            DungeonPhase.CLEARING -> DUNGEON_START
            DungeonPhase.BOSS_MAXOR -> MAXOR
            DungeonPhase.BOSS_STORM -> STORM
            DungeonPhase.BOSS_GOLDOR -> TERMINALS
            DungeonPhase.BOSS_NECRON -> NECRON
            DungeonPhase.BOSS_DRAGONS -> DRAGONS
            else -> null
        }
    }
}
