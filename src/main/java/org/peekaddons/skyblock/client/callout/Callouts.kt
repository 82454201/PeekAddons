package org.peekaddons.skyblock.client.callout

import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.RouteData

object Callouts {

    class Entry(
        @get:JvmName("label") val label: String,
        @get:JvmName("text") val text: String?,
    )

    /* Sends /pc <text> to party chat (no-op when not connected to a server). */
    @JvmStatic
    fun send(text: String) {
        val minecraft = Minecraft.getInstance()
        val connection = minecraft.connection
        if (connection != null && minecraft.player != null) {
            connection.sendCommand("pc $text")
        }
    }

    /* Dev preview: echoes the would-be callout to the local chat only (nothing goes to the server). */
    @JvmStatic
    fun echoLocally(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(
            Component.literal("[dev] /pc $text").withStyle(ChatFormatting.GRAY),
        )
    }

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
                for (blockTrigger in phaseRoutes.blockTriggers) {
                    val label = blockTrigger.label ?: continue
                    val text = blockTrigger.trigger.callout ?: continue
                    byLabel.putIfAbsent(label, Entry(label, callouts.textOr(label, text)))
                }
            }
        }
        return ArrayList(byLabel.values)
    }
}
