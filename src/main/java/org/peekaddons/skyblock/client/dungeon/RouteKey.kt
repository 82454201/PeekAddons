package org.peekaddons.skyblock.client.dungeon

import java.util.Locale

/**
 * Routes are identified by free-form string keys defined in `route-roster` — there is no fixed enum. This
 * holds the one canonical comparison form every route token is matched through, so the many places a route
 * name can come from (route-roster keys and names, element `mechanic` tags, class-config toggle lists,
 * presets, countdown gates — including forms older builds persisted, like `EARLY_ENTER_2`) all agree:
 * letters and digits only, lowercased. `"earlyEnter2"`, `"EARLY_ENTER_2"`, and `"early enter 2"` are the
 * same route.
 */
object RouteKey {

    /** The canonical comparison form of a route token ("" when null/blank — matches nothing). */
    @JvmStatic
    fun normalize(token: String?): String =
        token?.filter { it.isLetterOrDigit() }?.lowercase(Locale.ROOT) ?: ""

    /** Whether two route tokens name the same route ([normalize]d comparison; blanks never match). */
    @JvmStatic
    fun matches(a: String?, b: String?): Boolean {
        val na = normalize(a)
        return na.isNotEmpty() && na == normalize(b)
    }
}
