package org.peekaddons.skyblock.client.config

import org.peekaddons.skyblock.client.dungeon.DungeonMechanic
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import java.util.EnumSet

/**
 * Per-class settings shown in a class panel of the dashboard. Serialized to JSON by Gson.
 *
 * The per-boss and per-mechanic toggles are stored as "switched-off" sets rather than one boolean field per
 * phase/mechanic, so adding a phase or mechanic needs no config change and everything defaults to on (an
 * empty set). Gson serializes the enums by name.
 */
class ClassConfig() {

    /** Whether the waypoint guide is active when playing this class. */
    @JvmField var enabled = true

    /** Color used for this class's waypoints. */
    @JvmField var color: WaypointColor = WaypointColor.AQUA

    /** Boss phases whose in-world waypoints this class has hidden (dashboard per-boss toggles). */
    @JvmField var hiddenPhases: MutableSet<DungeonPhase> = EnumSet.noneOf(DungeonPhase::class.java)

    /**
     * Mechanics this class is set NOT to run (see [DungeonMechanic]); a mechanic-nested element shows only
     * when the class running it has the mechanic enabled here.
     */
    @JvmField var disabledMechanics: MutableSet<DungeonMechanic> = EnumSet.noneOf(DungeonMechanic::class.java)

    constructor(color: WaypointColor) : this() {
        this.color = color
    }

    /** Whether this class's waypoints for the given boss phase should be drawn. */
    fun phaseVisible(phase: DungeonPhase): Boolean = phase !in hiddenPhases

    /** Sets whether this class's waypoints for the given boss phase are drawn (the dashboard toggle). */
    fun setPhaseVisible(phase: DungeonPhase, visible: Boolean) {
        if (visible) hiddenPhases.remove(phase) else hiddenPhases.add(phase)
    }

    /** Whether this class is set to run the given mechanic (so its tagged spots/blocks/labels show). */
    fun mechanicEnabled(mechanic: DungeonMechanic): Boolean = mechanic !in disabledMechanics

    /** Sets whether this class runs the given mechanic (the dashboard route toggle). */
    fun setMechanicEnabled(mechanic: DungeonMechanic, enabled: Boolean) {
        if (enabled) disabledMechanics.remove(mechanic) else disabledMechanics.add(mechanic)
    }
}
