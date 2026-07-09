package org.peekaddons.skyblock.client.config

import org.peekaddons.skyblock.client.dungeon.DungeonMechanic
import org.peekaddons.skyblock.client.dungeon.DungeonPhase

/** Per-class settings shown in a class panel of the dashboard. Serialized to JSON by Gson. */
class ClassConfig() {

    /** Whether the waypoint guide is active when playing this class. */
    @JvmField var enabled = true

    /** Color used for this class's waypoints. */
    @JvmField var color: WaypointColor = WaypointColor.AQUA

    // Per-boss waypoint visibility. Toggling one off only hides that boss's waypoints.
    @JvmField var showMaxor = true
    @JvmField var showStorm = true
    @JvmField var showGoldor = true
    @JvmField var showNecron = true

    // Per-class boss-room mechanics (see DungeonMechanic); a mechanic-nested element shows only when the class
    // running it has the mechanic enabled here.
    /** Run "Early Enter 2" — also shows the "EARLY ENTER 2" Goldor countdown when playing this class. */
    @JvmField var earlyEnter2 = true

    /** Run "Early Enter 3". */
    @JvmField var earlyEnter3 = true

    /** Run the coring mechanism. */
    @JvmField var coring = true

    constructor(color: WaypointColor) : this() {
        this.color = color
    }

    /** Whether this class's waypoints for the given boss phase should be drawn. */
    fun phaseVisible(phase: DungeonPhase): Boolean = when (phase) {
        DungeonPhase.BOSS_MAXOR -> showMaxor
        DungeonPhase.BOSS_STORM -> showStorm
        DungeonPhase.BOSS_GOLDOR -> showGoldor
        DungeonPhase.BOSS_NECRON -> showNecron
        else -> true
    }

    /** Whether this class is set to run the given mechanic (so its tagged spots/blocks/labels show). */
    fun mechanicEnabled(mechanic: DungeonMechanic): Boolean = when (mechanic) {
        DungeonMechanic.EARLY_ENTER_2 -> earlyEnter2
        DungeonMechanic.EARLY_ENTER_3 -> earlyEnter3
        DungeonMechanic.CORING -> coring
    }

    /** Sets whether this class runs the given mechanic (the dashboard route toggle). */
    fun setMechanicEnabled(mechanic: DungeonMechanic, enabled: Boolean) {
        when (mechanic) {
            DungeonMechanic.EARLY_ENTER_2 -> earlyEnter2 = enabled
            DungeonMechanic.EARLY_ENTER_3 -> earlyEnter3 = enabled
            DungeonMechanic.CORING -> coring = enabled
        }
    }

    /**
     * Whether an element tagged with the given JSON mechanic key shows for this class. Untagged elements
     * (`null`) and unknown keys aren't gated, so they always show.
     */
    fun allowsMechanic(jsonKey: String?): Boolean {
        val mechanic = DungeonMechanic.fromKey(jsonKey)
        return mechanic == null || mechanicEnabled(mechanic)
    }
}
