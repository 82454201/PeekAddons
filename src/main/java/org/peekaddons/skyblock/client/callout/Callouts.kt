package org.peekaddons.skyblock.client.callout

import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONDataLoader

object Callouts {

    /** One dashboard callout row: a `partychat.json` key and the `/pc` text it currently sends. */
    class Entry(
        @get:JvmName("key") val key: String,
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

    /**
     * The dashboard rows: every `partychat.json` template in file order, keyed by its json key — the
     * text is the per-key dashboard override when set, else the template. The panel mirrors the file
     * the way the Classes panel mirrors the route roster; a template shows whether or not a trigger
     * references it yet.
     */
    @JvmStatic
    fun entries(): List<Entry> {
        val callouts = PeekConfig.get().callouts
        return JSONDataLoader.partyChatTemplates().map { (key, text) -> Entry(key, callouts.textOr(key, text)) }
    }
}
