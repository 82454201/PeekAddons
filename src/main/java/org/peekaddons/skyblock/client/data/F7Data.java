package org.peekaddons.skyblock.client.data;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;

/**
 * The in-memory F7 boss data, loaded from the per-class JSON files by {@link F7DataLoader} and queried by
 * {@code F7Waypoints} / {@code F7DbBlocks}. The nested classes are plain GSON POJOs mirroring the JSON
 * schema (one file per {@link DungeonClass}); see {@code assets/skyblock/data/*.json} for the defaults.
 */
public final class F7Data {

    private F7Data() {
    }

    /** One class's whole file: its data per boss phase. */
    public static final class ClassData {
        public Map<DungeonPhase, PhaseData> phases = new EnumMap<>(DungeonPhase.class);
    }

    /** One phase's data for a class: route spots, callouts, and the db-block / CORE setup. */
    public static final class PhaseData {
        public List<SpotData> spots = List.of();
        public List<CalloutData> callouts = List.of();
        public List<BoxData> dbBlocks = List.of();
        public List<BoxData> coreRevealBlocks = List.of();
        public List<LabelData> labels = List.of();
        public BoxData coreTrigger = null;
    }

    /** A route waypoint. {@code fromSec}/{@code untilSec} are null for "whole phase". */
    public static final class SpotData {
        public String label;
        public int[] pos;
        public Integer fromSec;
        public Integer untilSec;
        public List<int[]> path = List.of();
        public String icon;          // icon registry name (see F7DataLoader), or null
        public TriggerData trigger;  // or null
        public boolean coreReveal = false;
        public String partyGate;     // "ssc" | "berserkerI4", or null
    }

    /** A proximity trigger: formatted message ({@code parts}) shown when the player enters the spot. */
    public static final class TriggerData {
        public boolean global = false;
        public List<PartData> parts = List.of();
    }

    /** One styled run of a trigger message. {@code color} is a {@link net.minecraft.ChatFormatting} name. */
    public static final class PartData {
        public String text;
        public String color;
        public boolean bold = false;
    }

    /** An inclusive block box between two opposite corners. */
    public static final class BoxData {
        public int[] from;
        public int[] to;
    }

    /** An in-world text label at a block position. */
    public static final class LabelData {
        public String text;
        public int[] pos;
    }

    /** A timed callout shown on the Guide HUD {@code atSec} seconds into its phase. */
    public static final class CalloutData {
        public String text;
        public int atSec;
    }

    // --- holder ---------------------------------------------------------------------------------

    private static volatile Map<DungeonClass, ClassData> classes = new EnumMap<>(DungeonClass.class);

    /** Replaces the loaded data (called by {@link F7DataLoader} on init/reload). */
    public static void set(Map<DungeonClass, ClassData> loaded) {
        classes = loaded;
    }

    /** Every loaded class's data. */
    public static Map<DungeonClass, ClassData> all() {
        return classes;
    }

    /** The phase data for a class, or {@code null} if the class or phase has none. */
    public static PhaseData phase(DungeonClass dungeonClass, DungeonPhase phase) {
        ClassData classData = classes.get(dungeonClass);
        if (classData == null || classData.phases == null) {
            return null;
        }
        return classData.phases.get(phase);
    }
}
