package org.peekaddons.skyblock.client.waypoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.util.ARGB;

import org.peekaddons.skyblock.client.config.ClassConfig;
import org.peekaddons.skyblock.client.config.PartyConfig;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.data.F7Data;
import org.peekaddons.skyblock.client.data.F7DataLoader;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;

/**
 * The per-class, per-phase waypoint routes for the F7/M7 Wither King boss.
 *
 * <p>The boss room is a fixed schematic instance, so every spot sits at the same world coordinates every
 * run. The coordinates live in editable JSON ({@code config/peekaddons/<class>.json}, loaded by
 * {@link F7DataLoader}); this class just turns the loaded {@link F7Data} into {@link Waypoint}s for the
 * current class/phase, which {@link WaypointRenderer} draws.
 */
public final class F7Waypoints {

    private F7Waypoints() {
    }

    /** A timed callout: the guide {@code timedMessages} key to show, {@code atSec} seconds into its phase. */
    public record Callout(String message, int atSec) {
    }

    /** One phase's worth of preview waypoints, kept together so a tracer chain links only same-phase spots. */
    public record PreviewGroup(DungeonPhase phase, List<Waypoint> waypoints) {
    }

    /** The timed callouts for the local class in the given phase (empty if none). */
    public static List<Callout> calloutsFor(DungeonPhase phase, DungeonClass dungeonClass) {
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        if (phaseData == null || phaseData.callouts.isEmpty()) {
            return List.of();
        }
        List<Callout> callouts = new ArrayList<>(phaseData.callouts.size());
        for (F7Data.CalloutData callout : phaseData.callouts) {
            callouts.add(new Callout(callout.message, callout.atSec));
        }
        return callouts;
    }

    /**
     * The waypoints to draw for the local class in the given boss phase, colored with the class's
     * configured color. Spots with a time window are filtered by {@code millisInPhase} so timed sequences
     * (e.g. Maxor) advance on their own. Empty when this class has no route for this phase yet.
     *
     * @param party        the party settings: {@code berserkerI4} gates the Mage's Goldor route, and
     *                     {@code ssc} gates spots flagged with that {@code partyGate}.
     * @param coreRevealed whether the CORE trigger has fired; CORE-reveal spots are hidden until it has.
     * @param sections     the Goldor section gate; a sectioned spot shows only when its section is open
     *                     (untagged spots always show). Pass {@code null} to ignore sections.
     */
    public static List<Waypoint> forPhase(DungeonPhase phase, DungeonClass dungeonClass, ClassConfig config,
                                          long millisInPhase, PartyConfig party, boolean coreRevealed,
                                          GoldorSections sections) {
        // The Mage's whole Goldor route is only the Mage's job when the Berserker is covering i4.
        if (dungeonClass == DungeonClass.MAGE && phase == DungeonPhase.BOSS_GOLDOR && !party.berserkerI4) {
            return List.of();
        }
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        if (phaseData == null || phaseData.spots.isEmpty()) {
            return List.of();
        }
        int elapsedSec = (int) (millisInPhase / 1000L);
        int color = ARGB.opaque(config.color.argb());
        List<Waypoint> waypoints = new ArrayList<>(phaseData.spots.size());
        for (F7Data.SpotData spot : phaseData.spots) {
            if (spot.coreReveal && !coreRevealed) {
                continue;   // CORE-reveal spots stay hidden until the trigger fires
            }
            if (sections != null && !sections.isVisible(spot.section)) {
                continue;   // sectioned spot whose door isn't open yet
            }
            if (visibleAt(spot, elapsedSec) && spotEnabled(spot, party)) {
                waypoints.add(toWaypoint(spot, color));
            }
        }
        return waypoints;
    }

    /**
     * Every spot across all class routes for {@code phase} whose trigger is global, as bare waypoints
     * (color is irrelevant — only the box/label/trigger are used). These fire for the local player
     * regardless of their class. Time windows are ignored: a triggered spot is active for the whole phase.
     */
    public static List<Waypoint> globalTriggerWaypoints(DungeonPhase phase) {
        List<Waypoint> waypoints = new ArrayList<>();
        for (DungeonClass dungeonClass : F7Data.all().keySet()) {
            F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
            if (phaseData == null) {
                continue;
            }
            for (F7Data.SpotData spot : phaseData.spots) {
                if (spot.trigger != null && spot.trigger.global) {
                    waypoints.add(toWaypoint(spot, 0));
                }
            }
        }
        return waypoints;
    }

    /**
     * Static route waypoints with time windows ignored so the whole set is visible at once, grouped by
     * (class, phase). For the {@code /pa dev} singleplayer preview only — labels are prefixed with the
     * class and phase so overlapping routes can be told apart, and each class keeps its configured color.
     * Each class's per-boss visibility toggles are honored. The Storm phase (a dynamic state machine) is
     * added separately by the renderer via {@link StormSequence#previewWaypoints(int)}.
     *
     * @param filter when non-{@code null}, only this class's routes are returned; {@code null} returns all.
     */
    public static List<PreviewGroup> allForPreview(PeekConfig config, DungeonClass filter) {
        List<PreviewGroup> groups = new ArrayList<>();
        for (Map.Entry<DungeonClass, F7Data.ClassData> classEntry : F7Data.all().entrySet()) {
            DungeonClass dungeonClass = classEntry.getKey();
            if (filter != null && dungeonClass != filter) {
                continue;
            }
            F7Data.ClassData classData = classEntry.getValue();
            if (classData.phases == null) {
                continue;
            }
            ClassConfig classConfig = config.forClass(dungeonClass);
            int color = ARGB.opaque(classConfig.color.argb());
            for (Map.Entry<DungeonPhase, F7Data.PhaseData> phaseEntry : classData.phases.entrySet()) {
                DungeonPhase phase = phaseEntry.getKey();
                if (!classConfig.phaseVisible(phase)) {
                    continue;
                }
                String phaseTag = phase.name().replace("BOSS_", "");
                List<F7Data.SpotData> spots = phaseEntry.getValue().spots;
                List<Waypoint> waypoints = new ArrayList<>(spots.size());
                for (F7Data.SpotData spot : spots) {
                    if (!spotEnabled(spot, config.party)) {
                        continue;
                    }
                    String label = dungeonClass.displayName() + " " + phaseTag + ": " + spot.label;
                    waypoints.add(toWaypoint(spot, color, label));
                }
                groups.add(new PreviewGroup(phase, waypoints));
            }
        }
        return groups;
    }

    private static Waypoint toWaypoint(F7Data.SpotData spot, int color) {
        return toWaypoint(spot, color, spot.label);
    }

    private static Waypoint toWaypoint(F7Data.SpotData spot, int color, String label) {
        return Waypoint.block(label, F7DataLoader.pos(spot.pos), color, F7DataLoader.path(spot.path),
                F7DataLoader.icon(spot.icon), F7DataLoader.trigger(spot.trigger));
    }

    private static boolean visibleAt(F7Data.SpotData spot, int elapsedSec) {
        int from = spot.fromSec != null ? spot.fromSec : 0;
        int until = spot.untilSec != null ? spot.untilSec : Integer.MAX_VALUE;
        return elapsedSec >= from && elapsedSec < until;
    }

    /** Whether a spot is enabled given the party switches it's gated on (its {@code partyGate}). */
    private static boolean spotEnabled(F7Data.SpotData spot, PartyConfig party) {
        if ("ssc".equals(spot.partyGate) && !party.ssc) {
            return false;
        }
        if ("berserkerI4".equals(spot.partyGate) && !party.berserkerI4) {
            return false;
        }
        return true;
    }
}
