package org.peekaddons.skyblock.client.util

import net.minecraft.network.chat.Component
import java.util.regex.Pattern

/** Small helpers for turning Minecraft [Component]s into clean, matchable strings. */
object TextUtil {

    /** Matches legacy section-sign formatting codes (e.g. `§a`, `§l`) and Bedrock-style `&` codes. */
    private val FORMATTING = Pattern.compile("[§&][0-9a-fk-orA-FK-OR]")

    /** Flattens a component to a string and removes any leftover color/format codes. */
    @JvmStatic
    fun clean(component: Component?): String {
        if (component == null) return ""
        return stripFormatting(component.string)
    }

    @JvmStatic
    fun stripFormatting(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        return FORMATTING.matcher(input).replaceAll("").trim()
    }
}
