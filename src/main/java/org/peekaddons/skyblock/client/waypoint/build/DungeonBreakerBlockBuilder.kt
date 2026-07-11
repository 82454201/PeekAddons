package org.peekaddons.skyblock.client.waypoint.build

import org.peekaddons.skyblock.client.config.ClassConfig
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.Countdowns
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.waypoint.marker.DungeonBreakerBlock

/**
 * The Dungeon Breaker block highlights for the F7/M7 boss room — the blocks you mine with the Dungeon
 * Breaker, plus their text labels. The per-block boxes were expanded once at load into [RouteData.DbBlocks];
 * this object filters them through the section/mechanic gates and applies the (possibly countdown-driven)
 * color each tick.
 */
object DungeonBreakerBlockBuilder {

    /** Opaque red/green ARGB for `followsCountdown` db-blocks: red while the countdown runs, green once ended. */
    private val COUNTDOWN_RUNNING_ARGB = 0xFFFF5555.toInt()
    private val COUNTDOWN_ENDED_ARGB = 0xFF55FF55.toInt()

    /** The Dungeon Breaker blocks for the local class in the given phase, filtered by the section + mechanic gates. */
    @JvmStatic
    fun forPhase(phase: DungeonPhase, dungeonClass: DungeonClass, sections: GoldorSections?): List<DungeonBreakerBlock> {
        val routes = RouteData.phase(dungeonClass, phase) ?: return emptyList()
        return toBlocks(routes.dbBlocks, sections, PeekConfig.get().forClass(dungeonClass), phase)
    }

    /**
     * Every Dungeon Breaker block (all phases) for `/pa dev` — `filter` restricts to one class, `null` = all.
     * The section gate is bypassed but the per-class route toggles still apply; countdown tints cycle.
     */
    @JvmStatic
    fun allForPreview(filter: DungeonClass?): List<DungeonBreakerBlock> {
        val blocks = ArrayList<DungeonBreakerBlock>()
        for ((cls, routes) in RouteData.all()) {
            if (filter != null && cls != filter) continue
            val config = PeekConfig.get().forClass(cls)
            for ((phase, phaseRoutes) in routes.phases) {
                blocks.addAll(toBlocks(phaseRoutes.dbBlocks, null, config, phase, preview = true))
            }
        }
        return blocks
    }

    /** The db-block text labels for the local class in the given phase, filtered by the section + mechanic gates. */
    @JvmStatic
    fun labelsForPhase(phase: DungeonPhase, dungeonClass: DungeonClass, sections: GoldorSections?): List<RouteData.TextLabel> {
        val routes = RouteData.phase(dungeonClass, phase) ?: return emptyList()
        return toLabels(routes.labels, sections, PeekConfig.get().forClass(dungeonClass), phase)
    }

    /**
     * Every db-block text label (all phases) for the `/pa dev` preview — `filter` restricts to one class.
     * The section gate is bypassed but the per-class route toggles still apply.
     */
    @JvmStatic
    fun allLabelsForPreview(filter: DungeonClass?): List<RouteData.TextLabel> {
        val labels = ArrayList<RouteData.TextLabel>()
        for ((cls, routes) in RouteData.all()) {
            if (filter != null && cls != filter) continue
            val config = PeekConfig.get().forClass(cls)
            for ((phase, phaseRoutes) in routes.phases) {
                labels.addAll(toLabels(phaseRoutes.labels, null, config, phase))
            }
        }
        return labels
    }

    private fun toBlocks(groups: List<RouteData.DbBlocks>, sections: GoldorSections?, config: ClassConfig?,
                         phase: DungeonPhase, preview: Boolean = false): List<DungeonBreakerBlock> {
        if (groups.isEmpty()) return emptyList()
        val defaultColor = PeekConfig.get().dbBlockColor.argb()
        val blocks = ArrayList<DungeonBreakerBlock>()
        for (group in groups) {
            if (!WaypointBuilder.elementVisible(group, config, sections, phase)) continue
            // In the /pa dev preview no real countdown runs — cycle the tint states instead.
            val color = when {
                group.countdown == null -> defaultColor
                preview -> previewCountdownColor(defaultColor)
                else -> countdownColor(group.countdown, defaultColor)
            }
            for (box in group.boxes) {
                blocks.add(DungeonBreakerBlock(box, color))
            }
        }
        return blocks
    }

    /**
     * Color for a `followsCountdown` db-block: the default before its named countdown starts, red while it
     * runs, green once it has ended.
     */
    private fun countdownColor(countdown: Countdowns.Def, defaultColor: Int): Int {
        if (countdown.finished) return COUNTDOWN_ENDED_ARGB
        return if (countdown.ticksLeft >= 0) COUNTDOWN_RUNNING_ARGB else defaultColor
    }

    /** Preview-only: cycles a `followsCountdown` block through default → red → green (~1.5s each) on a clock loop. */
    private fun previewCountdownColor(defaultColor: Int): Int =
        when ((System.currentTimeMillis() / 1500L) % 3) {
            0L -> defaultColor
            1L -> COUNTDOWN_RUNNING_ARGB
            else -> COUNTDOWN_ENDED_ARGB
        }

    private fun toLabels(labels: List<RouteData.TextLabel>, sections: GoldorSections?, config: ClassConfig?,
                         phase: DungeonPhase): List<RouteData.TextLabel> {
        if (labels.isEmpty()) return emptyList()
        return labels.filter { WaypointBuilder.elementVisible(it, config, sections, phase) }
    }
}
