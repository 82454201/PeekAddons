package org.peekaddons.skyblock.client.config;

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

    public ClassConfig() {
    }

    public ClassConfig(WaypointColor color) {
        this.color = color;
    }
}
