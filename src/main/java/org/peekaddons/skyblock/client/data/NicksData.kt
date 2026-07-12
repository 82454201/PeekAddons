package org.peekaddons.skyblock.client.data

/**
 * Gson POJO for `config/peekaddons/nicks.json`: player name → its `§`-coded decorated nick (vanilla codes
 * plus `§x§R§R§G§G§B§B` hex runs, see [org.peekaddons.skyblock.client.util.LegacyText]). Compiled by
 * [Nicks] into ready components on (re)load.
 */
class NicksData : LinkedHashMap<String, String>()
