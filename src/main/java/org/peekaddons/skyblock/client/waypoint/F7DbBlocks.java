package org.peekaddons.skyblock.client.waypoint;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.data.F7Data;
import org.peekaddons.skyblock.client.data.F7DataLoader;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;

/**
 * The Dungeon Breaker block highlights for the F7/M7 boss room — the blocks you mine with the Dungeon
 * Breaker, plus their text labels and the invisible CORE trigger boxes. Coordinates live in the editable
 * per-class JSON ({@link F7Data}); this class turns them into renderable {@link DbBlock}s / boxes in the
 * configured color.
 */
public final class F7DbBlocks {

    private F7DbBlocks() {
    }

    /** The vanilla Haste mob-effect sprite shown on every Dungeon Breaker block (mob-effect icons are 18×18). */
    public static final Waypoint.Icon HASTE_ICON = new Waypoint.Icon(
            Identifier.parse("minecraft:textures/mob_effect/haste.png"), 18);

    /** Tint for the Haste sprite: white at 25% alpha (0x40 ≈ 25% of 0xFF), so it draws translucent. */
    public static final int HASTE_ICON_ARGB = 0x40FFFFFF;

    /** A text label drawn in-world as part of a class's db-block setup (e.g. "CORE" over the Mage wall). */
    public record Label(String text, BlockPos pos) {
    }

    /** The pre-trigger Dungeon Breaker blocks for the local class, filtered by the section gate. */
    public static List<DbBlock> forPhase(DungeonPhase phase, DungeonClass dungeonClass, GoldorSections sections) {
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        return phaseData == null ? List.of() : toBlocks(phaseData.dbBlocks, sections);
    }

    /** The Dungeon Breaker blocks revealed once the CORE trigger has fired, filtered by the section gate. */
    public static List<DbBlock> coreRevealBlocks(DungeonPhase phase, DungeonClass dungeonClass,
                                                 GoldorSections sections) {
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        return phaseData == null ? List.of() : toBlocks(phaseData.coreRevealBlocks, sections);
    }

    /** Every Dungeon Breaker block (all classes + phases, pre-trigger + reveal) — for {@code /pa dev}. */
    public static List<DbBlock> allForPreview() {
        List<DbBlock> blocks = new ArrayList<>();
        for (F7Data.ClassData classData : F7Data.all().values()) {
            if (classData.phases == null) {
                continue;
            }
            for (F7Data.PhaseData phaseData : classData.phases.values()) {
                blocks.addAll(toBlocks(phaseData.dbBlocks, null));
                blocks.addAll(toBlocks(phaseData.coreRevealBlocks, null));
            }
        }
        return blocks;
    }

    /** The db-block text labels for the local class in the given phase, filtered by the section gate. */
    public static List<Label> labelsForPhase(DungeonPhase phase, DungeonClass dungeonClass, GoldorSections sections) {
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        return phaseData == null ? List.of() : toLabels(phaseData.labels, sections);
    }

    /** Every db-block text label (all classes + phases) — for the {@code /pa dev} preview. */
    public static List<Label> allLabelsForPreview() {
        List<Label> labels = new ArrayList<>();
        for (F7Data.ClassData classData : F7Data.all().values()) {
            if (classData.phases == null) {
                continue;
            }
            for (F7Data.PhaseData phaseData : classData.phases.values()) {
                labels.addAll(toLabels(phaseData.labels, null));
            }
        }
        return labels;
    }

    /** The CORE trigger box for the local class in the given phase, or {@code null} if none. */
    public static AABB coreTrigger(DungeonPhase phase, DungeonClass dungeonClass) {
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        if (phaseData == null || phaseData.coreTrigger == null) {
            return null;
        }
        return F7DataLoader.aabb(phaseData.coreTrigger);
    }

    /** Every CORE trigger box (all classes + phases) — for the {@code /pa dev} preview. */
    public static List<AABB> allCoreTriggersForPreview() {
        List<AABB> boxes = new ArrayList<>();
        for (F7Data.ClassData classData : F7Data.all().values()) {
            if (classData.phases == null) {
                continue;
            }
            for (F7Data.PhaseData phaseData : classData.phases.values()) {
                if (phaseData.coreTrigger != null) {
                    boxes.add(F7DataLoader.aabb(phaseData.coreTrigger));
                }
            }
        }
        return boxes;
    }

    /** Builds {@link DbBlock} highlights (configured color) from boxes the section gate allows ({@code null} = all). */
    private static List<DbBlock> toBlocks(List<F7Data.BoxData> boxes, GoldorSections sections) {
        if (boxes == null || boxes.isEmpty()) {
            return List.of();
        }
        int color = PeekConfig.get().dbBlockColor.argb();
        List<DbBlock> blocks = new ArrayList<>();
        for (F7Data.BoxData box : boxes) {
            if (sections != null && !sections.isVisible(box.section)) {
                continue;
            }
            for (BlockPos pos : F7DataLoader.boxBlocks(box)) {
                blocks.add(DbBlock.at(pos, color));
            }
        }
        return blocks;
    }

    private static List<Label> toLabels(List<F7Data.LabelData> labels, GoldorSections sections) {
        if (labels == null || labels.isEmpty()) {
            return List.of();
        }
        List<Label> out = new ArrayList<>(labels.size());
        for (F7Data.LabelData label : labels) {
            if (sections != null && !sections.isVisible(label.section)) {
                continue;
            }
            out.add(new Label(label.text, F7DataLoader.pos(label.pos)));
        }
        return out;
    }
}
