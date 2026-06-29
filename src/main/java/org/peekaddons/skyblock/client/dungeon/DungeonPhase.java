package org.peekaddons.skyblock.client.dungeon;

public enum DungeonPhase {

    NONE(false, false),
    READY(false, false),
    CLEARING(false, false),
    BOSS_ENTERED(true, false),
    BOSS_MAXOR(true, false),
    BOSS_STORM(true, false),
    BOSS_GOLDOR(true, true),
    BOSS_NECRON(true, false),
    BOSS_DRAGONS(true, false),
    COMPLETE(false, false);

    private final boolean inBoss;
    private final boolean terminalPhase;

    DungeonPhase(boolean inBoss, boolean terminalPhase) {
        this.inBoss = inBoss;
        this.terminalPhase = terminalPhase;
    }


    // Returns whether we are currently in any boss phase (including BOSS_ENTERED).
    public boolean isInBoss() {
        return inBoss;
    }


    // Returns whether the player is inside a dungeon run at all.
    public boolean isInDungeon() {
        return this != NONE;
    }


    // The terminal phase is the one where class assignment and waypoints matter most.
    public boolean isTerminalPhase() {
        return terminalPhase;
    }


    // Convenience method: are we in the boss fight but not yet in the terminal phase?
    public boolean isActiveBossFight() {
        return inBoss && !terminalPhase;
    }
}