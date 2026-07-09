package org.peekaddons.skyblock.client.data

/**
 * Editable text content for the Guide HUD widget, loaded from `config/peekaddons/guide.json` by
 * [JSONDataLoader]. Messages are grouped by category; each message is a list of styled [JSONData.PartData]
 * runs, so wording and color/bold are editable without a rebuild.
 *
 * - `samples` — plain strings `/pa dev guide` cycles through for singleplayer testing.
 * - `triggerMessages` — shown when a waypoint trigger fires (referenced by a [JSONData.TriggerData.guide] key).
 * - `timedMessages` — shown `atSec` into a phase (referenced by a [JSONData.CalloutData.guide] key).
 */
@JvmSuppressWildcards
class GuideData {
    @JvmField var samples: List<String> = emptyList()
    @JvmField var triggerMessages: Map<String, List<JSONData.PartData>> = emptyMap()
    @JvmField var timedMessages: Map<String, List<JSONData.PartData>> = emptyMap()
}
