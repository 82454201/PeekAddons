package org.peekaddons.skyblock.client.dungeon

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Mutable snapshot of the current dungeon run. Owned by [DungeonManager]; read by the UI / waypoint layer.
 * State changes are pushed to [Listener]s so the rendering code can react (e.g. swap the waypoint set when the
 * boss phase changes) without polling.
 */
@JvmSuppressWildcards
class DungeonState {

    /** Subscribe to be notified when the run's phase, floor, or party composition changes. */
    interface Listener {
        fun onPhaseChanged(previous: DungeonPhase, current: DungeonPhase) {}
        fun onPartyUpdated(party: List<DungeonPlayer>) {}
        fun onLocalClassResolved(dungeonClass: DungeonClass) {}
    }

    private val listeners = CopyOnWriteArrayList<Listener>()

    private var currentFloor = DungeonFloor.UNKNOWN
    private var currentPhase = DungeonPhase.NONE
    private var phaseStartMillis = System.currentTimeMillis()
    private var currentLocalClass = DungeonClass.UNKNOWN
    private var currentParty: List<DungeonPlayer> = emptyList()

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    // --- reads ---

    fun floor(): DungeonFloor = currentFloor

    fun phase(): DungeonPhase = currentPhase

    /** Milliseconds elapsed since the current phase began — used for time-sequenced waypoints. */
    fun millisInPhase(): Long = System.currentTimeMillis() - phaseStartMillis

    fun localClass(): DungeonClass = currentLocalClass

    fun party(): List<DungeonPlayer> = currentParty

    fun inDungeon(): Boolean = currentPhase.isInDungeon()

    fun inBoss(): Boolean = currentPhase.isInBoss()

    /** True when we're in the boss room of the floor this mod targets (F7/M7). */
    fun inSeventhFloorBoss(): Boolean = currentPhase.isInBoss() && currentFloor.isSeventh()

    // --- writes (internal: only the manager mutates state) ---

    internal fun setFloor(newFloor: DungeonFloor) {
        currentFloor = newFloor
    }

    internal fun setPhase(newPhase: DungeonPhase) {
        if (newPhase == currentPhase) return
        val previous = currentPhase
        currentPhase = newPhase
        phaseStartMillis = System.currentTimeMillis()
        for (listener in listeners) listener.onPhaseChanged(previous, newPhase)
    }

    internal fun setParty(newParty: List<DungeonPlayer>) {
        currentParty = ArrayList(newParty) // immutable snapshot (like List.copyOf)
        for (listener in listeners) listener.onPartyUpdated(currentParty)

        var resolved = DungeonClass.UNKNOWN
        for (player in currentParty) {
            if (player.self) {
                resolved = player.dungeonClass
                break
            }
        }
        if (resolved.isKnown() && resolved != currentLocalClass) {
            currentLocalClass = resolved
            for (listener in listeners) listener.onLocalClassResolved(resolved)
        }
    }

    /** Resets everything back to "not in a dungeon". */
    internal fun reset() {
        setPhase(DungeonPhase.NONE)
        currentFloor = DungeonFloor.UNKNOWN
        currentLocalClass = DungeonClass.UNKNOWN
        currentParty = emptyList()
    }
}
