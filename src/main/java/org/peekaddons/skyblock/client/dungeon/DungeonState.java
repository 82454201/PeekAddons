package org.peekaddons.skyblock.client.dungeon;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Mutable snapshot of the current dungeon run. Owned by {@link DungeonManager}; read by the UI /
 * waypoint layer. State changes are pushed to {@link Listener}s so the rendering code can react
 * (e.g. swap the waypoint set when the boss phase changes) without polling.
 */
public final class DungeonState {

    /** Subscribe to be notified when the run's phase, floor, or party composition changes. */
    public interface Listener {
        default void onPhaseChanged(DungeonPhase previous, DungeonPhase current) {
        }

        default void onPartyUpdated(List<DungeonPlayer> party) {
        }

        default void onLocalClassResolved(DungeonClass dungeonClass) {
        }
    }

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private DungeonFloor floor = DungeonFloor.UNKNOWN;
    private DungeonPhase phase = DungeonPhase.NONE;
    private long phaseStartMillis = System.currentTimeMillis();
    private DungeonClass localClass = DungeonClass.UNKNOWN;
    private List<DungeonPlayer> party = List.of();

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    // --- reads ---

    public DungeonFloor floor() {
        return floor;
    }

    public DungeonPhase phase() {
        return phase;
    }

    /** Milliseconds elapsed since the current phase began — used for time-sequenced waypoints. */
    public long millisInPhase() {
        return System.currentTimeMillis() - phaseStartMillis;
    }

    public DungeonClass localClass() {
        return localClass;
    }

    public List<DungeonPlayer> party() {
        return party;
    }

    public boolean inDungeon() {
        return phase.isInDungeon();
    }

    public boolean inBoss() {
        return phase.isInBoss();
    }

    /** True when we're in the boss room of the floor this mod targets (F7/M7). */
    public boolean inSeventhFloorBoss() {
        return phase.isInBoss() && floor.isSeventh();
    }

    // --- writes (package-private: only the manager mutates state) ---

    void setFloor(DungeonFloor newFloor) {
        this.floor = newFloor;
    }

    void setPhase(DungeonPhase newPhase) {
        if (newPhase == this.phase) {
            return;
        }
        DungeonPhase previous = this.phase;
        this.phase = newPhase;
        this.phaseStartMillis = System.currentTimeMillis();
        for (Listener listener : listeners) {
            listener.onPhaseChanged(previous, newPhase);
        }
    }

    void setParty(List<DungeonPlayer> newParty) {
        this.party = List.copyOf(newParty);
        for (Listener listener : listeners) {
            listener.onPartyUpdated(this.party);
        }

        DungeonClass resolved = DungeonClass.UNKNOWN;
        for (DungeonPlayer player : this.party) {
            if (player.self()) {
                resolved = player.dungeonClass();
                break;
            }
        }
        if (resolved.isKnown() && resolved != this.localClass) {
            this.localClass = resolved;
            for (Listener listener : listeners) {
                listener.onLocalClassResolved(resolved);
            }
        }
    }

    /** Resets everything back to "not in a dungeon". */
    void reset() {
        setPhase(DungeonPhase.NONE);
        this.floor = DungeonFloor.UNKNOWN;
        this.localClass = DungeonClass.UNKNOWN;
        this.party = List.of();
    }
}
