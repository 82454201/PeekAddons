package org.peekaddons.skyblock.client.data

/**
 * Editable party-chat callout templates, loaded from `config/peekaddons/partychat.json` by [JSONDataLoader].
 * A flat map of key → message text: the dashboard's Callouts panel lists every key (each toggleable, its
 * text overridable per key), and a trigger's [JSONData.TriggerData.partyChat] names the key whose text is
 * sent as `/pc <text>` when the trigger fires.
 *
 * ```json
 * { "atSSC": "@Healer I'm at Simon Says!" }
 * ```
 */
class PartyChatCallouts : LinkedHashMap<String, String>()
