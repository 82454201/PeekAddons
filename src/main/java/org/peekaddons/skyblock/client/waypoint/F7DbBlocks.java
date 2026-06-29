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

    /** The pre-trigger Dungeon Breaker blocks to highlight for the local class in the given phase. */
    public static List<DbBlock> forPhase(DungeonPhase phase, DungeonClass dungeonClass) {
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        return phaseData == null ? List.of() : toBlocks(phaseData.dbBlocks);
    }

    /** The Dungeon Breaker blocks revealed for the local class once the CORE trigger has fired. */
    public static List<DbBlock> coreRevealBlocks(DungeonPhase phase, DungeonClass dungeonClass) {
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        return phaseData == null ? List.of() : toBlocks(phaseData.coreRevealBlocks);
    }

    /** Every Dungeon Breaker block (all classes, pre-trigger + reveal) for a phase — for {@code /pa dev}. */
    public static List<DbBlock> allForPreview(DungeonPhase phase) {
        List<DbBlock> blocks = new ArrayList<>();
        for (DungeonClass dungeonClass : F7Data.all().keySet()) {
            F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
            if (phaseData != null) {
                blocks.addAll(toBlocks(phaseData.dbBlocks));
                blocks.addAll(toBlocks(phaseData.coreRevealBlocks));
            }
        }
        return blocks;
    }

    /** The db-block text labels for the local class in the given phase (empty if none). */
    public static List<Label> labelsForPhase(DungeonPhase phase, DungeonClass dungeonClass) {
        F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
        return phaseData == null ? List.of() : toLabels(phaseData.labels);
    }

    /** Every db-block text label (all classes) for a phase — for the {@code /pa dev} preview. */
    public static List<Label> allLabelsForPreview(DungeonPhase phase) {
        List<Label> labels = new ArrayList<>();
        for (DungeonClass dungeonClass : F7Data.all().keySet()) {
            F7Data.PhaseData phaseData = F7Data.phase(dungeonClass, phase);
            if (phaseData != null) {
                labels.addAll(toLabels(phaseData.labels));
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

    /** Every CORE trigger box (all classes) for a phase — for the {@code /pa dev} preview. */
    public static List<AABB> allCoreTriggersForPreview(DungeonPhase phase) {
        List<AABB> boxes = new ArrayList<>();
        for (DungeonClass dungeonClass : F7Data.all().keySet()) {
            AABB box = coreTrigger(phase, dungeonClass);
            if (box != null) {
                boxes.add(box);
            }
        }
        return boxes;
    }

    /** Builds {@link DbBlock} highlights in the configured color from a list of box definitions. */
    private static List<DbBlock> toBlocks(List<F7Data.BoxData> boxes) {
        if (boxes == null || boxes.isEmpty()) {
            return List.of();
        }
        int color = PeekConfig.get().dbBlockColor.argb();
        List<DbBlock> blocks = new ArrayList<>();
        for (F7Data.BoxData box : boxes) {
            for (BlockPos pos : F7DataLoader.boxBlocks(box)) {
                blocks.add(DbBlock.at(pos, color));
            }
        }
        return blocks;
    }

    private static List<Label> toLabels(List<F7Data.LabelData> labels) {
        if (labels == null || labels.isEmpty()) {
            return List.of();
        }
        List<Label> out = new ArrayList<>(labels.size());
        for (F7Data.LabelData label : labels) {
            out.add(new Label(label.text, F7DataLoader.pos(label.pos)));
        }
        return out;
    }
}
