package org.peekaddons.skyblock.client.dungeon

/**
 * The moments a countdown can start from — a route-declared countdown starts at [fromPhase] of each boss
 * phase its route lists. These mirror the run boundaries Odin's Time Split module uses, which is
 * finer-grained than [DungeonPhase] in one spot: the Goldor phase is split into [TERMINALS] (Goldor's
 * "trespass" opener) and [GOLDOR] (the core entrance opening once the terminals are done).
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
