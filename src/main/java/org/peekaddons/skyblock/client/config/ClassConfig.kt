package org.peekaddons.skyblock.client.config

import com.google.gson.annotations.SerializedName
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.dungeon.RouteKey
import java.util.EnumSet

class ClassConfig() {

    /* Whether the waypoint guide is active when playing this class. */
    @JvmField var enabled = true

    /* Color used for this class's waypoints. */
    @JvmField var color: WaypointColor = WaypointColor.AQUA

    /* Boss phases whose in-world waypoints this class has hidden (dashboard per-boss toggles). */
    @JvmField var hiddenPhases: MutableSet<DungeonPhase> = EnumSet.noneOf(DungeonPhase::class.java)

    /*
     * The routes.json routes this class runs, as route tokens matched through RouteKey.normalize (so older
     * saved forms like EARLY_ENTER_2 keep matching earlyEnter2). Everything absent is off. Older builds
     * persisted this under "enabledMechanics"; both keys load.
     */
    @SerializedName(value = "enabledRoutes", alternate = ["enabledMechanics"])
    @JvmField var enabledRoutes: MutableSet<String> = LinkedHashSet()

    /*
     * Answers to routeEnabled keyed by the query token, so the per-element checks the waypoint builder runs
     * every tick cost one map hit instead of re-normalizing the whole list. Cleared whenever the list
     * changes; transient so Gson skips it. Mutate enabledRoutes only through the methods below.
     */
    @Transient
    private val routeChecks = HashMap<String, Boolean>()

    constructor(color: WaypointColor) : this() {
        this.color = color
    }

    /** Whether this class's waypoints for the given boss phase should be drawn. */
    fun phaseVisible(phase: DungeonPhase): Boolean = phase !in hiddenPhases

    /** Sets whether this class's waypoints for the given boss phase are drawn (the dashboard toggle). */
    fun setPhaseVisible(phase: DungeonPhase, visible: Boolean) {
        if (visible) hiddenPhases.remove(phase) else hiddenPhases.add(phase)
    }

    /** Whether this class is set to run the given route (so its tagged spots/blocks/labels show). */
    fun routeEnabled(route: String): Boolean =
        routeChecks.getOrPut(route) { enabledRoutes.any { RouteKey.matches(it, route) } }

    /** Sets whether this class runs the given route (the dashboard route toggle). */
    fun setRouteEnabled(route: String, enabled: Boolean) {
        enabledRoutes.removeIf { RouteKey.matches(it, route) }
        if (enabled) enabledRoutes.add(route)
        routeChecks.clear()
    }

    /** Replaces the enabled-route list wholesale (preset apply). */
    fun replaceRoutes(routes: Collection<String>) {
        enabledRoutes.clear()
        enabledRoutes.addAll(routes)
        routeChecks.clear()
    }
}
