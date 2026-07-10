package org.peekaddons.skyblock.client.data

/**
 * Editable party-chat callout templates, loaded from `config/peekaddons/partychat.json` by [JSONDataLoader].
 * A flat map of key → message text: a spot's [JSONData.TriggerData.partyChat] names one of these keys, and the
 * mod sends its text as `/pc <text>` when the player reaches the spot (same path as an inline `callout`, so
 * it's still toggleable/overridable in the dashboard).
 *
 * ```json
 * { "atSSC": "@Healer I'm at Simon Says!" }
 * ```
 */
class PartyChatCallouts : LinkedHashMap<String, String>()
