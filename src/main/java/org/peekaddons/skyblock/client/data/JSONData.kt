package org.peekaddons.skyblock.client.data

import com.google.gson.JsonArray

/**
 * The raw F7 boss data schema: plain GSON POJOs mirroring the route files (`assets/skyblock/data/routes/`
 * bundles the defaults). Loaded by [JSONDataLoader] and immediately compiled by [RouteData] into the
 * runtime types the builders query — nothing reads these POJOs per tick.
 */
object JSONData {

    /**
     * One phase's data for a class. Elements can be listed several ways in the JSON, all flattened by
     * [JSONDataLoader] into these same flat lists: directly (`spots`/`paths`/…, ungated); nested in a
     * `sections` map (BOSS_GOLDOR — key = section order, `"0"` = always, stamped onto [Element.sectionOrder]);
     * and, within a section, nested in a `mechanics` map (key = mechanic, stamped onto [Element.mechanic]) so
     * those children are gated by the section AND the mechanic's dashboard toggle.
     */
    @JvmSuppressWildcards
    class PhaseData {
        @JvmField var spots: List<SpotData> = emptyList()
        @JvmField var paths: List<PathData> = emptyList()
        @JvmField var callouts: List<CalloutData> = emptyList()
        @JvmField var dbBlocks: List<BoxData> = emptyList()
        @JvmField var labels: List<LabelData> = emptyList()
        @JvmField var blockTriggers: List<BlockTriggerData> = emptyList()
    }

    /**
     * The shared "master" of every placed element — spots, paths, db-blocks and labels. Holds the visibility
     * particulars they share: the Goldor section gate and the mechanic-assignment gate. Both are set by
     * [JSONDataLoader] from where the element is nested (not JSON fields); ungated elements keep the defaults.
     */
    open class Element {
        @JvmField var sectionOrder: Int = 0
        @JvmField var mechanic: String? = null
    }

    /** A route waypoint (destination). `fromSec`/`untilSec` are null for "whole phase". Open so
     *  [GoldorData.Objective] can add its `classes` assignment on top of the same shape. */
    open class SpotData : Element() {
        @JvmField var label: String? = null
        // Either a single block [x,y,z], or a vertex pair [[x,y,z],[x,y,z]]; parsed by RouteData at compile.
        @JvmField var pos: JsonArray? = null
        @JvmField var fromSec: Int? = null
        @JvmField var untilSec: Int? = null
        @JvmField var icon: String? = null
        @JvmField var trigger: TriggerData? = null
        @JvmField var tracer: Boolean = true

        /**
         * Route spots only: seconds of a countdown widget dedicated to the route, starting when the
         * route's phase begins. Compiled into a [org.peekaddons.skyblock.client.dungeon.Countdowns.Def]
         * whose id is the route id (usable in `followsCountdown`).
         */
        @JvmField var countdown: Double? = null
    }

    /** A standalone animated chevron ribbon through `points` (2+ block positions), a peer of [SpotData].
     *  Open so [GoldorData.AssignedPath] can add its `classes` assignment. */
    @JvmSuppressWildcards
    open class PathData : Element() {
        @JvmField var points: List<IntArray> = emptyList()
    }

    /**
     * A proximity trigger shown when the player enters the spot. The Guide message is either a `guide` key
     * into `guide.json` `triggerMessages` or inline `parts`; `partyChat` names the `partychat.json` key
     * whose text is auto-sent as `/pc <text>`.
     */
    @JvmSuppressWildcards
    class TriggerData {
        @JvmField var guide: String? = null
        @JvmField var parts: List<PartData> = emptyList()
        @JvmField var partyChat: String? = null
    }

    /** One styled run of a message. `color` is a [net.minecraft.ChatFormatting] name. */
    class PartData {
        @JvmField var text: String? = null
        @JvmField var color: String? = null
        @JvmField var bold: Boolean = false
    }

    /** An inclusive block box between two opposite corners (a db-block). */
    class BoxData : Element() {
        @JvmField var from: IntArray? = null
        @JvmField var to: IntArray? = null
        // Names a route-declared countdown (the route id): red while it runs, green once it has ended.
        @JvmField var followsCountdown: String? = null
    }

    /** An in-world text label at a block position. */
    class LabelData : Element() {
        @JvmField var text: String? = null
        @JvmField var pos: IntArray? = null
    }

    /**
     * A timed callout: shows `guide.json` `timedMessages[guide]` `atSec` into the phase. Two optional
     * re-anchors (mutually exclusive): `followsCountdown` names a route-declared countdown and counts
     * `atSec` from its latest (re)start; `afterTimer` names a
     * [TickTimers][org.peekaddons.skyblock.client.dungeon.TickTimers] timer and counts `atSec` from the
     * timer RUNNING OUT — i.e. from the ability landing (PY: the strike). Both re-fire once per
     * (re)start of what they follow.
     */
    class CalloutData {
        @JvmField var guide: String? = null
        @JvmField var atSec: Int = 0
        @JvmField var followsCountdown: String? = null
        @JvmField var afterTimer: String? = null
    }

    /**
     * A watched block: when the block at `pos` turns to air, [trigger] fires — the Guide message shows and
     * any `partyChat` callout sends, exactly like walking into a triggered spot. One-time: it fires once
     * per phase entry, even if the block re-forms and turns to air again. `label` names it in the dashboard
     * Callouts tab (required for the party-chat text to be toggleable/editable there).
     */
    class BlockTriggerData : Element() {
        @JvmField var pos: IntArray? = null
        @JvmField var label: String? = null
        @JvmField var trigger: TriggerData? = null

        /**
         * Route block-triggers only: seconds of a countdown widget dedicated to the route, starting when
         * the watched block turns to air. Compiled like [SpotData.countdown], id = the route id.
         */
        @JvmField var countdown: Double? = null
    }
}
