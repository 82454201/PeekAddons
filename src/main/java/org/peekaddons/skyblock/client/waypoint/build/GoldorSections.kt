package org.peekaddons.skyblock.client.waypoint.build

import org.peekaddons.skyblock.client.dungeon.DungeonTriggers

/**
 * Tracks which Goldor "section" is currently active, so waypoints/labels/db-blocks nested under a section
 * show only while that section is the one you're on — they appear when it becomes current and disappear once
 * you move past it. Section `0` ("always") is never gated; it's always visible.
 *
 * Goldor's room is four gated sections in sequence. Hypixel destroys the gate between two sections the instant
 * the earlier one is fully cleared and announces it — so we advance the cursor by one on each "gate destroyed"
 * line, and once more when the core entrance opens (the last section clearing). The gate message *is* the
 * completion event (the same signal OdinClient keys off). Re-armed on the terminal-phase opener and when the
 * fight is left ([reset]). Fed the cleaned, lowercased chat line (only while in the Goldor phase).
 */
class GoldorSections {

    /** Cursor: the order of the section currently active. Starts at the first gated section. */
    private var currentOrder = 1

    /** Re-arms to the first section (call when leaving / re-entering the boss). */
    fun reset() {
        currentOrder = 1
    }

    /**
     * Each destroyed gate — and the core entrance opening — advances the cursor to the next section; the
     * Goldor terminal-phase opener re-arms it. Call only while in the Goldor phase.
     */
    fun onChat(line: String) {
        if (line.contains(DungeonTriggers.GOLDOR_TERMINALS_START)) {
            currentOrder = 1
        } else if (line.contains(DungeonTriggers.GATE_DESTROYED) ||
            line.contains(DungeonTriggers.CORE_ENTRANCE_OPENING)
        ) {
            currentOrder++
        }
    }

    /**
     * Whether an element with the given section `order` should currently be drawn: order `0` ("always") is
     * always visible; any other order is visible only while it is the current section.
     */
    fun isVisible(order: Int): Boolean = order == 0 || order == currentOrder
}
