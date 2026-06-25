package org.peekaddons.skyblock.client.config;

import org.peekaddons.skyblock.client.dungeon.DungeonPhase;

/** Per-class settings shown in a class panel of the dashboard. Serialized to JSON by Gson. */
public final class ClassConfig {

    /** Whether the waypoint guide is active when playing this class. */
    public boolean enabled = true;

    /** Color used for this class's waypoints. */
    public WaypointColor color = WaypointColor.AQUA;

    /** Show the boss-phase timer overlay while playing this class. */
    public boolean showPhaseTimer = true;

    /** Goldor terminal this class is guided to. */
    public TerminalAssignment terminal = TerminalAssignment.AUTO;

    // Per-boss waypoint visibility. Toggling one off only hides that boss's waypoints — the phase
    // machine and timers keep running, so the next boss's waypoints still appear on schedule.
    public boolean showMaxor = true;
    public boolean showStorm = true;
    public boolean showGoldor = true;
    public boolean showNecron = true;

    public ClassConfig() {
    }

    public ClassConfig(WaypointColor color) {
        this.color = color;
    }

    /** Whether this class's waypoints for the given boss phase should be drawn. */
    public boolean phaseVisible(DungeonPhase phase) {
        return switch (phase) {
            case BOSS_MAXOR -> showMaxor;
            case BOSS_STORM -> showStorm;
            case BOSS_GOLDOR -> showGoldor;
            case BOSS_NECRON -> showNecron;
            default -> true;
        };
    }
}
