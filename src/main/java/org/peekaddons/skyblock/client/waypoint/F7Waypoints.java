package org.peekaddons.skyblock.client.waypoint;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;

import org.peekaddons.skyblock.client.config.ClassConfig;
import org.peekaddons.skyblock.client.config.TerminalAssignment;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;

/**
 * The fixed-coordinate waypoint sets for the F7/M7 Wither King boss, selected per phase + class.
 *
 * <p>The boss room is a fixed schematic instance, so every Goldor terminal/device/lever sits at the
 * same world coordinates every run — which is exactly why static waypoints work here. The coordinate
 * tables below are the single source of truth.
 *
 * <p><b>COORDINATES NEED IN-GAME VERIFICATION.</b> Like the magic strings in
 * {@link org.peekaddons.skyblock.client.dungeon.DungeonTriggers}, these are seeded with the
 * community-standard F7 positions but have not yet been confirmed against the live game (the dev box
 * can't launch it). Once verified in a real run they become permanent constants — only this file
 * changes, never the renderer.
 */
public final class F7Waypoints {

    private F7Waypoints() {
    }

    // --- Goldor (terminal) phase --------------------------------------------
    // The four puzzle terminals, in the canonical 1-4 order players assign by class. VERIFY.
    private static final BlockPos[] TERMINALS = {
            new BlockPos(111, 113, 73),
            new BlockPos(111, 119, 79),
            new BlockPos(89, 112, 92),
            new BlockPos(62, 113, 96),
    };

    // The "Activate the device" pads — orientation aids, shown dimmed for everyone. VERIFY.
    private static final BlockPos[] DEVICES = {
            new BlockPos(66, 120, 70),
            new BlockPos(45, 112, 62),
    };

    /** Dim grey used for markers that aren't the local player's assignment. */
    private static final int DIM = 0xFFAAAAAA;

    /**
     * The waypoints to draw for the given boss phase. Empty when this phase has no guidance yet
     * (only the Goldor terminal phase is mapped so far — that's where class assignment matters most).
     */
    public static List<Waypoint> forPhase(DungeonPhase phase, DungeonClass dungeonClass, ClassConfig config) {
        if (phase == DungeonPhase.BOSS_GOLDOR) {
            return goldorTerminals(config);
        }
        return List.of();
    }

    private static List<Waypoint> goldorTerminals(ClassConfig config) {
        TerminalAssignment assignment = config.terminal;
        if (assignment == TerminalAssignment.NONE) {
            return List.of();
        }

        int classColor = ARGB.opaque(config.color.argb());
        List<Waypoint> waypoints = new ArrayList<>();

        for (int i = 0; i < TERMINALS.length; i++) {
            boolean mine = assignment == TerminalAssignment.AUTO || isAssignedTo(assignment, i);
            int color = mine ? classColor : DIM;
            waypoints.add(Waypoint.block("Terminal " + (i + 1), TERMINALS[i], color));
        }

        for (int i = 0; i < DEVICES.length; i++) {
            waypoints.add(Waypoint.area("Device " + (i + 1), new AABB(DEVICES[i]), DIM, false));
        }

        return waypoints;
    }

    /**
     * Whether the numbered assignment ({@link TerminalAssignment#ONE}..{@link TerminalAssignment#FOUR})
     * points at terminal index {@code i} (0-based). The enum order is AUTO, ONE..FOUR, NONE, so the
     * numbered values sit at ordinals 1-4.
     */
    private static boolean isAssignedTo(TerminalAssignment assignment, int i) {
        return assignment.ordinal() - 1 == i;
    }
}
