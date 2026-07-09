package org.peekaddons.skyblock.client.waypoint.build

import net.minecraft.core.BlockPos
import org.peekaddons.skyblock.client.config.ClassConfig
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONData
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonMechanic
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.dungeon.TickTimers
import org.peekaddons.skyblock.client.waypoint.marker.DungeonBreakerBlock

/**
 * The Dungeon Breaker block highlights for the F7/M7 boss room — the blocks you mine with the Dungeon
 * Breaker, plus their text labels. Coordinates live in the editable per-class JSON ([JSONData]); this object
 * turns them into renderable [DungeonBreakerBlock]s in the configured color.
 */
@JvmSuppressWildcards
object DungeonBreakerBlockBuilder {

    /** Opaque red/green ARGB for `followsCountdown` db-blocks: red while the countdown runs, green once ended. */
    private val COUNTDOWN_RUNNING_ARGB = 0xFFFF5555.toInt()
    private val COUNTDOWN_ENDED_ARGB = 0xFF55FF55.toInt()

    /** A text label drawn in-world as part of a class's db-block setup (e.g. "CORE" over the Mage wall). */
    class Label(
        @get:JvmName("text") val text: String?,
        @get:JvmName("pos") val pos: BlockPos,
    )

    /** The Dungeon Breaker blocks for the local class in the given phase, filtered by the section + mechanic gates. */
    @JvmStatic
    fun forPhase(phase: DungeonPhase, dungeonClass: DungeonClass, sections: GoldorSections?): List<DungeonBreakerBlock> {
        val phaseData = JSONData.phase(dungeonClass, phase) ?: return emptyList()
        return toBlocks(phaseData.dbBlocks, sections, PeekConfig.get().forClass(dungeonClass))
    }

    /**
     * Whether an element tagged with a mechanic shows for the gating class. A `null` config means the `/pa dev`
     * preview, which bypasses the mechanic gate and shows all.
     */
    private fun mechanicShown(mechanic: String?, config: ClassConfig?): Boolean =
        config == null || config.allowsMechanic(mechanic)

    /** Every Dungeon Breaker block (all phases) for `/pa dev` — `filter` restricts to one class, `null` = all. */
    @JvmStatic
    fun allForPreview(filter: DungeonClass?): List<DungeonBreakerBlock> {
        val blocks = ArrayList<DungeonBreakerBlock>()
        for ((cls, classData) in JSONData.all()) {
            if (filter != null && cls != filter) continue
            for (phaseData in classData.phases.values) {
                blocks.addAll(toBlocks(phaseData.dbBlocks, null, null))
            }
        }
        return blocks
    }

    /** The db-block text labels for the local class in the given phase, filtered by the section + mechanic gates. */
    @JvmStatic
    fun labelsForPhase(phase: DungeonPhase, dungeonClass: DungeonClass, sections: GoldorSections?): List<Label> {
        val phaseData = JSONData.phase(dungeonClass, phase) ?: return emptyList()
        return toLabels(phaseData.labels, sections, PeekConfig.get().forClass(dungeonClass))
    }

    /** Every db-block text label (all phases) for the `/pa dev` preview — `filter` restricts to one class. */
    @JvmStatic
    fun allLabelsForPreview(filter: DungeonClass?): List<Label> {
        val labels = ArrayList<Label>()
        for ((cls, classData) in JSONData.all()) {
            if (filter != null && cls != filter) continue
            for (phaseData in classData.phases.values) {
                labels.addAll(toLabels(phaseData.labels, null, null))
            }
        }
        return labels
    }

    private fun toBlocks(boxes: List<JSONData.BoxData>, sections: GoldorSections?, config: ClassConfig?): List<DungeonBreakerBlock> {
        if (boxes.isEmpty()) return emptyList()
        val defaultColor = PeekConfig.get().dbBlockColor.argb()
        val blocks = ArrayList<DungeonBreakerBlock>()
        for (box in boxes) {
            if (!mechanicShown(box.mechanic, config)) continue
            if (sections != null && !sections.isVisible(box.sectionOrder)) continue
            // config == null is the /pa dev preview, where no real countdown runs — cycle the states instead.
            val color = when {
                !box.followsCountdown -> defaultColor
                config == null -> previewCountdownColor(defaultColor)
                else -> countdownColor(box.mechanic, defaultColor)
            }
            for (pos in JSONDataLoader.boxBlocks(box)) {
                blocks.add(DungeonBreakerBlock.at(pos, color))
            }
        }
        return blocks
    }

    /**
     * Color for a `followsCountdown` db-block: the default before the mechanic's countdown starts, red while it
     * runs, green once ended. Only Early Enter 2 has a countdown; any other mechanic keeps the default.
     */
    private fun countdownColor(mechanic: String?, defaultColor: Int): Int {
        if (DungeonMechanic.fromKey(mechanic) != DungeonMechanic.EARLY_ENTER_2) return defaultColor
        if (TickTimers.ee2Ended()) return COUNTDOWN_ENDED_ARGB
        return if (TickTimers.ee2() >= 0) COUNTDOWN_RUNNING_ARGB else defaultColor
    }

    /** Preview-only: cycles a `followsCountdown` block through default → red → green (~1.5s each) on a clock loop. */
    private fun previewCountdownColor(defaultColor: Int): Int =
        when ((System.currentTimeMillis() / 1500L) % 3) {
            0L -> defaultColor
            1L -> COUNTDOWN_RUNNING_ARGB
            else -> COUNTDOWN_ENDED_ARGB
        }

    private fun toLabels(labels: List<JSONData.LabelData>, sections: GoldorSections?, config: ClassConfig?): List<Label> {
        if (labels.isEmpty()) return emptyList()
        val out = ArrayList<Label>(labels.size)
        for (label in labels) {
            if (!mechanicShown(label.mechanic, config)) continue
            if (sections != null && !sections.isVisible(label.sectionOrder)) continue
            out.add(Label(label.text, JSONDataLoader.pos(label.pos!!)))
        }
        return out
    }
}
