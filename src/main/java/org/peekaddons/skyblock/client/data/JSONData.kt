package org.peekaddons.skyblock.client.data

import com.google.gson.JsonArray
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import java.util.EnumMap

/**
 * The in-memory F7 boss data, loaded from the per-class JSON files by [JSONDataLoader] and queried by
 * `WaypointBuilder` / `DungeonBreakerBlockBuilder`. The nested classes are plain GSON POJOs mirroring the
 * JSON schema (one file per [DungeonClass]); see the bundled defaults under `assets/skyblock/data/`.
 */
object JSONData {

    /** One class's whole file: its data per boss phase. */
    class ClassData {
        @JvmField var phases: MutableMap<DungeonPhase, PhaseData> = EnumMap(DungeonPhase::class.java)
    }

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

    /** A route waypoint (destination). `fromSec`/`untilSec` are null for "whole phase". */
    class SpotData : Element() {
        @JvmField var label: String? = null
        // Either a single block [x,y,z], or a vertex pair [[x,y,z],[x,y,z]] (icon spans a→b). See posSpan.
        @JvmField var pos: JsonArray? = null
        @JvmField var fromSec: Int? = null
        @JvmField var untilSec: Int? = null
        @JvmField var icon: String? = null
        @JvmField var trigger: TriggerData? = null
        @JvmField var tracer: Boolean = true
    }

    /** A standalone animated chevron ribbon through `points` (2+ block positions), a peer of [SpotData]. */
    @JvmSuppressWildcards
    class PathData : Element() {
        @JvmField var points: List<IntArray> = emptyList()
    }

    /**
     * A proximity trigger shown when the player enters the spot. The Guide message is either a `guide` key
     * into `guide.json` `triggerMessages` or inline `parts`; `partyChat`/`callout` supply the `/pc` text.
     */
    @JvmSuppressWildcards
    class TriggerData {
        @JvmField var guide: String? = null
        @JvmField var parts: List<PartData> = emptyList()
        @JvmField var callout: String? = null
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
        // Drawn red while its mechanic's countdown runs, green once ended (Early Enter 2 only).
        @JvmField var followsCountdown: Boolean = false
    }

    /** An in-world text label at a block position. */
    class LabelData : Element() {
        @JvmField var text: String? = null
        @JvmField var pos: IntArray? = null
    }

    /** A timed callout: shows `guide.json` `timedMessages[guide]` `atSec` into the phase. */
    class CalloutData {
        @JvmField var guide: String? = null
        @JvmField var atSec: Int = 0
    }

    // --- holder ---------------------------------------------------------------------------------

    @Volatile
    private var classes: Map<DungeonClass, ClassData> = EnumMap(DungeonClass::class.java)

    /** Replaces the loaded data (called by [JSONDataLoader] on init/reload). */
    @JvmStatic
    fun set(loaded: Map<DungeonClass, ClassData>) {
        classes = loaded
    }

    /** Every loaded class's data. */
    @JvmStatic
    fun all(): Map<DungeonClass, ClassData> = classes

    /** The phase data for a class, or `null` if the class or phase has none. */
    @JvmStatic
    fun phase(dungeonClass: DungeonClass, phase: DungeonPhase): PhaseData? =
        classes[dungeonClass]?.phases?.get(phase)

    /** Every distinct non-null `mechanic` token tagged on any element in the class's files. */
    @JvmStatic
    fun mechanicTokens(dungeonClass: DungeonClass): Set<String> {
        val classData = classes[dungeonClass] ?: return emptySet()
        val tokens = LinkedHashSet<String>()
        for (phase in classData.phases.values) {
            for (list in listOf(phase.spots, phase.paths, phase.dbBlocks, phase.labels)) {
                for (element in list) {
                    element.mechanic?.let { tokens.add(it) }
                }
            }
        }
        return tokens
    }
}
