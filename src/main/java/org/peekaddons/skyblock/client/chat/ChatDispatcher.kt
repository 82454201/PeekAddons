package org.peekaddons.skyblock.client.chat

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.util.TextUtil
import java.util.Locale

object ChatDispatcher {

    /* A chat consumer. `line` is the cleaned, case-preserved text; `lower` is the same lowercased. */
    fun interface Handler {
        fun onChat(line: String, lower: String)
    }

    private val handlers = ArrayList<Handler>()

    /* Registers the single Fabric GAME listener. Call once from the client initializer. */
    @JvmStatic
    fun register() {
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            if (!overlay) dispatch(message)
        }
    }

    /* Adds a handler; handlers run in subscription order on every non-overlay game message. */
    @JvmStatic
    fun subscribe(handler: Handler) {
        handlers.add(handler)
    }

    private fun dispatch(message: Component) {
        val line = TextUtil.clean(message)
        if (line.isEmpty()) return
        val lower = line.lowercase(Locale.ROOT)
        for (handler in handlers) handler.onChat(line, lower)
    }
}
