package org.peekaddons.skyblock.client.dungeon;

/**
 * Coarse state of the current run, plus the per-boss phases of the F7/M7 Wither King fight.
 *
 * <p>The non-boss values track the overall run; the {@code BOSS_*} values are the five
 * phases of the seventh-floor boss, which is where this mod's waypoint guidance lives.
 */
public enum DungeonPhase {
    /** Not in a dungeon at all (lobby, hub, other game). */
    NONE,
    /** Inside a dungeon, before the entrance door opens. */
    READY,
    /** The door has opened; the party is clearing rooms toward the boss. */
    CLEARING,
    /** Loaded into the boss room, fight not yet started. */
    BOSS_ENTERED,

    /** Phase 1 — Maxor: follow the moving boss / dodge. */
    BOSS_MAXOR,
    /** Phase 2 — Storm: clear adds and survive the lightning. */
    BOSS_STORM,
    /** Phase 3 — Goldor: the terminals / devices / levers puzzle (class-assigned). */
    BOSS_GOLDOR,
    /** Phase 4 — Necron: DPS the boss while dodging pillars/laser. */
    BOSS_NECRON,
    /** Phase 5 — Wither dragons / cleanup after Necron dies. */
    BOSS_DRAGONS,

    /** Run finished (boss dead, loot chest available). */
    COMPLETE;

    public boolean isInBoss() {
        return this == BOSS_ENTERED
                || this == BOSS_MAXOR
                || this == BOSS_STORM
                || this == BOSS_GOLDOR
                || this == BOSS_NECRON
                || this == BOSS_DRAGONS;
    }

    public boolean isInDungeon() {
        return this != NONE;
    }

    /** The terminal phase is the one where class assignment and waypoints matter most. */
    public boolean isTerminalPhase() {
        return this == BOSS_GOLDOR;
    }
}
