package org.peekaddons.skyblock.client.waypoint;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import org.peekaddons.skyblock.client.data.F7Data;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;

/**
 * Tracks which Goldor "sections" are open, so waypoints/labels/db-blocks tagged with a section show only
 * once that section's door is open. Untagged elements are always visible.
 *
 * <p>Each section's door is one block (from the per-class JSON {@code doors} map) that is solid while
 * closed and turns to <b>air</b> when the section opens. Doors don't re-close in a run, so an opened
 * section is <b>latched</b> — once seen open it stays open until the fight is left ({@link #reset}); that
 * also covers the unloaded-chunk case (a door we can't read yet stays closed until we can).
 *
 * <p><b>Fail-safe:</b> a section tagged on an element but with <em>no door defined</em> can't be gated, so
 * it's treated as always visible. This means you can tag elements before capturing their door — they stay
 * visible — and the gate only kicks in once the door coords are added.
 */
public final class GoldorSections {

    /** Sections whose door has been seen open this run (latched). */
    private final Set<String> open = new HashSet<>();
    /** Sections that have a door defined for the current phase (so they can actually be gated). */
    private Set<String> gated = Set.of();

    /** Re-arms all sections (call when leaving / re-entering the boss). */
    public void reset() {
        open.clear();
        gated = Set.of();
    }

    /**
     * Polls the section doors for {@code phase} and latches any that read open (air). Doors are read from
     * <b>all</b> class files (union) since the section doors are physically the same blocks for everyone —
     * so each door only needs to be defined once, in any class's file.
     */
    public void poll(Level level, DungeonPhase phase) {
        Set<String> doorSections = new HashSet<>();
        for (DungeonClass dungeonClass : F7Data.all().keySet()) {
            F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
            if (phaseData == null || phaseData.doors == null) {
                continue;
            }
            for (Map.Entry<String, int[]> door : phaseData.doors.entrySet()) {
                doorSections.add(door.getKey());
                if (open.contains(door.getKey())) {
                    continue;   // already latched open
                }
                int[] c = door.getValue();
                BlockPos pos = new BlockPos(c[0], c[1], c[2]);
                if (level.isLoaded(pos) && level.getBlockState(pos).isAir()) {
                    open.add(door.getKey());
                }
            }
        }
        gated = doorSections;
    }

    /**
     * Whether an element tagged with {@code section} should currently be drawn: untagged elements and
     * elements whose section has no door defined are always visible; otherwise the door must be open.
     */
    public boolean isVisible(String section) {
        if (section == null || !gated.contains(section)) {
            return true;
        }
        return open.contains(section);
    }
}
