package org.peekaddons.skyblock.client.waypoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;

import org.peekaddons.skyblock.client.config.ClassConfig;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;

/**
 * The per-class, per-phase waypoint routes for the F7/M7 Wither King boss.
 *
 * <p>The boss room is a fixed schematic instance, so every spot sits at the same world coordinates
 * every run — these are real constants, captured live on Hypixel with {@code /pa savepos}. Each class
 * gets its own route (who goes where differs by class); {@link #forPhase} returns the local class's
 * spots for the current phase, which {@link WaypointRenderer} draws.
 *
 * <p>Only the <b>Tank</b> route is filled in so far (captured 2026-06-25). The other four classes
 * return nothing until their routes are collected the same way — add a {@code *_ROUTE} map and an entry
 * in {@link #ROUTES}; no other file changes.
 */
public final class F7Waypoints {

    private F7Waypoints() {
    }

    /** Sentinel for {@link Spot#untilSec}: the spot stays visible until the phase ends. */
    private static final int PHASE_END = Integer.MAX_VALUE;

    /**
     * A named boss-room spot at a fixed block position, shown only while the seconds elapsed in its
     * phase are in {@code [fromSec, untilSec)}. Most spots span the whole phase ({@code [0, PHASE_END)});
     * the Maxor pair uses windows to play as a timed sequence.
     */
    private record Spot(String label, BlockPos pos, int fromSec, int untilSec) {
        /** Shown for the whole phase. */
        static Spot at(String label, int x, int y, int z) {
            return new Spot(label, new BlockPos(x, y, z), 0, PHASE_END);
        }

        /** Shown only between {@code fromSec} and {@code untilSec} seconds into the phase. */
        static Spot window(String label, int x, int y, int z, int fromSec, int untilSec) {
            return new Spot(label, new BlockPos(x, y, z), fromSec, untilSec);
        }

        boolean visibleAt(int elapsedSec) {
            return elapsedSec >= fromSec && elapsedSec < untilSec;
        }
    }

    /** Tank's route through the four boss phases. */
    private static final Map<DungeonPhase, List<Spot>> TANK_ROUTE = Map.of(
            DungeonPhase.BOSS_MAXOR, List.of(
                    // Timed sequence: stand under Maxor for the first 10s, then move to the laser spot
                    // until Maxor dies (the phase ending clears both).
                    Spot.window("Under Maxor", 73, 221, 53, 0, 10),
                    Spot.window("Laser", 73, 225, 76, 10, PHASE_END)),
            DungeonPhase.BOSS_STORM, List.of(
                    Spot.at("Purple", 109, 170, 94),
                    Spot.at("Purple Pad Center", 114, 170, 94),
                    Spot.at("Purple Pad", 108, 170, 94),
                    Spot.at("Purple Stairs", 100, 168, 92),
                    Spot.at("Yellow Pillar", 46, 169, 65)),
            DungeonPhase.BOSS_GOLDOR, List.of(
                    Spot.at("Terminal 1", 110, 113, 73),
                    Spot.at("Terminal 2", 110, 119, 79),
                    Spot.at("Terminal S2", 68, 109, 122),
                    Spot.at("Terminal S3", -2, 109, 112),
                    Spot.at("Terminal S4", 41, 109, 31),
                    Spot.at("Arena", 54, 114, 92)),
            DungeonPhase.BOSS_NECRON, List.of(
                    Spot.at("Dropdown", 54, 64, 114),
                    Spot.at("Middle", 54, 65, 82)));

    /** Per-class boss routes, keyed by class then phase. Absent classes have no waypoints yet. */
    private static final Map<DungeonClass, Map<DungeonPhase, List<Spot>>> ROUTES = Map.of(
            DungeonClass.TANK, TANK_ROUTE);

    /** An on-screen callout shown once, {@code atSec} seconds into its phase. */
    public record Callout(String text, int atSec) {
    }

    /** Per-class timed callouts, keyed by class then phase. */
    private static final Map<DungeonClass, Map<DungeonPhase, List<Callout>>> CALLOUTS = Map.of(
            DungeonClass.TANK, Map.of(
                    // Fires when the Maxor sequence advances to the laser spot (see TANK_ROUTE).
                    DungeonPhase.BOSS_MAXOR, List.of(new Callout("Lead Maxor to the beam", 10))));

    /** The timed callouts for the local class in the given phase (empty if none). */
    public static List<Callout> calloutsFor(DungeonPhase phase, DungeonClass dungeonClass) {
        Map<DungeonPhase, List<Callout>> byPhase = CALLOUTS.get(dungeonClass);
        if (byPhase == null) {
            return List.of();
        }
        return byPhase.getOrDefault(phase, List.of());
    }

    /**
     * The waypoints to draw for the local class in the given boss phase, colored with the class's
     * configured color. Spots with a time window are filtered by {@code millisInPhase} so timed
     * sequences (e.g. Maxor) advance on their own. Empty when this class has no route for this phase yet.
     */
    public static List<Waypoint> forPhase(DungeonPhase phase, DungeonClass dungeonClass, ClassConfig config,
                                          long millisInPhase) {
        Map<DungeonPhase, List<Spot>> route = ROUTES.get(dungeonClass);
        if (route == null) {
            return List.of();
        }
        List<Spot> spots = route.getOrDefault(phase, List.of());
        if (spots.isEmpty()) {
            return List.of();
        }

        int elapsedSec = (int) (millisInPhase / 1000L);
        int color = ARGB.opaque(config.color.argb());
        List<Waypoint> waypoints = new ArrayList<>(spots.size());
        for (Spot spot : spots) {
            if (spot.visibleAt(elapsedSec)) {
                waypoints.add(Waypoint.block(spot.label(), spot.pos(), color));
            }
        }
        return waypoints;
    }
}
