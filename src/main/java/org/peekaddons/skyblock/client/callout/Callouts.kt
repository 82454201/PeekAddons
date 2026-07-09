package org.peekaddons.skyblock.client.callout

import net.minecraft.client.Minecraft
import org.peekaddons.skyblock.client.config.CalloutConfig
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONData
import org.peekaddons.skyblock.client.data.JSONDataLoader

/**
 * Auto party-chat callouts: short announcements sent as `/pc <text>` when the player reaches a spot that
 * carries a `callout`/`partyChat` on its trigger. `WaypointRenderer` fires them from the same proximity check
 * that shows the Guide message, gated by [CalloutConfig]. This object owns the send and the roster of
 * configured callouts (for the `Callouts` dashboard category).
 */
@JvmSuppressWildcards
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
     * if set, else the JSON default — inline `callout` or a `partyChat` key resolved via `partychat.json`).
     */
    @JvmStatic
    fun entries(): List<Entry> {
        val callouts = PeekConfig.get().callouts
        val byLabel = LinkedHashMap<String, Entry>()
        for (classData in JSONData.all().values) {
            for (phaseData in classData.phases.values) {
                for (spot in phaseData.spots) {
                    add(byLabel, callouts, spot.label, spot.trigger)
                }
            }
        }
        return ArrayList(byLabel.values)
    }

    /** Records a callout row for `label` when `trigger` carries callout text (first label wins). */
    private fun add(byLabel: MutableMap<String, Entry>, callouts: CalloutConfig, label: String?, trigger: JSONData.TriggerData?) {
        if (label == null) return
        val text = JSONDataLoader.calloutText(trigger) ?: return
        byLabel.putIfAbsent(label, Entry(label, callouts.textOr(label, text)))
    }
}
