package org.peekaddons.skyblock.client.callout

import net.minecraft.client.Minecraft
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.RouteData

/**
 * Auto party-chat callouts: short announcements sent as `/pc <text>` when the player reaches a spot that
 * carries a `callout`/`partyChat` on its trigger. `WaypointRenderer` fires them from the same proximity check
 * that shows the Guide message, gated by [org.peekaddons.skyblock.client.config.CalloutConfig]. This object
 * owns the send and the roster of configured callouts (for the `Callouts` dashboard category).
 */
object Callouts {

    /**
     * One configured callout: the spot [label] (its stable id) and the effective [text] sent after `/pc` —
     * the user's dashboard override if set, else the JSON default.
     */
    class Entry(
        @get:JvmName("label") val label: String,
        @get:JvmName("text") val text: String?,
    )

    /** Sends `/pc <text>` to party chat (no-op when not connected to a server). */
    @JvmStatic
    fun send(text: String) {
        val minecraft = Minecraft.getInstance()
        val connection = minecraft.connection
        if (connection != null && minecraft.player != null) {
            connection.sendCommand("pc $text")
        }
    }

    /**
     * Every distinct callout defined across the per-class files, in first-seen order — the roster the dashboard
     * lists. Keyed by spot label, so a label carries at most one callout row (its text is the config override
     * if set, else the JSON default compiled into the spot's trigger).
     */
    @JvmStatic
    fun entries(): List<Entry> {
        val callouts = PeekConfig.get().callouts
        val byLabel = LinkedHashMap<String, Entry>()
        for (routes in RouteData.all().values) {
            for (phaseRoutes in routes.phases.values) {
                for (spot in phaseRoutes.spots) {
                    val label = spot.label ?: continue
                    val text = spot.trigger?.callout ?: continue
                    byLabel.putIfAbsent(label, Entry(label, callouts.textOr(label, text)))
                }
            }
        }
        return ArrayList(byLabel.values)
    }
}
